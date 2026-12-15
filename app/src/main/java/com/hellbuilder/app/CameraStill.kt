package com.hellbuilder.app

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// One-shot JPEG capture with Camera2, no preview window.
//
// Every way this can fail records why in lastError, because the phone only ever
// showed "no photo" and that hid four different failures: the camera could not be
// opened, the session could not be configured, the capture request was rejected,
// or the frame never arrived.
//
// The first version of this took the still in the same callback that configured
// the session, with no repeating request at all. Auto exposure had never run, so
// the sensor used its default exposure and the JPEG came back pure white in
// daylight. Now a repeating request runs first, the capture waits for the exposure
// to converge (bounded at 1.5 s, so a dark room cannot stall it), the exposure is
// locked into the still request, and a frame that is still uniformly bright is
// retaken once instead of being sent as the answer.
object CameraStill {

    @Volatile var lastError: String = ""
    // Mean brightness of the frame that was returned, 0..255, or -1 if unknown.
    @Volatile var lastLuma: Int = -1
    // How many frames were taken; more than one means the first was blown out.
    @Volatile var lastAttempts: Int = 0

    private const val BLOWN = 240
    private const val CONVERGE_MS = 1500L

    fun capture(context: Context, manager: CameraManager, cameraId: String): ByteArray? {
        lastError = ""
        lastLuma = -1
        lastAttempts = 0
        var best: ByteArray? = null
        var bestLuma = -1
        for (attempt in 1..2) {
            val bytes = shot(manager, cameraId)
            if (bytes == null || bytes.isEmpty()) {
                // A hard failure (no camera, no permission, session rejected) does
                // not get better by trying again.
                return if (best != null) best else null
            }
            val luma = meanLuma(bytes)
            lastAttempts = attempt
            best = bytes
            bestLuma = luma
            if (luma < 0 || luma <= BLOWN) break
            // Uniformly bright: the exposure had not settled. One more frame.
            try {
                Thread.sleep(250)
            } catch (e: Exception) {
            }
        }
        lastLuma = bestLuma
        return best
    }

    private fun shot(manager: CameraManager, cameraId: String): ByteArray? {
        val thread = HandlerThread("hell-camera")
        thread.start()
        val handler = Handler(thread.looper)
        val done = CountDownLatch(1)
        val configured = CountDownLatch(1)
        val converged = AtomicBoolean(false)
        val expectFinal = AtomicBoolean(false)
        var result: ByteArray? = null
        var device: CameraDevice? = null
        var reader: ImageReader? = null
        var session: CameraCaptureSession? = null
        var stage = "open"
        try {
            val size = pickSize(manager, cameraId)
            reader = ImageReader.newInstance(size.first, size.second, ImageFormat.JPEG, 3)
            val surface = reader.surface
            reader.setOnImageAvailableListener({ r ->
                try {
                    val image = r.acquireLatestImage()
                    if (image != null) {
                        if (expectFinal.get()) {
                            val buf = image.planes[0].buffer
                            val arr = ByteArray(buf.remaining())
                            buf.get(arr)
                            result = arr
                        }
                        image.close()
                    }
                } catch (e: Exception) {
                    lastError = "read image: " + (e.message ?: "")
                } finally {
                    if (expectFinal.get()) done.countDown()
                }
            }, handler)
            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    device = camera
                    stage = "session"
                    try {
                        camera.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                session = s
                                configured.countDown()
                            }

                            override fun onConfigureFailed(s: CameraCaptureSession) {
                                lastError = "session configure failed"
                                configured.countDown()
                            }
                        }, handler)
                    } catch (e: Exception) {
                        lastError = "create session: " + (e.message ?: "")
                        configured.countDown()
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    lastError = "camera disconnected"
                    configured.countDown()
                    done.countDown()
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    lastError = "open error " + error
                    configured.countDown()
                    done.countDown()
                }
            }, handler)
            if (!configured.await(8, TimeUnit.SECONDS)) {
                if (lastError.isEmpty()) lastError = "timeout at " + stage
                return null
            }
            val s = session ?: return null
            if (lastError.isNotEmpty()) return null

            // Warm up: let auto exposure and auto focus actually run. Without this
            // the still is the first frame the sensor ever produces.
            stage = "warmup"
            try {
                val preview = device!!.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                preview.addTarget(surface)
                setQuietly(preview, CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                setQuietly(preview, CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                setQuietly(preview, CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                setQuietly(preview, CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                s.setRepeatingRequest(preview.build(), object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, res: TotalCaptureResult) {
                        val ae = res.get(CaptureResult.CONTROL_AE_STATE)
                        if (ae == null ||
                            ae == CaptureResult.CONTROL_AE_STATE_CONVERGED ||
                            ae == CaptureResult.CONTROL_AE_STATE_LOCKED
                        ) {
                            converged.set(true)
                        }
                    }
                }, handler)
                val deadline = System.currentTimeMillis() + CONVERGE_MS
                while (!converged.get() && System.currentTimeMillis() < deadline) {
                    try {
                        Thread.sleep(50)
                    } catch (e: Exception) {
                    }
                }
                // Stop the stream, let any frame already on its way land and be
                // dropped, then take the still with the exposure it settled on.
                try {
                    s.stopRepeating()
                } catch (e: Exception) {
                }
                try {
                    Thread.sleep(150)
                } catch (e: Exception) {
                }
            } catch (e: Exception) {
                lastError = "warmup: " + (e.message ?: "")
            }

            stage = "capture"
            expectFinal.set(true)
            try {
                val req = device!!.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
                req.addTarget(surface)
                setQuietly(req, CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                setQuietly(req, CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                setQuietly(req, CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                // Hold the exposure that just converged instead of starting over.
                setQuietly(req, CaptureRequest.CONTROL_AE_LOCK, true)
                setQuietly(req, CaptureRequest.CONTROL_AWB_LOCK, true)
                setQuietly(req, CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                setQuietly(req, CaptureRequest.JPEG_ORIENTATION, 90)
                s.capture(req.build(), object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                        lastError = "capture failed: " + failure.reason
                        done.countDown()
                    }
                }, handler)
            } catch (e: Exception) {
                lastError = "request: " + (e.message ?: "")
                return null
            }
            if (!done.await(12, TimeUnit.SECONDS)) {
                if (lastError.isEmpty()) lastError = "timeout at " + stage
                return null
            }
            if (lastError.isNotEmpty()) return null
            return result
        } catch (e: Exception) {
            lastError = "exception at " + stage + ": " + e.javaClass.simpleName + " " + (e.message ?: "")
            return null
        } finally {
            try {
                session?.close()
            } catch (e: Exception) {
            }
            try {
                device?.close()
            } catch (e: Exception) {
            }
            try {
                reader?.close()
            } catch (e: Exception) {
            }
            thread.quitSafely()
        }
    }

    // Mean brightness of a small grid of the frame. A JPEG that decodes to almost
    // pure white is the signature of a frame taken before the exposure settled.
    private fun meanLuma(jpeg: ByteArray): Int {
        return try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
            var sample = 1
            while (bounds.outWidth > 0 && bounds.outWidth / (sample * 2) >= 64) sample *= 2
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts) ?: return -1
            var sum = 0L
            var count = 0L
            val stepX = maxOf(1, bmp.width / 32)
            val stepY = maxOf(1, bmp.height / 32)
            var y = 0
            while (y < bmp.height) {
                var x = 0
                while (x < bmp.width) {
                    val p = bmp.getPixel(x, y)
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    sum += (r * 299 + g * 587 + b * 114) / 1000
                    count++
                    x += stepX
                }
                y += stepY
            }
            bmp.recycle()
            if (count == 0L) -1 else (sum / count).toInt()
        } catch (e: Exception) {
            -1
        }
    }

    private fun setQuietly(req: CaptureRequest.Builder, key: CaptureRequest.Key<*>, value: Any) {
        try {
            @Suppress("UNCHECKED_CAST")
            (req as CaptureRequest.Builder).set(key as CaptureRequest.Key<Any>, value)
        } catch (e: Exception) {
            // The sensor does not support this control; leaving it out is fine.
        }
    }

    private fun pickSize(manager: CameraManager, id: String): Pair<Int, Int> {
        return try {
            val map = manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(ImageFormat.JPEG)
            if (sizes == null || sizes.isEmpty()) {
                1280 to 720
            } else {
                val fit = sizes.filter { it.width <= 1920 && it.height <= 1080 }.maxByOrNull { it.width.toLong() * it.height }
                val pick = fit ?: sizes.minByOrNull { it.width.toLong() * it.height }!!
                pick.width to pick.height
            }
        } catch (e: Exception) {
            1280 to 720
        }
    }
}
