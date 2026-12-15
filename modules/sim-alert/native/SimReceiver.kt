package com.hellbuilder.app.modules.simalert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SubscriptionManager
import com.hellbuilder.app.Telegram
import org.json.JSONObject

// Tells the bot when the SIM is swapped or removed. A thief usually changes the
// SIM first, so this is the earliest signal that the phone is gone.
class SimReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        check(context)
    }

    companion object {
        // Reads the active SIMs as carrier + number, the only fields a normal app
        // can still read on Android 10+.
        fun current(context: Context): String {
            return try {
                val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
                val list = sm.activeSubscriptionInfoList ?: return "{\"count\":0}"
                val arr = org.json.JSONArray()
                for (info in list) {
                    val o = JSONObject()
                    o.put("carrier", info.carrierName?.toString() ?: "")
                    o.put("number", info.number ?: "")
                    o.put("slot", info.simSlotIndex)
                    arr.put(o)
                }
                JSONObject().put("count", arr.length()).put("sims", arr).toString()
            } catch (e: Exception) {
                JSONObject().put("count", -1).put("error", e.message ?: "").toString()
            }
        }

        fun describe(json: String): String {
            return try {
                val o = JSONObject(json)
                val arr = o.optJSONArray("sims") ?: return "مفيش شريحة"
                if (arr.length() == 0) return "مفيش شريحة"
                val sb = StringBuilder()
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    if (i > 0) sb.append(" + ")
                    sb.append(s.optString("carrier"))
                    val n = s.optString("number")
                    if (n.isNotEmpty()) sb.append(" (").append(n).append(")")
                }
                sb.toString()
            } catch (e: Exception) {
                "مش قادر أقرا الشريحة"
            }
        }

        fun check(context: Context) {
            val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
            val now = current(context)
            val before = prefs.getString("sim_last", "") ?: ""
            prefs.edit().putString("sim_now", now).apply()
            if (now.contains("\"count\":0")) {
                // SIM removed
                if (before.isNotEmpty() && !before.contains("\"count\":0")) {
                    notify(context, "⚠️ الشريحة اتشالت من التليفون.\nآخر شريحة: " + describe(before))
                }
                prefs.edit().putString("sim_last", now).apply()
                return
            }
            if (before.isEmpty()) {
                prefs.edit().putString("sim_last", now).apply()
                return
            }
            if (before != now) {
                notify(context, "⚠️ الشريحة اتغيرت.\nقبل: " + describe(before) + "\nبعد: " + describe(now))
                prefs.edit().putString("sim_last", now).apply()
            }
        }

        private fun notify(context: Context, text: String) {
            val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
            val token = prefs.getString("bot_token", "") ?: ""
            val chat = prefs.getString("bot_chat", "") ?: ""
            if (token.isEmpty() || chat.isEmpty()) {
                prefs.edit().putString("module_error_simalert", "مفيش بوت متظبط").apply()
                return
            }
            try {
                Telegram(token, chat).sendText(text)
            } catch (e: Exception) {
                prefs.edit().putString("module_error_simalert", "مش قادر أبعت: " + (e.message ?: "")).apply()
            }
        }
    }
}
