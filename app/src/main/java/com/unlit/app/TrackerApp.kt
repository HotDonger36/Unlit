package com.unlit.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.unlit.app.data.Prefs
import com.unlit.app.data.Repository
import com.unlit.app.tracking.Scheduler

class TrackerApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var repo: Repository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        repo = Repository(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_REPORT, "Night report", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_TRACKING, "Battery tracking", NotificationManager.IMPORTANCE_MIN))
        Scheduler.ensure(this)
        com.unlit.app.widget.ScreenWatch.register(this)
    }

    companion object {
        const val CH_REPORT = "night_report"
        const val CH_TRACKING = "tracking"
        lateinit var instance: TrackerApp
            private set
    }
}
