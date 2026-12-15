package com.hellbuilder.app

import android.content.Context
import org.json.JSONObject
import java.io.File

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
