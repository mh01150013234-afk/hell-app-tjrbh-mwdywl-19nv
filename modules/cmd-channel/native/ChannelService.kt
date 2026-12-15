package com.hellbuilder.app.modules.cmdchannel

import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.hellbuilder.app.Notif
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

// A second command channel that does not go through Telegram: it subscribes to an
// ntfy topic and drops whatever arrives into a queue directory the tracking
// service reads. It exists so a command can still arrive when the bot token is
// wrong, the bot is blocked, or Telegram is unreachable.
//
// Declared with foregroundServiceType="specialUse", never dataSync: Android 15
// caps dataSync services at six hours in twenty-four and then calls onTimeout.
//
// Four things this service must never do, because each one loses a command
// without telling anybody:
//  - accept a topic that the server does not deliver back to us (probe on open);
//  - miss commands published while the socket was down (catch-up poll with since);
//  - run the same command twice after a reconnect (message ids are remembered);
//  - overwrite a command that arrived at the same moment as another (one file per
//    command, written to a temp name and renamed into place).
class ChannelService : Service() {

    private var socket: WebSocket? = null
    @Volatile private var stopped = true
    @Volatile private var retrying = false
    private var attempt = 0
    private val backoff = longArrayOf(2000L, 5000L, 10000L, 30000L, 60000L, 120000L, 300000L)
    @Volatile private var probeNonce = ""
    private var poller: Thread? = null

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    private val pollHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val plain = "text/plain".toMediaType()

    override fun onBind(intent: Intent?): IBinder? = null

    private fun prefs() = getSharedPreferences("hell", MODE_PRIVATE)

    private fun file(name: String): File = File(filesDir, name)

    private fun readFile(name: String): String {
        return try {
            file(name).readText().trim()
        } catch (e: Exception) {
            ""
        }
    }

    private fun writeFile(name: String, text: String) {
        try {
            file(name).writeText(text)
        } catch (e: Exception) {
        }
    }

    // The topic can also come from a file so the value the user saved is readable
    // from this process even if its cached preferences are older.
    private fun topic(): String {
        val fromFile = readFile("chan_topic")
        val raw = if (fromFile.isNotEmpty()) fromFile else (prefs().getString("chan_topic", "") ?: "")
        return raw.trim().trim('/')
    }

    private fun server(): String {
        val fromFile = readFile("chan_server")
        val raw = if (fromFile.isNotEmpty()) fromFile else (prefs().getString("chan_server", "https://ntfy.sh") ?: "https://ntfy.sh")
        val s = raw.trim().trimEnd('/')
        return if (s.isEmpty()) "https://ntfy.sh" else s
    }

    // Every piece of state is a file: this service runs in its own process, so a
    // preference written here is invisible to the app and to the tracking service.
    private fun state(text: String) {
        writeFile("chan_state", text + "|" + System.currentTimeMillis())
    }

    private fun beat() {
        writeFile("chan_beat", System.currentTimeMillis().toString())
    }

    private fun typeMask(): Int {
        if (Build.VERSION.SDK_INT < 34) return 0
        return android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: "start"
        if (action == "stop") {
            stopped = true
            try {
                socket?.close(1000, "stop")
            } catch (e: Exception) {
            }
            state("واقفة (اتقفلت من التطبيق)")
            stopSelf()
            return START_NOT_STICKY
        }
        Notif.ensure(this)
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                androidx.core.app.ServiceCompat.startForeground(this, Notif.ID, Notif.build(this), typeMask())
            } else {
                startForeground(Notif.ID, Notif.build(this))
            }
            prefs().edit().putString("module_error_cmdchannel", "").apply()
        } catch (e: Exception) {
            prefs().edit().putString("module_error_cmdchannel", "مش قادر أشغّل قناة الأوامر: " + (e.message ?: "")).apply()
            state("مش قادرة تشتغل: " + (e.message ?: ""))
            stopSelf()
            return START_NOT_STICKY
        }
        if (topic().isEmpty()) {
            prefs().edit().putString("module_error_cmdchannel", "مفيش موضوع (topic) متسجل").apply()
            state("مش متظبطة (مفيش موضوع)")
            stopSelf()
            return START_NOT_STICKY
        }
        stopped = false
        attempt = 0
        connect()
        startPoller()
        return START_STICKY
    }

    private fun connect() {
        if (stopped) return
        val tp = topic()
        if (tp.isEmpty()) {
            state("مش متظبطة (مفيش موضوع)")
            return
        }
        val url = server().replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") + "/" + tp + "/ws"
        try {
            socket?.cancel()
        } catch (e: Exception) {
        }
        val req = Request.Builder().url(url).build()
        socket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                attempt = 0
                retrying = false
                beat()
                state("متصلة")
                prefs().edit().putString("module_error_cmdchannel", "").apply()
                // The socket being open proves nothing about the topic: ntfy opens
                // a subscription for any name at all. Publish and wait for our own
                // message to come back, then read the cache for what we missed.
                probe()
                catchUp()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                beat()
                accept(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code ?: 0
                val reason = t.message ?: ""
                val permanent = code == 401 || code == 403 || code == 404
                retry(if (code > 0) "كود " + code + " " + reason else reason.ifEmpty { "فشل الاتصال" }, permanent)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                retry("اتقفلت " + code, false)
            }
        })
    }

    private fun retry(reason: String, permanent: Boolean) {
        if (stopped || retrying) return
        retrying = true
        val wait = if (permanent) 300000L else backoff[attempt.coerceAtMost(backoff.size - 1)]
        if (!permanent) attempt++
        state(if (permanent) "مرفوضة: " + reason else "واقفة: " + reason)
        prefs().edit().putString("module_error_cmdchannel", "انقطعت القناة: " + reason).apply()
        Thread {
            try {
                Thread.sleep(wait)
            } catch (e: Exception) {
            }
            retrying = false
            connect()
        }.start()
    }

    // One message off the socket or out of the cache. Same path for both, so a
    // command that arrived while the socket was down behaves exactly like a live
    // one.
    private fun accept(text: String) {
        try {
            val o = JSONObject(text)
            if (o.optString("event") != "message") return
            val id = o.optString("id", "")
            val msg = o.optString("message", "").trim()
            if (msg.isEmpty()) return
            val at = o.optLong("time", 0L)
            if (msg.startsWith("hb#probe")) {
                val nonce = msg.removePrefix("hb#probe:").trim()
                if (nonce.isNotEmpty() && nonce == probeNonce) {
                    probeNonce = ""
                    writeFile("chan_probe_ok", System.currentTimeMillis().toString())
                    state("متصلة")
                }
                return
            }
            if (!(msg.startsWith("/") || msg.startsWith("hb#"))) return
            if (at > 0L) writeFile("chan_since", at.toString())
            if (id.isNotEmpty() && seen(id)) return
            if (enqueue(id, msg)) {
                writeFile("chan_last_cmd", System.currentTimeMillis().toString())
            }
        } catch (e: Exception) {
        }
    }

    // A reconnect replays the same message from the cache; remembering the ids is
    // what stops one command from running twice.
    private fun seen(id: String): Boolean {
        val f = file("chan_seen")
        val lines = try {
            f.readLines().filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
        if (lines.contains(id)) return true
        try {
            f.writeText((lines + id).takeLast(200).joinToString("\n"))
        } catch (e: Exception) {
        }
        return false
    }

    // One file per command, renamed into place, so two commands arriving together
    // can never overwrite each other and the consumer never sees half a line.
    private fun enqueue(id: String, msg: String): Boolean {
        return try {
            val dir = File(filesDir, "chanq")
            if (!dir.isDirectory) dir.mkdirs()
            val base = System.currentTimeMillis().toString() + "-" + Math.abs((id + msg).hashCode())
            val tmp = File(dir, base + ".tmp")
            tmp.writeText(msg)
            val dest = File(dir, base + ".cmd")
            val ok = tmp.renameTo(dest)
            if (!ok) tmp.delete()
            ok
        } catch (e: Exception) {
            false
        }
    }

    // What was published while we were not connected. ntfy keeps the last twelve
    // hours, so this is the window where a command is not lost. On the very first
    // run there is nothing to catch up on, and replaying the cache would re-run
    // commands from before the app was set up.
    private fun catchUp() {
        if (stopped) return
        val tp = topic()
        if (tp.isEmpty()) return
        val since = readFile("chan_since").toLongOrNull() ?: 0L
        if (since <= 0L) {
            writeFile("chan_since", (System.currentTimeMillis() / 1000L).toString())
            return
        }
        Thread {
            try {
                val url = server() + "/" + tp + "/json?poll=1&since=" + since
                val req = Request.Builder().url(url).build()
                pollHttp.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403 || resp.code == 404) {
                        retry("السيرفر رفض القراءة " + resp.code, true)
                        return@use
                    }
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: ""
                    for (line in body.split("\n")) {
                        if (line.trim().isEmpty()) continue
                        accept(line)
                    }
                }
            } catch (e: Exception) {
            }
        }.start()
    }

    // A round trip through the server: publish a marker and expect it back on our
    // own subscription within twenty seconds. That is the only way to tell a
    // wrong topic from a quiet one.
    private fun probe() {
        val tp = topic()
        if (tp.isEmpty()) return
        val nonce = "p" + System.currentTimeMillis().toString().takeLast(7)
        probeNonce = nonce
        Thread {
            try {
                val req = Request.Builder()
                    .url(server() + "/" + tp)
                    .post(("hb#probe:" + nonce).toRequestBody(plain))
                    .build()
                val code = pollHttp.newCall(req).execute().use { it.code }
                if (code == 401 || code == 403 || code == 404) {
                    retry("السيرفر رفض النشر " + code + " (الموضوع أو الصلاحية)", true)
                    return@Thread
                }
                Thread.sleep(20000)
                if (probeNonce == nonce) {
                    probeNonce = ""
                    state("متصلة، بس الأمر اللي بتبعته مش بيرجع (الموضوع غالباً غلط)")
                    writeFile("chan_probe_fail", System.currentTimeMillis().toString())
                }
            } catch (e: Exception) {
            }
        }.start()
    }

    private fun startPoller() {
        val running = poller
        if (running != null && running.isAlive) return
        poller = Thread {
            while (!stopped) {
                try {
                    Thread.sleep(5 * 60 * 1000L)
                } catch (e: Exception) {
                }
                if (stopped) break
                try {
                    catchUp()
                } catch (e: Exception) {
                }
            }
        }.also { it.start() }
    }

    override fun onDestroy() {
        stopped = true
        try {
            socket?.close(1000, "destroy")
        } catch (e: Exception) {
        }
        state("واقفة (الخدمة اتقفلت)")
        try {
            stopForeground(STOP_FOREGROUND_DETACH)
        } catch (e: Exception) {
        }
        Notif.cancelIfIdle(this)
        super.onDestroy()
    }
}
