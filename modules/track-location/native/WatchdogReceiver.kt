package com.hellbuilder.app.modules.tracklocation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.hellbuilder.app.Telegram

// Fallback for when the phone's battery manager kills the tracking service.
//
// An inexact 15-minute alarm wakes the app, checks the heartbeat the service
// writes, and if the service has gone quiet the bot gets one message saying
// tracking stopped and where the phone was last seen. Alarms are deferred in
// Doze and are not guaranteed, so this is a "you still hear something"
// fallback, not a live tracker.
class WatchdogReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION = "com.hellbuilder.app.WATCHDOG"

        // One-shot alarm used to bring the service back shortly after the app is
        // swiped away.
        fun scheduleRevive(context: Context, seconds: Int, requestCode: Int = 72) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val at = System.currentTimeMillis() + seconds * 1000L
                val i = Intent(context, WatchdogReceiver::class.java).setAction("com.hellbuilder.app.REVIVE")
                var flags = PendingIntent.FLAG_UPDATE_CURRENT
                if (Build.VERSION.SDK_INT >= 23) flags = flags or PendingIntent.FLAG_IMMUTABLE
                val pi = PendingIntent.getBroadcast(context, requestCode, i, flags)
                // Exact where the phone allows it: an exact alarm is one of the few
                // things that lets a foreground service be started from the
                // background on Android 12+, which is the whole point of this alarm.
                val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
                if (exact && Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                } else if (Build.VERSION.SDK_INT >= 23) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, at, pi)
                }
            } catch (e: Exception) {
            }
        }

        fun schedule(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val at = System.currentTimeMillis() + 15 * 60 * 1000L
                // Exact when the phone allows it, so the check lands on time even in
                // Doze; otherwise the inexact idle-safe alarm, which can be delayed.
                val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
                if (exact && Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
                } else if (Build.VERSION.SDK_INT >= 23) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, at, pending(context))
                }
            } catch (e: Exception) {
            }
        }

        private fun pending(context: Context): PendingIntent {
            val i = Intent(context, WatchdogReceiver::class.java).setAction(ACTION)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 23) flags = flags or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(context, 71, i, flags)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
        if (intent.action == "com.hellbuilder.app.REVIVE") {
            if (!prefs.getBoolean("track_armed", false)) return
            try {
                val i = Intent()
                i.setClassName(context.packageName, "com.hellbuilder.app.modules.tracklocation.TrackService")
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
            } catch (e: Exception) {
                prefs.edit().putString("module_error_track", "مش قادر أشغل الخدمة تاني: " + (e.message ?: "")).apply()
            }
            return
        }
        schedule(context)
        val armed = prefs.getBoolean("track_armed", false)
        val beat = prefs.getLong("track_beat", 0L)
        val quiet = if (beat == 0L) 999L else (System.currentTimeMillis() - beat) / 60000
        // Revive first, report second. Before this the watchdog only complained,
        // so a dead service stayed dead until someone opened the app.
        if (armed && quiet >= 3) {
            try {
                val i = Intent()
                i.setClassName(context.packageName, "com.hellbuilder.app.modules.tracklocation.TrackService")
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
            } catch (e: Exception) {
                prefs.edit().putString("module_error_track", "مش قادر أشغل الخدمة تاني: " + (e.message ?: "")).apply()
            }
        }
        if (!prefs.getBoolean("svc_track", false)) return
        if (quiet < 25) return
        val lastAlert = prefs.getLong("watchdog_last_alert", 0L)
        if (System.currentTimeMillis() - lastAlert < 60 * 60 * 1000L) return
        val token = prefs.getString("bot_token", "") ?: ""
        val chat = prefs.getString("bot_chat", "") ?: ""
        if (token.isEmpty() || chat.isEmpty()) return
        val lat = prefs.getString("last_lat", "") ?: ""
        val lon = prefs.getString("last_lon", "") ?: ""
        val where = if (lat.isNotEmpty() && lon.isNotEmpty()) {
            "آخر موقع معروف: https://maps.google.com/?q=" + lat + "," + lon
        } else {
            "مفيش موقع محفوظ."
        }
        // Camera and mic services say nothing themselves once the process is gone,
        // so report whether their preparation is still alive.
        val now = System.currentTimeMillis()
        val extra = StringBuilder()
        if (prefs.getBoolean("cam_armed", false)) {
            val beat = prefs.getLong("cam_beat", 0L)
            val alive = beat > 0 && now - beat < 10 * 60 * 1000L
            extra.append(if (alive) "\nالكاميرا: الخدمة شغالة." else "\nالكاميرا: مش شغالة، هترجع أول ما التطبيق يتفتح.")
        }
        if (prefs.getBoolean("mic_armed", false)) {
            val beat = prefs.getLong("mic_beat", 0L)
            val alive = beat > 0 && now - beat < 10 * 60 * 1000L
            extra.append(if (alive) "\nالمايك: الخدمة شغالة." else "\nالمايك: مش شغال، هيرجع أول ما التطبيق يتفتح.")
        }
        prefs.edit().putLong("watchdog_last_alert", now).apply()
        Thread {
            try {
                Telegram(token, chat).sendText(
                    "التتبع واقف من حوالي " + quiet + " دقيقة (النظام وقّف الخدمة). " + where +
                        extra.toString() +
                        "\nافتح التطبيق ودوس تشغيل الخدمة تاني."
                )
            } catch (e: Exception) {
            }
        }.start()
    }
}
