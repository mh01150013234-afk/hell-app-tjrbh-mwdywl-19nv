package com.hellbuilder.app

import android.content.Context
import android.media.MediaRecorder
import java.io.File

// Small helpers for the two sensor captures the tracking modules trigger.
object NativeCapture {

    // Records to a file and returns it only when it holds real audio. A file with
    // a header and nothing else is what the phone produced when the microphone
    // was muted, so it is retried once with the most compatible encoder and then
    // reported as a failure instead of being sent as a 0:00 clip.
    // What the last recording actually was. The camera taught the lesson: a file
    // that exists is not a capture. A muted microphone still writes a valid m4a
    // with silent frames in it, so the size check alone called silence a success.
    @Volatile var lastAudioPeak: Int = -1
    @Volatile var lastAudioDurationMs: Long = 0L
    @Volatile var lastAudioError: String = ""
    @Volatile var lastAudioFormat: String = ""
    @Volatile var lastAudioAttempts: Int = 0
    // Second opinion on "is there sound in this file": the peak measured from the
    // decoded audio itself. Some devices return 0 from getMaxAmplitude even with a
    // perfectly good recording, so the peak alone must not be able to fail a take.
    @Volatile var lastAudioRms: Int = -1

    fun audio(context: Context, seconds: Int): File? {
        lastAudioAttempts = 0
        lastAudioPeak = -1
        lastAudioDurationMs = 0L
        lastAudioFormat = ""
        lastAudioError = ""
        for (attempt in 1..2) {
            val compat = attempt == 2
            val f = record(context, seconds, compat)
            lastAudioAttempts = attempt
            if (f == null) {
                if (lastAudioError.isEmpty()) lastAudioError = "المسجل مبدأش"
                continue
            }
            val size = f.length()
            val peak = lastAudioPeak
            val dur = lastAudioDurationMs
            // Decode the file only when the recorder's own level says silence.
            if (peak <= 0) lastAudioRms = rmsLevel(f)
            val rms = lastAudioRms
            val signal = peak > 0 || rms > 0
            val usable = size > 2000L && dur >= 700L && signal
            if (usable) return f
            f.delete()
            if (lastAudioError.isEmpty()) {
                lastAudioError = when {
                    size <= 2000L -> "الملف طلع " + size + " بايت بس"
                    dur < 700L -> "مدة التسجيل " + dur + " مللي ثانية بس"
                    else -> "التسجيل كله ساكت (المستوى من المسجل " + peak + "، ومن الملف نفسه " + lastAudioRms + ")"
                }
            }
        }
        return null
    }

    fun audioBytes(context: Context, seconds: Int): Long {
        val f = record(context, seconds, false)
        if (f == null) return -1
        val n = f.length()
        f.delete()
        return n
    }

    private fun record(context: Context, seconds: Int, compat: Boolean): File? {
        val ext = if (compat) ".3gp" else ".m4a"
        val out = File(context.cacheDir, "mic_" + System.currentTimeMillis() + ext)
        var recorder: MediaRecorder? = null
        return try {
            recorder = if (android.os.Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            if (compat) {
                recorder.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
            } else {
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioChannels(1)
                recorder.setAudioSamplingRate(44100)
                recorder.setAudioEncodingBitRate(64000)
            }
            recorder.setOutputFile(out.absolutePath)
            recorder.prepare()
            lastAudioFormat = if (compat) "3gp/AMR-NB" else "m4a/AAC 44.1kHz mono 64kbps"
            recorder.start()
            // Sample the input level while recording. getMaxAmplitude is the only
            // cheap way to tell a real recording from a silent one: a muted app
            // still writes a perfectly valid file.
            var peak = 0
            val until = System.currentTimeMillis() + seconds * 1000L
            while (System.currentTimeMillis() < until) {
                try {
                    val a = recorder.maxAmplitude
                    if (a > peak) peak = a
                } catch (e: Exception) {
                }
                val left = until - System.currentTimeMillis()
                if (left <= 0) break
                Thread.sleep(minOf(120L, left))
            }
            lastAudioPeak = peak
            recorder.stop()
            recorder.release()
            recorder = null
            lastAudioDurationMs = durationMs(out)
            out
        } catch (e: Exception) {
            lastAudioError = e.javaClass.simpleName + ": " + (e.message ?: "")
            try {
                recorder?.release()
            } catch (e2: Exception) {
            }
            out.delete()
            null
        }
    }

    // Decodes the file and returns the loudest sample it contains. This is the
    // check that does not depend on the recorder reporting its input level.
    private fun rmsLevel(f: File): Int {
        var extractor: android.media.MediaExtractor? = null
        var decoder: android.media.MediaCodec? = null
        return try {
            extractor = android.media.MediaExtractor()
            extractor.setDataSource(f.absolutePath)
            var track = -1
            for (i in 0 until extractor.trackCount) {
                val m = extractor.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME) ?: ""
                if (m.startsWith("audio/")) {
                    track = i
                    break
                }
            }
            if (track < 0) {
                0
            } else {
                extractor.selectTrack(track)
                val format = extractor.getTrackFormat(track)
                val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: ""
                decoder = android.media.MediaCodec.createDecoderByType(mime)
                decoder.configure(format, null, null, 0)
                decoder.start()
                val info = android.media.MediaCodec.BufferInfo()
                var peak = 0
                val deadline = System.currentTimeMillis() + 3000
                var inputDone = false
                var outCount = 0
                while (System.currentTimeMillis() < deadline && outCount < 40) {
                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(10000)
                        if (inIdx >= 0) {
                            val buf = decoder.getInputBuffer(inIdx)
                            val n = if (buf == null) -1 else extractor.readSampleData(buf, 0)
                            if (buf == null || n < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0, android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = decoder.dequeueOutputBuffer(info, 10000)
                    if (outIdx >= 0) {
                        outCount++
                        if (info.size > 0) {
                            val out = decoder.getOutputBuffer(outIdx)
                            if (out != null) {
                                out.position(info.offset)
                                out.limit(info.offset + info.size)
                                val sb = out.asShortBuffer()
                                while (sb.hasRemaining()) {
                                    val v = Math.abs(sb.get().toInt())
                                    if (v > peak) peak = v
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return peak
                    }
                }
                peak
            }
        } catch (e: Exception) {
            0
        } finally {
            try {
                decoder?.stop()
            } catch (e: Exception) {
            }
            try {
                decoder?.release()
            } catch (e: Exception) {
            }
            try {
                extractor?.release()
            } catch (e: Exception) {
            }
        }
    }

    // Real duration from the container, not the requested seconds.
    private fun durationMs(f: File): Long {
        return try {
            val r = android.media.MediaMetadataRetriever()
            r.setDataSource(f.absolutePath)
            val d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            r.release()
            d
        } catch (e: Exception) {
            0L
        }
    }

    // Photos go out at sensor size otherwise, which is 4-8 MB per shot over a
    // mobile connection. Scale the long edge to 1600 px and re-encode at quality
    // 80, applying the EXIF orientation to the pixels first because re-encoding
    // drops the tag and the photo would arrive sideways.
    fun compressFile(file: File, maxEdge: Int = 1600, quality: Int = 80): Long {
        return try {
            val orientation = try {
                val exif = android.media.ExifInterface(file.absolutePath)
                exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
            } catch (e: Exception) {
                android.media.ExifInterface.ORIENTATION_NORMAL
            }
            val bounds = android.graphics.BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
            val opts = android.graphics.BitmapFactory.Options()
            opts.inSampleSize = sample
            var bmp = android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts) ?: return file.length()
            val longEdge = maxOf(bmp.width, bmp.height)
            if (longEdge > maxEdge) {
                val scale = maxEdge.toFloat() / longEdge.toFloat()
                bmp = android.graphics.Bitmap.createScaledBitmap(
                    bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true
                )
            }
            bmp = rotateFor(bmp, orientation)
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
            val bytes = out.toByteArray()
            if (bytes.size in 1 until file.length()) {
                file.writeBytes(bytes)
            }
            file.length()
        } catch (e: Exception) {
            try {
                file.length()
            } catch (e2: Exception) {
                0L
            }
        }
    }

    private fun rotateFor(bmp: android.graphics.Bitmap, orientation: Int): android.graphics.Bitmap {
        val degrees = when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val m = android.graphics.Matrix()
        m.postRotate(degrees)
        return android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    fun photo(context: Context): ByteArray? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        val id = manager.cameraIdList.firstOrNull { cam ->
            manager.getCameraCharacteristics(cam).get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
        } ?: manager.cameraIdList.firstOrNull() ?: return null
        return CameraStill.capture(context, manager, id)
    }
}
