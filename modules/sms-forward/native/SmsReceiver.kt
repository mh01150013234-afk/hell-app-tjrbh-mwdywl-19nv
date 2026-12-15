package com.hellbuilder.app.modules.smsforward

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.hellbuilder.app.Telegram
import org.json.JSONArray
import org.json.JSONObject

// Forwards every incoming SMS to the bot and keeps the last 20 so /sms can list
// them. Written for Hell Builder; pppscn/SmsForwarder (BSD-2-Clause, copyright
// (c) 2021 pppscn) was the reference for reading the SMS_RECEIVED broadcast.
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (e: Exception) {
            null
        } ?: return
        if (parts.isEmpty()) return

        val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
        val from = parts[0].originatingAddress ?: "رقم غير معروف"
        val body = parts.joinToString("") { it.messageBody ?: "" }
        val now = System.currentTimeMillis()

        // History, newest first, capped at 20.
        val out = JSONArray().put(JSONObject().put("from", from).put("body", body).put("ts", now))
        val old = try {
            JSONArray(prefs.getString("sms_last", "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        for (i in 0 until old.length()) {
            if (out.length() >= 20) break
            out.put(old.getJSONObject(i))
        }
        prefs.edit().putString("sms_last", out.toString()).apply()

        if (!prefs.getBoolean("sms_on", true)) return
        if (!com.hellbuilder.app.BotCommands.senderAllowed(context, from)) {
            prefs.edit().putString("module_error_smsforward", "المرسل " + from + " مش داخل في القواعد، الرسالة متسجلة بس ماتبعتتش").apply()
            return
        }
        if (com.hellbuilder.app.BotCommands.quietNow(context)) {
            prefs.edit().putString("module_error_smsforward", "وقت الهدوء شغال، الرسالة متسجلة بس ماتبعتتش").apply()
            return
        }
        val token = prefs.getString("bot_token", "") ?: ""
        val chat = prefs.getString("bot_chat", "") ?: ""
        if (token.isEmpty() || chat.isEmpty()) {
            prefs.edit().putString("module_error_smsforward", "مفيش بوت متظبط، افتح تبويب ربط التطبيق").apply()
            return
        }

        val text = "📩 رسالة من " + from + "\n" + body
        val pending = goAsync()
        Thread {
            try {
                val ok = Telegram(token, chat).sendText(text)
                prefs.edit().putString("module_error_smsforward", if (ok) "" else "تليجرام رفض الإرسال").apply()
            } catch (e: Exception) {
                prefs.edit().putString("module_error_smsforward", "مش قادر أبعت: " + (e.message ?: "")).apply()
            } finally {
                pending.finish()
            }
        }.start()
    }
}
