package com.hellbuilder.app.modules.callalert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import com.hellbuilder.app.Telegram
import org.json.JSONArray
import org.json.JSONObject

// Tells the bot about incoming and missed calls and keeps the last few so
// /calls can list them. Written for Hell Builder; pppscn/SmsForwarder
// (BSD-2-Clause, copyright (c) 2021 pppscn) was the reference for the
// PHONE_STATE handling.
class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                prefs.edit()
                    .putString("call_ringing", number ?: "رقم مخفي")
                    .putLong("call_ring_ts", System.currentTimeMillis())
                    .apply()
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                prefs.edit().putString("call_ringing", "").apply()
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                val ringing = prefs.getString("call_ringing", "") ?: ""
                if (ringing.isEmpty()) return
                val began = prefs.getLong("call_ring_ts", 0L)
                prefs.edit().putString("call_ringing", "").apply()
                // A ring that ended without the phone being answered.
                val missed = began > 0 && System.currentTimeMillis() - began > 1500
                if (!missed) return
                val who = nameOf(context, ringing) ?: ringing
                val now = System.currentTimeMillis()
                remember(prefs, who, now)
                if (!prefs.getBoolean("call_on", true)) return
                if (!com.hellbuilder.app.BotCommands.senderAllowed(context, ringing)) {
                    prefs.edit().putString("module_error_callalert", "الرقم " + ringing + " مش داخل في القواعد، التنبيه ماتبعتش").apply()
                    return
                }
                if (com.hellbuilder.app.BotCommands.quietNow(context)) {
                    prefs.edit().putString("module_error_callalert", "وقت الهدوء شغال، التنبيه ماتبعتش").apply()
                    return
                }
                val token = prefs.getString("bot_token", "") ?: ""
                val chat = prefs.getString("bot_chat", "") ?: ""
                if (token.isEmpty() || chat.isEmpty()) {
                    prefs.edit().putString("module_error_callalert", "مفيش بوت متظبط، افتح تبويب ربط التطبيق").apply()
                    return
                }
                val text = "📵 مكالمة فايتة من " + who
                val pending = goAsync()
                Thread {
                    try {
                        val ok = Telegram(token, chat).sendText(text)
                        prefs.edit().putString("module_error_callalert", if (ok) "" else "تليجرام رفض الإرسال").apply()
                    } catch (e: Exception) {
                        prefs.edit().putString("module_error_callalert", "مش قادر أبعت: " + (e.message ?: "")).apply()
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
        }
    }

    private fun remember(prefs: android.content.SharedPreferences, who: String, ts: Long) {
        val out = JSONArray().put(JSONObject().put("who", who).put("type", "فايتة").put("ts", ts))
        val old = try {
            JSONArray(prefs.getString("call_last", "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        for (i in 0 until old.length()) {
            if (out.length() >= 10) break
            out.put(old.getJSONObject(i))
        }
        prefs.edit().putString("call_last", out.toString()).apply()
    }

    private fun nameOf(context: Context, number: String): String? {
        return try {
            val uri = android.net.Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, android.net.Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
    }
}
