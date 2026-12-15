package com.hellbuilder.app.modules.smscommand

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsManager

// Answers a command that arrives by SMS when the phone has no data connection.
// Only a number the user stored in the app is accepted, and every reply is a
// plain SMS back to that number.
class SmsCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (e: Exception) {
            null
        } ?: return
        if (parts.isEmpty()) return
        val from = parts[0].originatingAddress ?: return
        val body = parts.joinToString("") { it.messageBody ?: "" }.trim()
        val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("smscmd_on", true)) return
        val trusted = (prefs.getString("smscmd_number", "") ?: "").filter { it.isDigit() }
        val fromDigits = from.filter { it.isDigit() }
        if (trusted.length < 6 || !(fromDigits.endsWith(trusted) || trusted.endsWith(fromDigits))) return
        val lower = body.lowercase()
        if (!lower.startsWith("hb#")) return
        val cmd = lower.removePrefix("hb#").trim()
        val reply = when {
            cmd.startsWith("loc") -> {
                val lat = prefs.getString("last_lat", "") ?: ""
                val lon = prefs.getString("last_lon", "") ?: ""
                if (lat.isEmpty() || lon.isEmpty()) "مفيش موقع محفوظ لسه" else "الموقع: https://maps.google.com/?q=" + lat + "," + lon
            }
            cmd.startsWith("status") -> {
                val on = prefs.getBoolean("svc_track", false)
                "الخدمة " + (if (on) "شغالة" else "واقفة")
            }
            cmd.startsWith("stop") -> {
                prefs.edit().putBoolean("track_armed", false).putBoolean("svc_track", false).apply()
                "اتوقفت. ترجعها من التطبيق"
            }
            cmd.startsWith("show") -> {
                try {
                    val alias = android.content.ComponentName(context, context.packageName + ".Launcher")
                    context.packageManager.setComponentEnabledSetting(
                        alias,
                        android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        android.content.pm.PackageManager.DONT_KILL_APP
                    )
                    "رجعت الأيقونة"
                } catch (e: Exception) {
                    "مش قادر أرجّع الأيقونة"
                }
            }
            cmd.startsWith("start") -> {
                prefs.edit().putBoolean("track_armed", true).apply()
                try {
                    val i = Intent()
                    i.setClassName(context.packageName, "com.hellbuilder.app.modules.tracklocation.TrackService")
                    if (android.os.Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
                    "شغلت الخدمة"
                } catch (e: Exception) {
                    "مش قادر أشغل الخدمة: " + (e.message ?: "")
                }
            }
            else -> "أوامر: hb#loc و hb#status و hb#show و hb#start و hb#stop"
        }
        try {
            val sms = if (android.os.Build.VERSION.SDK_INT >= 31) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            sms.sendTextMessage(from, null, reply, null, null)
            prefs.edit().putString("module_error_smscommand", "").apply()
        } catch (e: Exception) {
            prefs.edit().putString("module_error_smscommand", "مش قادر أرد برسالة: " + (e.message ?: "")).apply()
        }
    }
}
