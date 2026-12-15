package com.hellbuilder.app.modules.tracklocation

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

// Periodic check that the tracking service is still alive.
//
// This is the same idea as SmsForwarder's WorkManager cron jobs, done with the
// framework's JobScheduler so the app needs no extra library. A location
// foreground service may be started from the background when the app holds
// ACCESS_BACKGROUND_LOCATION, which is why this can bring tracking back on its
// own. Camera and microphone services cannot be started this way: Android
// refuses to create those from the background at all, so they stay dead until
// the app is next visible.
class ReviveJobService : JobService() {

    companion object {
        const val JOB_ID = 7712

        fun schedule(context: Context) {
            if (Build.VERSION.SDK_INT < 21) return
            try {
                val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                val info = JobInfo.Builder(JOB_ID, ComponentName(context, ReviveJobService::class.java))
                    .setPeriodic(15 * 60 * 1000L)
                    .setPersisted(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
                    .build()
                js.schedule(info)
            } catch (e: Exception) {
            }
        }

        fun cancel(context: Context) {
            try {
                val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                js.cancel(JOB_ID)
            } catch (e: Exception) {
            }
        }
    }

    override fun onStartJob(params: JobParameters?): Boolean {
        val prefs = getSharedPreferences("hell", MODE_PRIVATE)
        if (!prefs.getBoolean("track_armed", false)) {
            cancel(this)
            return false
        }
        val beat = prefs.getLong("track_beat", 0L)
        val quiet = if (beat == 0L) 999L else (System.currentTimeMillis() - beat) / 60000
        if (quiet < 3) return false
        try {
            val i = Intent()
            i.setClassName(packageName, "com.hellbuilder.app.modules.tracklocation.TrackService")
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            prefs.edit().putString("module_error_track", "الخدمة كانت واقفة وأنا شغلتها تاني الساعة " +
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())).apply()
        } catch (e: Exception) {
            prefs.edit().putString("module_error_track", "مش قادر أشغل الخدمة من الخلفية: " + (e.message ?: "")).apply()
        }
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
