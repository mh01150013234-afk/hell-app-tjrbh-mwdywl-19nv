package com.hellbuilder.app

import android.content.Context
import android.os.BatteryManager
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray

// Bot commands for the modules that have no service of their own: SMS, calls and
// notifications. Their receivers write what they saw into the shared
// preferences, and this answers from there. The poller lives in the tracking
// service, so this is the one place that knows how to reply for those modules.
//
// The SMS and call reading follows pppscn/SmsForwarder as a reference (BSD-2-Clause,
// copyright (c) 2021 pppscn); the code here is written for Hell Builder.
// A module answers its own bot command. bot.json already says which module owns a
// command, so the shell only has to find that module's CommandEntry class and call
// it: no branch here, and no edit to this file when a module is added.
//
// The contract for a module, in its own native/ directory:
//
//   package com.hellbuilder.app.modules.<moduleid without dashes>
//   object CommandEntry {
//       @JvmStatic
//       fun handle(context: Context, command: String, arg: String): String?
//   }
//
// Returning null means "not mine", and the shell falls back to its own list.
object ModuleCommands {

    fun dispatch(context: Context, cmd: String, parts: List<String>, send: (String) -> Unit): Boolean {
        val module = moduleOf(context, cmd) ?: return false
        val arg = if (parts.size > 1) parts.subList(1, parts.size).joinToString(" ") else ""
        return try {
            val cls = Class.forName("com.hellbuilder.app.modules." + module.replace("-", "") + ".CommandEntry")
            val instance = try {
                cls.getField("INSTANCE").get(null)
            } catch (e: Throwable) {
                cls.getDeclaredConstructor().newInstance()
            }
            val method = cls.getMethod("handle", Context::class.java, String::class.java, String::class.java)
            val reply = method.invoke(instance, context, cmd, arg) as? String
            if (reply == null) {
                false
            } else {
                send(reply)
                true
            }
        } catch (e: Throwable) {
            false
        }
    }

    private fun moduleOf(context: Context, cmd: String): String? {
        return try {
            val text = context.assets.open("bot.json").bufferedReader().use { it.readText() }
            val arr = org.json.JSONObject(text).optJSONArray("commands") ?: return null
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("command") == cmd) return o.optString("module")
            }
            null
        } catch (e: Throwable) {
            null
        }
    }
}

object BotCommands {

    fun handle(context: Context, cmd: String, parts: List<String>, send: (String) -> Unit): Boolean {
        val prefs = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
        val arg = parts.getOrNull(1)?.lowercase() ?: ""
        when (cmd) {
            "sms" -> {
                if (arg == "off") {
                    prefs.edit().putBoolean("sms_on", false).apply()
                    send("التحويل اتوقف. ترجّعه بـ /sms on")
                } else if (arg == "on") {
                    prefs.edit().putBoolean("sms_on", true).apply()
                    send("التحويل شغال. كل رسالة هتوصلك هنا.")
                } else {
                    // Sent messages as well as received: what the thief wrote to other
                    // people is the thing Mohamed needs to warn them about.
                    val limit = (arg.toIntOrNull() ?: 10).coerceIn(1, 30)
                    val rows = smsRows(context, limit)
                    if (rows.isNotEmpty()) {
                        send(clip("آخر " + rows.size + " رسالة (الأحدث الأول):\n\n" + rows.joinToString("\n\n")))
                    } else {
                        val arr = json(prefs.getString("sms_last", "[]"))
                        if (arr.length() == 0) {
                            send("مفيش رسايل في سجل التليفون. لو صلاحية الرسايل مش مفتوحة: تبويب «تحويل الرسايل» ← افتح الصلاحية.")
                        } else {
                            val sb = StringBuilder("آخر الرسايل اللي التطبيق شافها:")
                            for (i in 0 until minOf(arr.length(), 5)) {
                                val o = arr.optJSONObject(i) ?: continue
                                sb.append("\n\n📩 ").append(o.optString("from")).append("\n").append(o.optString("body"))
                            }
                            send(sb.toString())
                        }
                    }
                }
            }
            "calls" -> {
                if (arg == "off") {
                    prefs.edit().putBoolean("call_on", false).apply()
                    send("تنبيه المكالمات اتوقف. ترجّعه بـ /calls on")
                } else if (arg == "on") {
                    prefs.edit().putBoolean("call_on", true).apply()
                    send("تنبيه المكالمات شغال.")
                } else {
                    // The call log itself, not only the rings this app saw: outgoing
                    // calls matter most here, because that is how a thief asks people
                    // for money while pretending to be the owner.
                    val limit = (arg.toIntOrNull() ?: 10).coerceIn(1, 30)
                    val rows = callRows(context, limit)
                    if (rows.isNotEmpty()) {
                        send(clip("آخر " + rows.size + " مكالمة (الأحدث الأول):\n\n" + rows.joinToString("\n\n")))
                    } else {
                        val arr = json(prefs.getString("call_last", "[]"))
                        if (arr.length() == 0) {
                            send("مفيش مكالمات في سجل التليفون. لو صلاحية المكالمات مش مفتوحة: تبويب «تنبيه المكالمات» ← افتح الصلاحية.")
                        } else {
                            val sb = StringBuilder("آخر المكالمات اللي التطبيق شافها:")
                            for (i in 0 until minOf(arr.length(), 8)) {
                                val o = arr.optJSONObject(i) ?: continue
                                sb.append("\n\n📞 ").append(o.optString("who")).append(" — ").append(o.optString("type"))
                            }
                            send(sb.toString())
                        }
                    }
                }
            }
            "notif" -> {
                if (arg == "off") {
                    prefs.edit().putBoolean("notif_on", false).apply()
                    send("تحويل إشعارات التطبيقات اتوقف. ترجّعه بـ /notif on")
                } else if (arg == "on") {
                    prefs.edit().putBoolean("notif_on", true).apply()
                    send("تحويل إشعارات التطبيقات شغال.")
                } else if (arg.toIntOrNull() != null) {
                    val limit = (arg.toIntOrNull() ?: 10).coerceIn(1, 30)
                    val arr = json(prefs.getString("notif_last", "[]"))
                    if (arr.length() == 0) {
                        send("مفيش إشعارات متسجلة. اتأكد إن الوصول للإشعارات مفتوح: تبويب «إشعارات التطبيقات» ← تفعيل.")
                    } else {
                        val sb = StringBuilder("آخر " + minOf(arr.length(), limit) + " إشعار (الأحدث الأول):")
                        for (i in 0 until minOf(arr.length(), limit)) {
                            val o = arr.optJSONObject(i) ?: continue
                            sb.append("\n\n🔔 ").append(o.optString("app")).append(" — ").append(stamp(o.optLong("ts", 0L)))
                            val t = o.optString("title")
                            if (t.isNotEmpty()) sb.append("\n").append(t)
                            sb.append("\n").append(o.optString("text").take(160))
                        }
                        send(clip(sb.toString()))
                    }
                } else if (notifAccess(context)) {
                    val on = prefs.getBoolean("notif_on", true)
                    send(if (on) "تحويل الإشعارات شغال. /notif off يوقفه." else "الوصول للإشعارات مفتوح بس التحويل متوقف. /notif on يرجعه.")
                } else {
                    send("تحويل الإشعارات مش متفعّل: افتح التطبيق ← تبويب \"إشعارات التطبيقات\" ودوس تفعيل، وبعدها اسمح بالإعدادات المقيدة لو أندرويد طلبها.")
                }
            }
            "sim" -> {
                val now = prefs.getString("sim_now", "") ?: ""
                send(if (now.isEmpty()) "لسه مفيش قراءة شريحة. افتح تبويب تنبيه الشريحة في التطبيق." else "الشريحة الحالية: " + describeSim(now))
            }
            "rules" -> {
                if (arg == "off") {
                    prefs.edit().putBoolean("rules_on", false).apply()
                    send("التنبيهات التلقائية اتوقفت. /rules on يرجّعها")
                } else if (arg == "on") {
                    prefs.edit().putBoolean("rules_on", true).apply()
                    send("التنبيهات التلقائية شغالة.")
                } else {
                    val on = prefs.getBoolean("rules_on", true)
                    send("التنبيهات التلقائية " + (if (on) "شغالة." else "متوقفة.") +
                        "\nحد البطارية: " + (prefs.getString("rules_battery", "20") ?: "20") + "%" +
                        "\nولو الموقع وقف: " + (prefs.getString("rules_nofix", "30") ?: "30") + " دقيقة" +
                        "\nتنبيه الحركة: " + (if (prefs.getBoolean("rules_move", true)) "شغال بعد " + (prefs.getString("rules_move_m", "150") ?: "150") + " متر" else "متوقف"))
                }
            }
            "apps" -> {
                val hours = when (arg) {
                    "day", "24", "يوم" -> 24
                    "" -> 6
                    else -> (arg.toIntOrNull() ?: 6).coerceIn(1, 48)
                }
                // /apps bank answers for that app specifically; /apps 24 is a window.
                val query = if (arg.isNotEmpty() && arg.toIntOrNull() == null && arg != "day" && arg != "24" && arg != "يوم") arg else ""
                if (!usageAccess(context)) {
                    send("الوصول لاستخدام التطبيقات مش مفتوح. افتح التطبيق ← تبويب «استخدام التطبيقات» ← الزرار اللي بيوديك للإعدادات، واسمح بالوصول.")
                } else {
                    val rows = usageRows(context, hours, query)
                    if (rows.isEmpty()) {
                        send(
                            if (query.isNotEmpty()) {
                                "التطبيق «" + query + "» مش مستخدم في آخر " + hours + " ساعة، أو اسمه مش مطابق. جرّب جزء من الاسم."
                            } else {
                                "مفيش استخدام متسجل في آخر " + hours + " ساعة."
                            }
                        )
                    } else {
                        val head = if (query.isNotEmpty()) {
                            "استخدام «" + query + "» في آخر " + hours + " ساعة:\n\n"
                        } else {
                            "استخدام التطبيقات في آخر " + hours + " ساعة (الأطول الأول):\n\n"
                        }
                        send(clip(head + rows.joinToString("\n")))
                    }
                }
            }
            "smscmd" -> {
                val num = prefs.getString("smscmd_number", "") ?: ""
                if (num.isEmpty()) {
                    send("مفيش رقم موثوق لسه. افتح تبويب \"أوامر بالرسايل\" في التطبيق وحط رقمك.")
                } else {
                    send("ابعت من " + num + " رسالة فيها:\nhb#loc — الموقع\nhb#status — حالة الخدمة\nhb#stop — إيقاف")
                }
            }
            else -> return false
        }
        return true
    }

    // Rules shared by the SMS, call and notification modules: a sender filter and
    // a quiet window. Small on purpose, and stored in the same preferences so a
    // receiver in another process sees them.
    fun quietNow(context: Context): Boolean {
        return try {
            val p = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
            if (!p.getBoolean("quiet_on", false)) return false
            val from = minutes(p.getString("quiet_from", "23:00") ?: "23:00")
            val to = minutes(p.getString("quiet_to", "07:00") ?: "07:00")
            if (from < 0 || to < 0) return false
            val cal = java.util.Calendar.getInstance()
            val now = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
            if (from == to) false else if (from < to) now in from until to else (now >= from || now < to)
        } catch (e: Exception) {
            false
        }
    }

    fun senderAllowed(context: Context, number: String): Boolean {
        return try {
            val p = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
            val mode = p.getString("filter_mode", "all") ?: "all"
            if (mode == "all") return true
            val digits = number.filter { it.isDigit() }
            val list = (p.getString("filter_list", "") ?: "")
                .split(",", "\n")
                .map { it.filter { c -> c.isDigit() } }
                .filter { it.length >= 4 }
            val hit = digits.isNotEmpty() && list.any { l -> digits.endsWith(l) || l.endsWith(digits) }
            if (mode == "allow") hit else !hit
        } catch (e: Exception) {
            true
        }
    }

    fun rulesSummary(context: Context): String {
        val p = context.getSharedPreferences("hell", Context.MODE_PRIVATE)
        val mode = p.getString("filter_mode", "all") ?: "all"
        val list = (p.getString("filter_list", "") ?: "").trim()
        val filter = when (mode) {
            "allow" -> "المرسلين المسموحين بس: " + (if (list.isEmpty()) "مفيش حد متسجل" else list)
            "block" -> "ماعدا: " + (if (list.isEmpty()) "مفيش حد متسجل" else list)
            else -> "كل المرسلين"
        }
        val quiet = if (p.getBoolean("quiet_on", false)) {
            "وقت الهدوء: من " + (p.getString("quiet_from", "23:00")) + " لـ " + (p.getString("quiet_to", "07:00"))
        } else {
            "وقت الهدوء: مقفول"
        }
        return filter + "\n" + quiet
    }

    private fun minutes(hhmm: String): Int {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return -1
        val h = parts[0].toIntOrNull() ?: return -1
        val m = parts[1].toIntOrNull() ?: return -1
        if (h !in 0..23 || m !in 0..59) return -1
        return h * 60 + m
    }

    private fun describeSim(json: String): String {
        return try {
            val o = org.json.JSONObject(json)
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

    // Whether the user granted "usage access" for this app. It is a special access,
    // not a permission dialog, so it has to be asked for in Settings.
    fun usageAccess(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
            val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), context.packageName
                )
            }
            mode == android.app.AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    // Which apps were opened, how long, and when they were last used.
    private fun usageRows(context: Context, hours: Int, query: String): List<String> {
        val out = ArrayList<String>()
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val end = System.currentTimeMillis()
            val start = end - hours * 60L * 60L * 1000L
            val stats = usm.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_BEST, start, end) ?: emptyList()
            val pm = context.packageManager
            val byPkg = LinkedHashMap<String, LongArray>()
            for (s in stats) {
                if (s.totalTimeInForeground <= 0L) continue
                val cur = byPkg[s.packageName] ?: longArrayOf(0L, 0L)
                cur[0] = cur[0] + s.totalTimeInForeground
                if (s.lastTimeUsed > cur[1]) cur[1] = s.lastTimeUsed
                byPkg[s.packageName] = cur
            }
            val sorted = byPkg.entries.sortedByDescending { it.value[0] }.take(if (query.isEmpty()) 12 else 40)
            for (e in sorted) {
                val label = try {
                    val ai = pm.getApplicationInfo(e.key, 0)
                    pm.getApplicationLabel(ai).toString()
                } catch (ex: Exception) {
                    e.key
                }
                if (query.isNotEmpty()) {
                    val q = query.lowercase()
                    if (!label.lowercase().contains(q) && !e.key.lowercase().contains(q)) continue
                }
                val mins = e.value[0] / 60000L
                val whenUsed = if (e.value[1] > 0L) stamp(e.value[1]) else "—"
                out.add("• " + label + " — " + (if (mins >= 1) mins.toString() + " دقيقة" else "أقل من دقيقة") + " — آخر استخدام " + whenUsed)
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun stamp(ms: Long): String {
        return try {
            java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US).format(java.util.Date(ms))
        } catch (e: Exception) {
            ""
        }
    }

    private fun clip(text: String): String {
        return if (text.length <= 3500) text else text.substring(0, 3500) + "\n… (طويل، خد نافذة أصغر: /calls 5 أو /sms 5)"
    }

    // Direction, who, when and how long, newest first, straight from the phone's
    // call log.
    private fun callRows(context: Context, limit: Int): List<String> {
        val out = ArrayList<String>()
        return try {
            val proj = arrayOf(
                android.provider.CallLog.Calls.NUMBER,
                android.provider.CallLog.Calls.CACHED_NAME,
                android.provider.CallLog.Calls.TYPE,
                android.provider.CallLog.Calls.DATE,
                android.provider.CallLog.Calls.DURATION
            )
            context.contentResolver.query(
                android.provider.CallLog.Calls.CONTENT_URI, proj, null, null,
                android.provider.CallLog.Calls.DATE + " DESC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n < limit) {
                    val number = c.getString(0) ?: ""
                    val name = c.getString(1) ?: ""
                    val type = c.getInt(2)
                    val date = c.getLong(3)
                    val dur = c.getLong(4)
                    val who = if (name.isNotEmpty()) name + " (" + number + ")" else number.ifEmpty { "رقم مخفي" }
                    val dir = when (type) {
                        android.provider.CallLog.Calls.OUTGOING_TYPE -> "⬆️ صادرة"
                        android.provider.CallLog.Calls.INCOMING_TYPE -> "⬇️ واردة"
                        android.provider.CallLog.Calls.MISSED_TYPE -> "📵 فايتة"
                        android.provider.CallLog.Calls.REJECTED_TYPE -> "🚫 مرفوضة"
                        android.provider.CallLog.Calls.BLOCKED_TYPE -> "🚫 محظورة"
                        else -> "•"
                    }
                    out.add(dir + " " + who + "\n" + stamp(date) + (if (dur > 0) " — " + dur + " ثانية" else ""))
                    n++
                }
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    // Both directions from the messages provider, newest first.
    private fun smsRows(context: Context, limit: Int): List<String> {
        val out = ArrayList<String>()
        return try {
            val proj = arrayOf("address", "body", "date", "type")
            context.contentResolver.query(
                android.net.Uri.parse("content://sms"), proj, null, null, "date DESC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n < limit) {
                    val addr = c.getString(0) ?: ""
                    val body = c.getString(1) ?: ""
                    val date = c.getLong(2)
                    val type = c.getInt(3)
                    val dir = if (type == 2) "⬆️ صادر" else "⬇️ وارد"
                    out.add(dir + " " + addr + "\n" + stamp(date) + "\n" + body.take(160))
                    n++
                }
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun notifAccess(context: Context): Boolean {
        return try {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        } catch (e: Exception) {
            false
        }
    }

    fun battery(context: Context): String {
        return try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val i = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            "البطارية: " + level + "%" + (if (charging) " وبتتشحن" else "")
        } catch (e: Exception) {
            "مش قادر أقرا البطارية"
        }
    }

    private fun json(s: String?): JSONArray {
        return try {
            JSONArray(s ?: "[]")
        } catch (e: Exception) {
            JSONArray()
        }
    }
}
