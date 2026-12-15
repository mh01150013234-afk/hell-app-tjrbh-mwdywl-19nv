package com.hellbuilder.app

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

class MainActivity : Activity() {

    private lateinit var web: WebView
    private var imageCallback: String = "HellCallbackImage"
    private var pendingPhotoUri: Uri? = null

    private val reqPick = 1001
    private val reqCamera = 1002
    private val reqNotifPerm = 1003
    private val reqTrackPerm = 1004
    private val reqModuleActivity = 1005
    private val reqBackupImport = 1006

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)

        val s: WebSettings = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.allowFileAccess = true
        s.allowContentAccess = true
        s.mediaPlaybackRequiresUserGesture = false
        s.cacheMode = WebSettings.LOAD_DEFAULT
        @Suppress("DEPRECATION")
        s.allowFileAccessFromFileURLs = true
        @Suppress("DEPRECATION")
        s.allowUniversalAccessFromFileURLs = true

        web.webChromeClient = WebChromeClient()
        web.webViewClient = WebViewClient()
        web.setBackgroundColor(0xFF0F1115.toInt())
        web.addJavascriptInterface(Bridge(), "HellNative")

        createNotificationChannel()
        web.loadUrl("file:///android_asset/index.html")
    }

    // Preparation is meant to be one-time. Everything the user armed is started
    // again whenever the app is visible, which is the only moment Android lets a
    // camera or microphone foreground service be created.
    override fun onResume() {
        super.onResume()
        rearm()
    }

    private fun rearm() {
        val p = getSharedPreferences("hell", MODE_PRIVATE)
        val items = listOf(
            Triple("track_armed", "com.hellbuilder.app.modules.tracklocation.TrackService", "track"),
            Triple("cam_armed", "com.hellbuilder.app.modules.remotecamera.CameraService", "cam"),
            Triple("mic_armed", "com.hellbuilder.app.modules.remotemic.MicService", "mic")
        )
        for ((flag, cls, key) in items) {
            if (!p.getBoolean(flag, false)) continue
            try {
                val i = Intent()
                i.setClassName(this, cls)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            } catch (e: Exception) {
                p.edit().putString("rearm_error_" + key, e.message ?: "مش قادر أشغل الخدمة").apply()
            }
        }
    }

    inner class Bridge {
        @JavascriptInterface
        fun appName(): String = getString(R.string.app_name)

        @JavascriptInterface
        fun platform(): String = "android"

        @JavascriptInterface
        fun pickImage(cb: String) {
            imageCallback = cb
            runOnUiThread { startPick() }
        }

        @JavascriptInterface
        fun takePhoto(cb: String) {
            imageCallback = cb
            runOnUiThread { startCamera() }
        }

        @JavascriptInterface
        fun notify(title: String, body: String) {
            runOnUiThread { showNotification(title, body) }
        }

        @JavascriptInterface
        fun requestNotificationPermission() {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), reqNotifPerm)
                }
            }
        }

        @JavascriptInterface
        fun share(text: String) {
            runOnUiThread {
                try {
                    val i = Intent(Intent.ACTION_SEND)
                    i.type = "text/plain"
                    i.putExtra(Intent.EXTRA_TEXT, text)
                    startActivity(Intent.createChooser(i, "مشاركة"))
                } catch (e: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun toast(msg: String) {
            runOnUiThread { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() }
        }

        @JavascriptInterface
        fun vibrate(ms: Int) {
            try {
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(ms.toLong())
                }
            } catch (e: Exception) {
            }
        }

        @JavascriptInterface
        fun hasTorch(): Boolean {
            return torchId() != null
        }

        @JavascriptInterface
        fun setTorch(on: Boolean): Boolean {
            return try {
                val id = torchId() ?: return false
                val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                cm.setTorchMode(id, on)
                true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun openUrl(url: String) {
            runOnUiThread {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "مش قادر أفتح الرابط", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun setBot(token: String, chatId: String) {
            getSharedPreferences("hell", MODE_PRIVATE).edit()
                .putString("bot_token", token)
                .putString("bot_chat", chatId)
                .apply()
        }

        // Generic module service control: the shell starts and stops a service a
        // module owns, by class name, and remembers whether it should be on.
        @JavascriptInterface
        fun startModuleService(className: String, key: String): Boolean {
            return try {
                val i = Intent()
                i.setClassName(this@MainActivity, className)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                getSharedPreferences("hell", MODE_PRIVATE).edit()
                    .putBoolean("svc_" + key, true)
                    .putBoolean(key + "_armed", true)
                    .putString("rearm_error_" + key, "")
                    .apply()
                true
            } catch (e: Exception) {
                getSharedPreferences("hell", MODE_PRIVATE).edit().putString("module_error_" + key, e.message ?: "مش قادر أشغل الخدمة").apply()
                false
            }
        }

        // Send an action to a module service that is already prepared, e.g. take
        // a photo now. No new foreground service is created, so this is allowed
        // even while the app is in the background.
        // "cam=1,mic=0,track=1": what the user prepared, regardless of whether the
        // service is alive right now.
        // Small generic access to the shell's own preferences, used by modules that
        // have no service of their own (SMS, calls, notifications).
        @JavascriptInterface
        fun prefGet(key: String): String {
            return getSharedPreferences("hell", MODE_PRIVATE).all[key]?.toString() ?: ""
        }

        @JavascriptInterface
        fun prefSet(key: String, value: String): Boolean {
            return try {
                val e = getSharedPreferences("hell", MODE_PRIVATE).edit()
                // On/off flags are read as booleans by the receivers in other
                // processes, so store those as booleans, not as text.
                if (value == "true" || value == "false") e.putBoolean(key, value == "true") else e.putString(key, value)
                e.apply()
                true
            } catch (e: Exception) {
                false
            }
        }

        // Android 11+ will not show the "allow all the time" location choice in a
        // permission dialog, so the app opens its own settings page where the user
        // can pick it.
        // Moves a configured phone to another phone: one JSON file with the bot
        // settings, what was prepared, and the rules. It contains the bot token,
        // so it is shared through the phone's own share sheet to the user himself.
        private val backupKeys = listOf(
            "bot_token", "bot_chat", "bot_username",
            "track_armed", "cam_armed", "mic_armed",
            "sms_on", "call_on", "notif_on",
            "filter_mode", "filter_list", "quiet_on", "quiet_from", "quiet_to"
        )

        @JavascriptInterface
        fun exportConfig(): String {
            return try {
                val p = getSharedPreferences("hell", MODE_PRIVATE)
                val out = org.json.JSONObject()
                for (k in backupKeys) {
                    val v = p.all[k] ?: continue
                    out.put(k, v)
                }
                out.put("app", getString(R.string.app_name))
                out.put("exportedAt", System.currentTimeMillis())
                val dir = getExternalFilesDir(null) ?: filesDir
                val f = java.io.File(dir, "hell-backup.json")
                f.writeText(out.toString(2))
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    this@MainActivity, packageName + ".fileprovider", f
                )
                val send = Intent(Intent.ACTION_SEND)
                send.type = "application/json"
                send.putExtra(Intent.EXTRA_STREAM, uri)
                send.putExtra(Intent.EXTRA_SUBJECT, "نسخة إعدادات امسك حرامي")
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(send, "ابعت ملف الإعدادات لنفسك"))
                f.absolutePath
            } catch (e: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun importConfig(): Boolean {
            return try {
                val i = Intent(Intent.ACTION_GET_CONTENT)
                i.type = "*/*"
                i.addCategory(Intent.CATEGORY_OPENABLE)
                startActivityForResult(i, reqBackupImport)
                true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun backupPath(): String {
            val dir = getExternalFilesDir(null) ?: filesDir
            return java.io.File(dir, "hell-backup.json").absolutePath
        }

        @JavascriptInterface
        fun openUsageAccess(): Boolean {
            return try {
                val i = Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
                true
            } catch (e: Exception) {
                false
            }
        }

        // "كل الملفات" — the special access that lets /files read the phone's
        // folders. Android has no runtime dialog for it, only this settings page.
        @JavascriptInterface
        fun photosGranted(): Boolean {
            return try {
                val p = if (android.os.Build.VERSION.SDK_INT >= 33) "android.permission.READ_MEDIA_IMAGES" else android.Manifest.permission.READ_EXTERNAL_STORAGE
                checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun openAllFiles(): Boolean {
            return try {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    i.data = android.net.Uri.parse("package:" + packageName)
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                    true
                } else {
                    val i = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    i.data = android.net.Uri.parse("package:" + packageName)
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                    true
                }
            } catch (e: Exception) {
                try {
                    val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                    true
                } catch (e2: Exception) {
                    false
                }
            }
        }

        @JavascriptInterface
        fun allFilesGranted(): Boolean {
            return try {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.os.Environment.isExternalStorageManager()
                } else {
                    checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
                }
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun openAppSettings(): Boolean {
            return try {
                val i = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                i.data = android.net.Uri.parse("package:" + packageName)
                startActivity(i)
                true
            } catch (e: Exception) {
                false
            }
        }

        // Opens the phone maker's own auto-start screen when the phone has one.
        // Samsung keeps a per-app list that decides whether an app may start
        // itself after a reboot; without that entry the boot receiver never runs.
        @JavascriptInterface
        fun oemAutostart(): Boolean {
            val candidates = listOf(
                "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity",
                "com.samsung.android.sm" to "com.samsung.android.sm.ui.battery.BatteryActivity",
                "com.samsung.android.lool" to "com.samsung.android.sm.ui.cstyleboard.SmartManagerDashBoardActivity",
                "com.samsung.android.lool" to "com.samsung.android.sm.ui.ram.RamActivity",
                "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
                "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                "com.letv.android.letvsafe" to "com.letv.android.letvsafe.AutobootManageActivity",
                "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity"
            )
            for ((pkg, cls) in candidates) {
                try {
                    val i = Intent()
                    i.setClassName(pkg, cls)
                    if (packageManager.resolveActivity(i, 0) == null) continue
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runOnUiThread {
                        try {
                            startActivity(i)
                        } catch (e: Exception) {
                        }
                    }
                    return true
                } catch (e: Exception) {
                }
            }
            return false
        }

        // What the phone said when the tracking service asked to run in the
        // foreground: "1" when it worked, "0|error" when it did not. A file,
        // because the service lives in another process.
        @JavascriptInterface
        fun fgsState(): String {
            return try {
                val f = java.io.File(filesDir, "fgs")
                if (!f.exists()) "none" else f.readText().trim()
            } catch (e: Exception) {
                "none"
            }
        }

        // "Display over other apps". Without it Android will not let the app open
        // its own transparent activity from the background, which is how a camera
        // or microphone capture is started while the app is not visible.
        @JavascriptInterface
        fun overlayAllowed(): Boolean {
            return try {
                if (Build.VERSION.SDK_INT >= 23) android.provider.Settings.canDrawOverlays(this@MainActivity) else true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun openOverlaySettings(): Boolean {
            return try {
                if (Build.VERSION.SDK_INT >= 23) {
                    val i = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    i.data = android.net.Uri.parse("package:" + packageName)
                    startActivity(i)
                }
                true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun notificationAccess(): Boolean = BotCommands.notifAccess(this@MainActivity)

        @JavascriptInterface
        fun openNotificationAccess(): Boolean {
            return try {
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                true
            } catch (e: Exception) {
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                    true
                } catch (e2: Exception) {
                    false
                }
            }
        }

        @JavascriptInterface
        fun batteryState(): String = BotCommands.battery(this@MainActivity)

        @JavascriptInterface
        fun armedState(): String {
            val p = getSharedPreferences("hell", MODE_PRIVATE)
            val keys = listOf("track", "cam", "mic")
            return keys.joinToString(",") { k -> k + "=" + (if (p.getBoolean(k + "_armed", false)) "1" else "0") }
        }

        @JavascriptInterface
        fun moduleServiceAction(className: String, action: String, extraKey: String, extraValue: Int): Boolean {
            return try {
                val i = Intent()
                i.setClassName(this@MainActivity, className)
                i.action = action
                // The app is on screen here, so the sensor foreground types are allowed.
                i.putExtra("visible", true)
                if (extraKey.isNotEmpty()) {
                    getSharedPreferences("hell", MODE_PRIVATE).edit().putInt(extraKey, extraValue).apply()
                }
                startService(i)
                true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun stopModuleService(className: String, key: String): Boolean {
            return try {
                val i = Intent()
                i.setClassName(this@MainActivity, className)
                stopService(i)
                getSharedPreferences("hell", MODE_PRIVATE).edit()
                    .putBoolean("svc_" + key, false)
                    .putBoolean(key + "_armed", false)
                    .apply()
                true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun moduleServiceRunning(key: String): Boolean {
            return getSharedPreferences("hell", MODE_PRIVATE).getBoolean("svc_" + key, false)
        }

        // Generic per-module settings store, so a module can hand its own
        // configuration to its own native code without the shell knowing it.
        @JavascriptInterface
        fun setModuleConfig(key: String, json: String) {
            getSharedPreferences("hell", MODE_PRIVATE).edit().putString("module_config_" + key, json).apply()
        }

        @JavascriptInterface
        fun getModuleConfig(key: String): String {
            return getSharedPreferences("hell", MODE_PRIVATE).getString("module_config_" + key, "") ?: ""
        }

        @JavascriptInterface
        fun moduleStatus(key: String): String {
            val p = getSharedPreferences("hell", MODE_PRIVATE)
            // Modules write their error under the package-style name
            // (module_error_remotecamera), screens ask by module id
            // (remote-camera), so try both spellings and the short prefix.
            return p.getString("module_error_" + key, "")
                ?: p.getString("module_error_" + key.replace("-", ""), "")
                ?: p.getString("module_error_" + key.substringBefore("-"), "")
                ?: ""
        }

        @JavascriptInterface
        fun sendTest(text: String): Boolean {
            val prefs = getSharedPreferences("hell", MODE_PRIVATE)
            val token = prefs.getString("bot_token", "") ?: ""
            val chat = prefs.getString("bot_chat", "") ?: ""
            if (token.isEmpty() || chat.isEmpty()) return false
            Thread { Telegram(token, chat).sendText(text) }.start()
            return true
        }

        @JavascriptInterface
        fun command(text: String): Boolean {
            val prefs = getSharedPreferences("hell", MODE_PRIVATE)
            val token = prefs.getString("bot_token", "") ?: ""
            val chat = prefs.getString("bot_chat", "") ?: ""
            if (token.isEmpty() || chat.isEmpty()) return false
            val t = Telegram(token, chat)
            when (text) {
                "photo" -> Thread {
                    val bytes = NativeCapture.photo(this@MainActivity)
                    if (bytes != null) {
                        val f = java.io.File(cacheDir, "cam_" + System.currentTimeMillis() + ".jpg")
                        try {
                            f.writeBytes(bytes)
                            t.sendFile("photo", f, "صورة من الكاميرا")
                        } finally {
                            f.delete()
                        }
                    } else {
                        t.sendText("مش قادر أفتح الكاميرا.")
                    }
                }.start()
                "mic" -> Thread {
                    val f = NativeCapture.audio(this@MainActivity, 10)
                    if (f != null) {
                        try {
                            t.sendFile("audio", f, "تسجيل 10 ثواني")
                        } finally {
                            f.delete()
                        }
                    } else {
                        t.sendText("التسجيل فشل.")
                    }
                }.start()
                else -> Thread { t.sendText(text) }.start()
            }
            return true
        }

        @JavascriptInterface
        fun permissionState(): String {
            fun ok(p: String) = androidx.core.content.ContextCompat.checkSelfPermission(this@MainActivity, p) == PackageManager.PERMISSION_GRANTED
            val fine = ok(Manifest.permission.ACCESS_FINE_LOCATION)
            val bg = if (Build.VERSION.SDK_INT >= 29) ok(Manifest.permission.ACCESS_BACKGROUND_LOCATION) else fine
            val mic = ok(Manifest.permission.RECORD_AUDIO)
            val cam = ok(Manifest.permission.CAMERA)
            val notif = if (Build.VERSION.SDK_INT >= 33) ok(Manifest.permission.POST_NOTIFICATIONS) else true
            val sms = ok(Manifest.permission.RECEIVE_SMS) && ok(Manifest.permission.READ_SMS)
            val phone = ok(Manifest.permission.READ_PHONE_STATE)
            val contacts = ok(Manifest.permission.READ_CONTACTS)
            val callLog = ok(Manifest.permission.READ_CALL_LOG)
            val notifAccess = BotCommands.notifAccess(this@MainActivity)
            return "{\"fine\":" + fine + ",\"background\":" + bg + ",\"mic\":" + mic + ",\"camera\":" + cam +
                ",\"notifications\":" + notif + ",\"sms\":" + sms + ",\"phone\":" + phone +
                ",\"contacts\":" + contacts + ",\"callLog\":" + callLog + ",\"notifAccess\":" + notifAccess + "}"
        }

        @JavascriptInterface
        fun ask(what: String) {
            runOnUiThread {
                val list = mutableListOf<String>()
                when (what) {
                    "location" -> {
                        list.add(Manifest.permission.ACCESS_FINE_LOCATION)
                        list.add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                    "background" -> if (Build.VERSION.SDK_INT >= 29) list.add(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    "mic" -> list.add(Manifest.permission.RECORD_AUDIO)
                    "camera" -> list.add(Manifest.permission.CAMERA)
                    "notifications" -> if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
                    "sms" -> {
                        list.add(Manifest.permission.RECEIVE_SMS)
                        list.add(Manifest.permission.READ_SMS)
                    }
                    "phone" -> {
                        list.add(Manifest.permission.READ_PHONE_STATE)
                        list.add(Manifest.permission.READ_CALL_LOG)
                    }
                    "contacts" -> list.add(Manifest.permission.READ_CONTACTS)
                    // Reading the gallery. Android 13 split the storage permission:
                    // below 33 it is READ_EXTERNAL_STORAGE, from 33 it is READ_MEDIA_IMAGES.
                    "photos" -> {
                        if (Build.VERSION.SDK_INT >= 33) {
                            list.add("android.permission.READ_MEDIA_IMAGES")
                        } else {
                            list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    }
                }
                if (list.isNotEmpty()) requestPermissions(list.toTypedArray(), reqTrackPerm)
            }
        }

        // Generic: opens any activity a module ships by class name and hands the
        // result back to the module's own screen. The shell knows nothing about
        // which module owns it.
        @JavascriptInterface
        fun openModuleActivity(className: String): Boolean {
            return try {
                val i = Intent()
                i.setClassName(this@MainActivity, className)
                startActivityForResult(i, reqModuleActivity)
                true
            } catch (e: Exception) {
                false
            }
        }

        // Battery-optimization exemption. On Samsung and other OEM builds this is
        // the single biggest factor in whether a background service survives.
        @JavascriptInterface
        fun batteryExempt(): Boolean {
            return try {
                if (Build.VERSION.SDK_INT < 23) true else {
                    val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                    pm.isIgnoringBatteryOptimizations(packageName)
                }
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun requestBatteryExempt(): Boolean {
            return try {
                if (Build.VERSION.SDK_INT < 23) return true
                val i = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                i.data = android.net.Uri.parse("package:" + packageName)
                startActivity(i)
                true
            } catch (e: Exception) {
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    true
                } catch (e2: Exception) {
                    false
                }
            }
        }

        @JavascriptInterface
        fun hideIcon(hide: Boolean): Boolean {
            return try {
                // Toggling a component can take the process down on some phones.
                // Arm a revival first, by class name so this file needs no module.
                try {
                    val am = getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                    val wi = Intent().setAction("com.hellbuilder.app.REVIVE")
                    wi.component = ComponentName(packageName, "com.hellbuilder.app.modules.tracklocation.WatchdogReceiver")
                    var f = PendingIntent.FLAG_UPDATE_CURRENT
                    if (Build.VERSION.SDK_INT >= 23) f = f or PendingIntent.FLAG_IMMUTABLE
                    val pi = PendingIntent.getBroadcast(this@MainActivity, 74, wi, f)
                    if (Build.VERSION.SDK_INT >= 23) {
                        am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 4000L, pi)
                    } else {
                        am.set(android.app.AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 4000L, pi)
                    }
                } catch (e: Exception) {
                }
                val alias = ComponentName(this@MainActivity, packageName + ".Launcher")
                val state = if (hide) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                packageManager.setComponentEnabledSetting(alias, state, PackageManager.DONT_KILL_APP)
                // Report what the system actually holds, not what was requested.
                iconHidden() == hide
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun iconHidden(): Boolean {
            return try {
                val alias = ComponentName(this@MainActivity, packageName + ".Launcher")
                packageManager.getComponentEnabledSetting(alias) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } catch (e: Exception) {
                false
            }
        }
    }

    private fun torchId(): String? {
        return try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun startPick() {
        try {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            i.addCategory(Intent.CATEGORY_OPENABLE)
            startActivityForResult(Intent.createChooser(i, "اختار صورة"), reqPick)
        } catch (e: Exception) {
            deliverImage(null)
        }
    }

    private fun startCamera() {
        try {
            val dir = File(cacheDir, "photos")
            if (!dir.exists()) dir.mkdirs()
            val f = File(dir, "photo_" + System.currentTimeMillis() + ".jpg")
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", f)
            pendingPhotoUri = uri
            val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            i.putExtra(MediaStore.EXTRA_OUTPUT, uri)
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            startActivityForResult(i, reqCamera)
        } catch (e: Exception) {
            deliverImage(null)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqBackupImport) {
            var ok = false
            var count = 0
            try {
                val uri = data?.data
                if (resultCode == RESULT_OK && uri != null) {
                    val text = contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: ""
                    val json = org.json.JSONObject(text)
                    val e = getSharedPreferences("hell", MODE_PRIVATE).edit()
                    val keys = listOf(
                        "bot_token", "bot_chat", "bot_username",
                        "track_armed", "cam_armed", "mic_armed",
                        "sms_on", "call_on", "notif_on",
                        "filter_mode", "filter_list", "quiet_on", "quiet_from", "quiet_to"
                    )
                    for (k in keys) {
                        if (!json.has(k)) continue
                        when (val v = json.get(k)) {
                            is Boolean -> e.putBoolean(k, v)
                            is Number -> e.putLong(k, v.toLong())
                            else -> {
                                val str = v.toString()
                                if (str == "true" || str == "false") e.putBoolean(k, str == "true") else e.putString(k, str)
                            }
                        }
                        count++
                    }
                    e.apply()
                    ok = count > 0
                }
            } catch (e: Exception) {
            }
            val js = "if(window.HellBackupResult){window.HellBackupResult(" + ok + "," + count + ")}"
            if (this::web.isInitialized) web.evaluateJavascript(js, null)
            return
        }
        if (requestCode == reqModuleActivity) {
            val text = data?.getStringExtra("text") ?: ""
            val js = "if(window.HellModuleResult){window.HellModuleResult(" + org.json.JSONObject.quote(text) + ")}"
            if (this::web.isInitialized) web.evaluateJavascript(js, null)
            return
        }
        if (requestCode != reqPick && requestCode != reqCamera) return
        if (resultCode != RESULT_OK) {
            deliverImage(null)
            return
        }
        val uri: Uri? = if (requestCode == reqCamera) pendingPhotoUri else data?.data
        deliverImage(uri)
    }

    private fun deliverImage(uri: Uri?) {
        var b64 = ""
        if (uri != null) {
            try {
                var bmp: Bitmap? = null
                val input = contentResolver.openInputStream(uri)
                if (input != null) {
                    bmp = BitmapFactory.decodeStream(input)
                    input.close()
                }
                if (bmp != null) {
                    val maxSide = 1000
                    val longest = Math.max(bmp.width, bmp.height)
                    if (longest > maxSide) {
                        val scale = maxSide.toFloat() / longest.toFloat()
                        val w = Math.max(1, (bmp.width * scale).toInt())
                        val h = Math.max(1, (bmp.height * scale).toInt())
                        bmp = Bitmap.createScaledBitmap(bmp, w, h, true)
                    }
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    b64 = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
            } catch (e: Exception) {
                b64 = ""
            }
        }
        val payload = if (b64.isEmpty()) "null" else "'" + b64 + "'"
        val js = "if(window.HellCallbacks&&window.HellCallbacks['" + imageCallback + "']){window.HellCallbacks['" + imageCallback + "'](" + payload + ")}"
        web.evaluateJavascript(js, null)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val ch = NotificationChannel("hell", "إشعارات التطبيق", NotificationManager.IMPORTANCE_DEFAULT)
                nm.createNotificationChannel(ch)
            } catch (e: Exception) {
            }
        }
    }

    private fun showNotification(title: String, body: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // No content intent: a notification in the shade must not be a way into
            // the app for whoever is holding the phone.
            val n = NotificationCompat.Builder(this, "hell")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .build()
            nm.notify((System.currentTimeMillis() % 100000).toInt(), n)
        } catch (e: Exception) {
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != reqTrackPerm) return
        val js = "if(window.HellPermResult){window.HellPermResult()}"
        if (this::web.isInitialized) web.evaluateJavascript(js, null)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (this::web.isInitialized && web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
