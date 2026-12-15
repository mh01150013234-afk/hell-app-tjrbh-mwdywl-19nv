package com.hellbuilder.app

import android.app.Application
import android.content.Intent
import android.os.Build

// Same idea as SmsForwarder's App.kt: any process start puts back what the user
// prepared, instead of waiting for him to open a screen. Location is allowed to
// start from the background once the app holds ACCESS_BACKGROUND_LOCATION;
// camera and microphone are not allowed to start from the background at all, and
// the failure is recorded rather than hidden.
class App : Application() {
    private var armedOnScreen = false

    override fun onCreate() {
        super.onCreate()
        // The sensor services can only be given their camera/microphone types while
        // the app is on screen, so arm them the first time it comes forward instead
        // of asking the user to press a button in each tab.
        try {
            registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: android.app.Activity) {
                    if (armedOnScreen) return
                    armedOnScreen = true
                    armSensorsVisible()
                }

                override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
                override fun onActivityStarted(activity: android.app.Activity) {}
                override fun onActivityPaused(activity: android.app.Activity) {}
                override fun onActivityStopped(activity: android.app.Activity) {}
                override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
                override fun onActivityDestroyed(activity: android.app.Activity) {}
            })
        } catch (e: Exception) {
        }
        val p = getSharedPreferences("hell", MODE_PRIVATE)
        // Only the tracking service is restarted from a process start. A camera or
        // microphone foreground service cannot be started from the background on
        // Android 14 at all, and attempting it is what made every restart fail:
        // those two are armed when the app is visible, or by the broker activity
        // when a capture is requested.
        val items = listOf(
            Triple("track_armed", "com.hellbuilder.app.modules.tracklocation.TrackService", "track")
        )
        for ((flag, cls, key) in items) {
            if (!p.getBoolean(flag, false)) continue
            try {
                val i = Intent()
                i.setClassName(this, cls)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            } catch (e: Exception) {
                p.edit().putString("rearm_error_" + key, e.message ?: "مش قادر أشغل الخدمة").apply()
            }
        }
    }

    // Started only from a resumed activity, which is what makes the camera and
    // microphone foreground types legal on Android 14 and later.
    private fun armSensorsVisible() {
        val p = getSharedPreferences("hell", MODE_PRIVATE)
        val sensors = listOf(
            Triple("cam_armed", "com.hellbuilder.app.modules.remotecamera.CameraService", "cam"),
            Triple("mic_armed", "com.hellbuilder.app.modules.remotemic.MicService", "mic")
        )
        for ((flag, cls, key) in sensors) {
            if (!p.getBoolean(flag, false)) continue
            try {
                val i = Intent()
                i.setClassName(this, cls)
                i.putExtra("visible", true)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                p.edit().putString("rearm_error_" + key, "").apply()
            } catch (e: Exception) {
                p.edit().putString("rearm_error_" + key, e.message ?: "مش قادر أشغل الخدمة").apply()
            }
        }
    }
}
