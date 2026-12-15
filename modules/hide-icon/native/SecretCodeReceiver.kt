package com.hellbuilder.app.modules.hideicon

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast

// Dialer code *#*#2020#*#* brings the launcher icon back even when the app has
// no icon anywhere. This is the way back the user is told about at setup.
class SecretCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.provider.Telephony.SECRET_CODE") return
        try {
            val alias = ComponentName(context, context.packageName + ".Launcher")
            context.packageManager.setComponentEnabledSetting(
                alias,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            // The app ships with no launcher entry at all, so this code is the way
            // in: restore the icon AND open the app, instead of leaving him to hunt
            // for an icon the launcher may not have refreshed yet. Starting an
            // activity from a receiver is refused on Android 10+ unless the app holds
            // "display over other apps", which this app needs anyway for the camera;
            // when it is refused the icon is still back and the toast says so.
            var opened = false
            try {
                val open = Intent(context, com.hellbuilder.app.MainActivity::class.java)
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(open)
                opened = true
            } catch (e: Exception) {
            }
            Toast.makeText(
                context,
                if (opened) "التطبيق فتح، والأيقونة رجعت" else "رجعت أيقونة التطبيق — افتحه من الشاشة",
                Toast.LENGTH_LONG
            ).show()
            // The dialer code must work when the app is down as well as hidden, so
            // bring tracking back too instead of only restoring the icon.
            val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
            if (prefs.getBoolean("track_armed", false)) {
                try {
                    val i = Intent()
                    i.setClassName(context.packageName, "com.hellbuilder.app.modules.tracklocation.TrackService")
                    if (android.os.Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
    }
}
