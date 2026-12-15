package com.hellbuilder.app.modules.pingdemo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Throwaway module used to prove that Hell Builder can take a brand-new module and
// place it end to end: manifest component, tab in the strip, and a command in the
// bot menu. It does one visible thing: when the system sends it the ping action it
// writes the line below to the log. Nothing else in the app depends on it.
class PingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        android.util.Log.i("PingDemo", "pong from a brand-new module")
    }
}
