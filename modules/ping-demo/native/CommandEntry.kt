package com.hellbuilder.app.modules.pingdemo

import android.content.Context

// The whole point of the test: this class is the module's own command handler. The
// shell finds it from bot.json and calls it, so adding this module needs no change
// anywhere in the shell.
object CommandEntry {
    @JvmStatic
    fun handle(context: Context, command: String, arg: String): String? {
        return when (command) {
            "ping" -> "بينج شغال — من الموديول نفسه، من غير أي تعديل في الشل."
            else -> null
        }
    }
}
