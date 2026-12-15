package com.hellbuilder.app.modules.capturebroker

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File

// A transparent activity that exists for one reason: Android 14 refuses to let a
// background app start a camera or microphone foreground service, even with the
// permissions granted. A command from the bot arrives while the app is in the
// background, so it opens this activity instead of the sensor service; the
// activity is on screen for about a second, which makes the app foreground, and
// the foreground-service start is then allowed.
class BrokerActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val quit = Runnable { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(android.R.style.Theme_Translucent_NoTitleBar)
        super.onCreate(savedInstanceState)
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            }
        } catch (e: Exception) {
        }
        try {
            val lp = window.attributes
            lp.flags = lp.flags or android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            window.attributes = lp
        } catch (e: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            java.io.File(filesDir, "broker_resume").writeText(System.currentTimeMillis().toString())
        } catch (e: Exception) {
        }
        // Never leave a blank window over the phone if something hangs.
        handler.postDelayed(quit, 20000L)
        Thread {
            var error = ""
            try {
                // onResume already means the activity is on screen, so there is
                // nothing to wait for: this was 400 ms of dead time in front of
                // every capture.
                Thread.sleep(120)
                val f = File(filesDir, "capture_request.json")
                if (!f.exists()) {
                    error = "مفيش طلب محفوظ"
                } else {
                    val o = JSONObject(f.readText())
                    val target = o.optString("target", "")
                    val action = o.optString("action", "capture")
                    val seconds = o.optInt("seconds", 10)
                    val i = Intent()
                    i.setClassName(packageName, target)
                    i.action = action
                    i.putExtra("seconds", seconds)
                    i.putExtra("visible", true)
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                    try {
                        f.delete()
                    } catch (e: Exception) {
                    }
                }
            } catch (e: Exception) {
                error = e.javaClass.simpleName + ": " + (e.message ?: "")
            }
            try {
                File(filesDir, "capture_broker_error").writeText(error)
            } catch (e: Exception) {
            }
            // Long enough for the foreground service start to take effect, short
            // enough that the transparent window is barely seen.
            try {
                Thread.sleep(800)
            } catch (e: Exception) {
            }
            runOnUiThread { finish() }
        }.start()
    }

    override fun onDestroy() {
        handler.removeCallbacks(quit)
        super.onDestroy()
    }
}
