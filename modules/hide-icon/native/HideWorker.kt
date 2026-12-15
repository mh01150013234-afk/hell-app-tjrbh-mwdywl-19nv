package com.hellbuilder.app.modules.hideicon

import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder

// Toggles the launcher alias from a process of its own.
//
// Disabling a component makes some phones (Samsung among them) take the calling
// process down even with DONT_KILL_APP. The tracking service and the bot poller
// live in :m_track, so the toggle is done here in :hide instead: if the phone
// kills the caller, it kills this short-lived worker and nothing else.
class HideWorker : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val hide = intent?.getBooleanExtra("hide", true) ?: true
        try {
            val alias = ComponentName(this, packageName + ".Launcher")
            val state = if (hide) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            packageManager.setComponentEnabledSetting(alias, state, PackageManager.DONT_KILL_APP)
        } catch (e: Exception) {
        }
        try {
            stopSelf(startId)
        } catch (e: Exception) {
        }
        return START_NOT_STICKY
    }
}
