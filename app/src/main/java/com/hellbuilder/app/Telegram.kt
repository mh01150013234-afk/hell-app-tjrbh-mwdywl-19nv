package com.hellbuilder.app

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

// Thin wrapper over the Telegram Bot API. Every call needs the bot token and
// the chat id the user paired in Hell Builder's connection step.
class Telegram(private val token: String, private val chatId: String) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(40, TimeUnit.SECONDS)
        .build()

    private fun base(): String = "https://api.telegram.org/bot" + token

    fun sendText(text: String): Boolean {
        val body = "chat_id=" + enc(chatId) + "&text=" + enc(text)
        val req = Request.Builder()
            .url(base() + "/sendMessage")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return run(req) != null
    }

    // The bot's own menu: the "/" list Telegram shows and the keyboard buttons,
    // both built from the modules this app actually has.
    fun setCommands(commands: List<String>): Boolean {
        val arr = org.json.JSONArray()
        for (c in commands) {
            val o = JSONObject()
            o.put("command", c)
            o.put("description", "/" + c)
            arr.put(o)
        }
        val body = "commands=" + enc(arr.toString()) + "&scope=" + enc("{\"type\":\"all_private_chats\"}")
        val req = Request.Builder()
            .url(base() + "/setMyCommands")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return run(req) != null
    }

    fun sendKeyboard(text: String, buttons: List<Pair<String, String>>): Boolean {
        val rows = org.json.JSONArray()
        for (b in buttons) {
            val row = org.json.JSONArray()
            val btn = JSONObject()
            // Telegram sends the button's text as the message, so the text has to
            // be the command itself, otherwise tapping it does nothing.
            btn.put("text", b.first)
            row.put(btn)
            rows.put(row)
        }
        val markup = JSONObject()
        markup.put("keyboard", rows)
        markup.put("resize_keyboard", true)
        val body = "chat_id=" + enc(chatId) + "&text=" + enc(text) + "&reply_markup=" + enc(markup.toString())
        val req = Request.Builder()
            .url(base() + "/sendMessage")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return run(req) != null
    }

    // A message with buttons under it. The second value of each pair is the data
    // that comes back in a callback_query when the button is tapped.
    fun sendInline(text: String, buttons: List<Pair<String, String>>): Boolean {
        val rows = org.json.JSONArray()
        var i = 0
        while (i < buttons.size) {
            val row = org.json.JSONArray()
            var k = i
            while (k < minOf(i + 2, buttons.size)) {
                val b = JSONObject()
                b.put("text", buttons[k].first)
                b.put("callback_data", buttons[k].second)
                row.put(b)
                k++
            }
            rows.put(row)
            i += 2
        }
        val markup = JSONObject()
        markup.put("inline_keyboard", rows)
        val body = "chat_id=" + enc(chatId) + "&text=" + enc(text) + "&reply_markup=" + enc(markup.toString())
        val req = Request.Builder()
            .url(base() + "/sendMessage")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return run(req) != null
    }

    // Telegram waits for this after a button tap; without it the button spins.
    fun answerCallback(id: String, text: String): Boolean {
        val body = "callback_query_id=" + enc(id) + "&text=" + enc(text)
        val req = Request.Builder()
            .url(base() + "/answerCallbackQuery")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return run(req) != null
    }

    fun sendLocation(lat: Double, lon: Double, caption: String): Boolean {
        val body = "chat_id=" + enc(chatId) + "&latitude=" + lat + "&longitude=" + lon + "&text=" + enc(caption)
        val req = Request.Builder()
            .url(base() + "/sendLocation")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return run(req) != null
    }

    fun sendFile(kind: String, file: File, caption: String): Boolean {
        val media = "application/octet-stream".toMediaType()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("caption", caption)
            .addFormDataPart(kind, file.name, file.asRequestBody(media))
            .build()
        val req = Request.Builder().url(base() + "/send" + kind.replaceFirstChar { it.uppercase() }).post(body).build()
        return run(req) != null
    }

    // Returns the pending updates as raw JSON, or null when the long poll fails.
    fun getUpdates(offset: Long): JSONObject? {
        val req = Request.Builder()
            .url(base() + "/getUpdates?timeout=25&offset=" + offset)
            .get()
            .build()
        val text = run(req) ?: return null
        return try {
            JSONObject(text)
        } catch (e: Exception) {
            null
        }
    }

    private fun run(req: Request): String? {
        return try {
            http.newCall(req).execute().use { resp -> if (resp.isSuccessful) resp.body?.string() else null }
        } catch (e: Exception) {
            null
        }
    }

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}

// Anything the app could not upload is kept here and retried, instead of being
// deleted on the first failed send. A photo taken in a dead spot used to be lost;
// now it waits and goes out when the phone has a connection again.
//
// Files: filesDir/outbox/<time>_<kind>.bin plus a .json with the caption.
// The tracking service drains the folder from its poll loop, so the retry needs
// no extra dependency and no extra process.
object Outbox {

    private fun dir(context: Context): File {
        val d = File(context.filesDir, "outbox")
        try {
            if (!d.exists()) d.mkdirs()
        } catch (e: Exception) {
        }
        return d
    }

    fun enqueue(context: Context, kind: String, source: File, caption: String): Boolean {
        return try {
            val d = dir(context)
            val stamp = System.currentTimeMillis()
            val bin = File(d, stamp.toString() + "_" + kind + ".bin")
            source.copyTo(bin, overwrite = true)
            val meta = JSONObject()
            meta.put("kind", kind)
            meta.put("caption", caption)
            meta.put("file", bin.name)
            File(d, bin.name + ".json").writeText(meta.toString())
            // Keep the folder from growing without limit on a phone that never
            // gets a connection again.
            val all = d.listFiles()?.filter { it.name.endsWith(".json") }?.sortedBy { it.name } ?: emptyList()
            if (all.size > 20) {
                for (old in all.take(all.size - 20)) {
                    val name = old.name.removeSuffix(".json")
                    try { File(d, name).delete() } catch (e: Exception) {}
                    try { old.delete() } catch (e: Exception) {}
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun pending(context: Context): Int {
        return try {
            dir(context).listFiles()?.count { it.name.endsWith(".json") } ?: 0
        } catch (e: Exception) {
            0
        }
    }

    // Sends what is waiting, oldest first, and stops at the first failure so the
    // order is kept and a dead connection does not burn through every item.
    fun drain(context: Context, token: String, chat: String): Int {
        if (token.isEmpty() || chat.isEmpty()) return 0
        val d = dir(context)
        val metas = d.listFiles()?.filter { it.name.endsWith(".json") }?.sortedBy { it.name } ?: return 0
        var sent = 0
        val bot = Telegram(token, chat)
        for (metaFile in metas) {
            try {
                val o = JSONObject(metaFile.readText())
                val bin = File(d, o.optString("file", ""))
                if (!bin.exists()) {
                    metaFile.delete()
                    continue
                }
                val ok = bot.sendFile(o.optString("kind", "photo"), bin, o.optString("caption", ""))
                if (!ok) break
                sent++
                try { bin.delete() } catch (e: Exception) {}
                try { metaFile.delete() } catch (e: Exception) {}
            } catch (e: Exception) {
                break
            }
        }
        return sent
    }
}
