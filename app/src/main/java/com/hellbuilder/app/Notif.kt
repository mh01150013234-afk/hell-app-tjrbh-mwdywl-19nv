package com.hellbuilder.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

// One notification for every foreground service in the app.
//
// Each service must call startForeground, but they all pass the same id and the
// same channel, so the phone shows a single quiet line instead of one icon per
// service. Stopping one service detaches it without removing the notification
// while another is still alive, and the last one to stop clears it.
object Notif {
    const val CHANNEL_ID = "hell_one"
    const val ID = 4200

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CHANNEL_ID, "مزامنة", NotificationManager.IMPORTANCE_MIN)
            ch.setSound(null, null)
            ch.enableVibration(false)
            ch.setShowBadge(false)
            ch.setDescription(null)
            if (Build.VERSION.SDK_INT >= 29) ch.setLockscreenVisibility(Notification.VISIBILITY_SECRET)
            nm.createNotificationChannel(ch)
        } catch (e: Exception) {
        }
    }

    fun build(context: Context): Notification {
        // No content intent on purpose. The notification is visible on the lock
        // screen and in the shade, so a tap that opened the app would hand anyone
        // holding the phone the whole thing. A tap now does nothing at all.
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText("شغال في الخلفية")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    // True when any of the app's services is still supposed to be running.
    fun othersAlive(context: Context): Boolean {
        val p = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
        // The ready flags are cleared by each service when it is destroyed, so a
        // service that died does not keep the notification alive for ever.
        return p.getBoolean("svc_track", false) || p.getBoolean("cam_ready", false) || p.getBoolean("mic_ready", false)
    }

    fun cancelIfIdle(context: Context) {
        if (othersAlive(context)) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(ID)
        } catch (e: Exception) {
        }
    }
}
