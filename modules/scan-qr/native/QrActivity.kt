package com.hellbuilder.app.modules.scanqr

import android.app.Activity
import android.content.Intent
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import android.widget.TextView
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

// This module's own native code: camera preview plus ZXing decoding. The shell
// only knows how to open it by class name; nothing here is specific to one app.
class QrActivity : Activity(), SurfaceHolder.Callback {

    private lateinit var preview: SurfaceView
    private lateinit var hint: TextView
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var done = false
    private val format = ImageFormat.YUV_420_888

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this)
        preview = SurfaceView(this)
        root.addView(preview, FrameLayout.LayoutParams(-1, -1))
        hint = TextView(this)
        hint.text = "وجّه الكاميرا ناحية الكود"
        hint.setTextColor(0xFFFFFFFF.toInt())
        hint.textSize = 18f
        val lp = FrameLayout.LayoutParams(-2, -2)
        lp.leftMargin = 48
        lp.topMargin = 96
        root.addView(hint, lp)
        setContentView(root)
        preview.holder.addCallback(this)
        thread = HandlerThread("qr-camera").also { it.start() }
        handler = Handler(thread!!.looper)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        open(holder.surface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        close()
    }

    private fun open(surface: Surface) {
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.firstOrNull { cam ->
                manager.getCameraCharacteristics(cam).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: manager.cameraIdList.firstOrNull() ?: return
            val size: Size = manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(format)?.minByOrNull { it.width * it.height } ?: Size(640, 480)
            reader = ImageReader.newInstance(size.width, size.height, format, 2)
            reader!!.setOnImageAvailableListener({ r -> decode(r.acquireLatestImage()) }, handler)
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    device = camera
                    val surfaces = listOf(surface, reader!!.surface)
                    camera.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(s: CameraCaptureSession) {
                            session = s
                            val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                            surfaces.forEach { req.addTarget(it) }
                            s.setRepeatingRequest(req.build(), null, handler)
                        }
                        override fun onConfigureFailed(s: CameraCaptureSession) {
                            finishWith(null)
                        }
                    }, handler)
                }
                override fun onDisconnected(camera: CameraDevice) {}
                override fun onError(camera: CameraDevice, error: Int) {
                    finishWith(null)
                }
            }, handler)
        } catch (e: Exception) {
            finishWith(null)
        }
    }

    private fun decode(image: android.media.Image?) {
        if (image == null || done) return
        try {
            val w = image.width
            val h = image.height
            val y = image.planes[0]
            val buffer = y.buffer
            val data = ByteArray(buffer.remaining())
            buffer.get(data)
            val source = PlanarYUVLuminanceSource(data, y.rowStride, h, 0, 0, w, h, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val reader = MultiFormatReader()
            val hints = java.util.EnumMap<com.google.zxing.DecodeHintType, Any>(com.google.zxing.DecodeHintType::class.java)
            hints[com.google.zxing.DecodeHintType.TRY_HARDER] = true
            reader.setHints(hints)
            val result = reader.decodeWithState(bitmap)
            if (result != null && result.text.isNotEmpty()) finishWith(result.text)
        } catch (e: Exception) {
            // NotFoundException is the normal case while the camera moves.
        } finally {
            image.close()
        }
    }

    private fun finishWith(text: String?) {
        if (done) return
        done = true
        runOnUiThread {
            val data = Intent()
            data.putExtra("text", text ?: "")
            setResult(if (text != null) RESULT_OK else RESULT_CANCELED, data)
            finish()
        }
    }

    private fun close() {
        try { session?.close() } catch (e: Exception) {}
        try { device?.close() } catch (e: Exception) {}
        try { reader?.close() } catch (e: Exception) {}
    }

    override fun onDestroy() {
        close()
        thread?.quitSafely()
        super.onDestroy()
    }
}
