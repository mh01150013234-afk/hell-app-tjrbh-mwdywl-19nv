package com.hellbuilder.app.modules.vpsshell

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import org.json.JSONObject
import java.io.ByteArrayOutputStream

// This module's own native code: an SSH console using the server details from
// the connection step. It lives in its own activity, so a bad host or a hanging
// connection cannot affect the rest of the app.
class VpsActivity : Activity() {

    private lateinit var output: TextView
    private lateinit var command: EditText
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(24, 24, 24, 24)

        command = EditText(this)
        command.hint = "الأمر، مثال: uname -a"
        command.inputType = InputType.TYPE_CLASS_TEXT
        command.setText("uname -a")
        root.addView(command)

        val run = Button(this)
        run.text = "نفّذ"
        root.addView(run)

        output = TextView(this)
        output.textSize = 13f
        output.gravity = Gravity.START
        val scroll = ScrollView(this)
        scroll.addView(output)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        setContentView(root)

        run.setOnClickListener {
            val cmd = command.text.toString().trim()
            if (cmd.isNotEmpty()) {
                output.text = "بيتصل..."
                Thread { execute(cmd) }.start()
            }
        }
    }

    private fun config(): JSONObject? {
        val prefs = getSharedPreferences("hell", MODE_PRIVATE)
        val raw = prefs.getString("module_config_vps-shell", "") ?: ""
        return try {
            if (raw.isEmpty()) null else JSONObject(raw)
        } catch (e: Exception) {
            null
        }
    }

    private fun execute(cmd: String) {
        val cfg = config()
        if (cfg == null) {
            show("مفيش بيانات سيرفر محفوظة. ارجع لتبويب سيرفر VPS في التطبيق.")
            return
        }
        var session: Session? = null
        try {
            val jsch = JSch()
            if (cfg.optString("authType") == "key" && cfg.optString("key").isNotEmpty()) {
                jsch.addIdentity("hell", cfg.optString("key").toByteArray(), null, null)
            }
            session = jsch.getSession(cfg.optString("user", "root"), cfg.optString("host"),
                cfg.optString("port", "22").toIntOrNull() ?: 22)
            if (cfg.optString("authType") != "key") {
                session.setPassword(cfg.optString("password"))
            }
            session.setConfig("StrictHostKeyChecking", "no")
            session.connect(15000)
            val channel = session.openChannel("exec") as ChannelExec
            channel.setCommand(cmd)
            val out = ByteArrayOutputStream()
            val err = ByteArrayOutputStream()
            channel.setOutputStream(out)
            channel.setErrStream(err)
            channel.connect()
            val start = System.currentTimeMillis()
            while (!channel.isClosed && System.currentTimeMillis() - start < 20000) {
                Thread.sleep(150)
            }
            channel.disconnect()
            val code = channel.exitStatus
            val text = out.toString("UTF-8") + (if (err.size() > 0) "\n" + err.toString("UTF-8") else "")
            show(text.trim() + "\n\n[exit " + code + "]")
        } catch (e: Exception) {
            show("فشل الاتصال: " + (e.message ?: e.toString()))
        } finally {
            try {
                session?.disconnect()
            } catch (e: Exception) {
            }
        }
    }

    private fun show(text: String) {
        ui.post { output.text = text }
    }
}
