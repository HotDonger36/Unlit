package com.unlit.app.tracking

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.unlit.app.MainActivity
import com.unlit.app.R
import com.unlit.app.TrackerApp
import com.unlit.app.data.BatterySample
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.net.Leaderboard
import java.time.LocalTime
import java.util.concurrent.TimeUnit

object BatterySampler {
    fun read(context: Context): BatterySample? {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        return fromIntent(i)
    }

    fun fromIntent(i: Intent): BatterySample? {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return null
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        return BatterySample(System.currentTimeMillis(), level * 100 / scale, plugged)
    }

    fun record(context: Context) {
        read(context)?.let { TrackerApp.instance.repo.db.addBattery(it) }
    }
}

/** Schedules the background jobs. Safe to call many times. */
object Scheduler {
    fun ensure(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            "battery", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SampleWorker>(15, TimeUnit.MINUTES).build()
        )
        scheduleNightReport(context)
        if (TrackerApp.instance.prefs.preciseBattery) PreciseTrackingService.start(context)
    }

    /** The night report is sent from [SampleWorker] once a sleep has ended; the old fixed-time job is retired. */
    fun scheduleNightReport(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork("night")
    }
}

/** Every 15 minutes: note the battery level, and share totals if the leaderboard is on. */
class SampleWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        BatterySampler.record(applicationContext)
        val app = TrackerApp.instance
        app.repo.db.pruneBattery(System.currentTimeMillis() - 120L * 24 * 3_600_000)
        runCatching { NightReportWorker.maybeNotify(applicationContext) }
        com.unlit.app.widget.Widgets.refresh(applicationContext)
        if (app.prefs.leaderboardJoined && System.currentTimeMillis() - app.prefs.lastUpload > 3 * 3_600_000L) {
            runCatching { Leaderboard.upload(app) }
        }
        return Result.success()
    }
}

/** Kept so already-queued jobs from older versions still resolve; it just checks for a finished sleep. */
class NightReportWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        maybeNotify(applicationContext)
        return Result.success()
    }

    companion object {
        /** Sends the report about 30 minutes after a sleep ends, once per sleep, whatever the time of day. */
        fun maybeNotify(context: Context) {
            val app = TrackerApp.instance
            if (!app.prefs.nightReport) return
            val now = System.currentTimeMillis()
            val r = app.repo.night(Days.today())
            val sleep = r.sleep ?: return
            if (sleep.ongoing) return
            if (now - sleep.end < 30 * 60_000L || now - sleep.end > 6 * 3_600_000L) return
            if (app.prefs.lastNightReport >= sleep.end) return
            app.prefs.lastNightReport = sleep.end
            val text = "Slept from ${Fmt.time(sleep.start)} to ${Fmt.time(sleep.end)}, phone-free for ${Fmt.dur(r.freeNight?.ms ?: sleep.ms)}. " +
                "${r.nightPickups} " + (if (r.nightPickups == 1) "pickup" else "pickups") + " in between."
            val open = PendingIntent.getActivity(
                context, 1,
                Intent(context, MainActivity::class.java).putExtra("open", "night"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = NotificationCompat.Builder(context, TrackerApp.CH_REPORT)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle("Your sleep report")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(2, n) }
        }
    }
}

/**
 * Optional: stays running so every 1% change in battery is recorded.
 * This makes per-app battery estimates much sharper than 15-minute samples.
 */
class PreciseTrackingService : Service() {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> BatterySampler.fromIntent(i)
                else -> BatterySampler.read(c)
            }?.let { TrackerApp.instance.repo.db.addBattery(it) }
            if (i.action == Intent.ACTION_SCREEN_ON || i.action == Intent.ACTION_SCREEN_OFF) com.unlit.app.widget.ScreenWatch.onScreen(c)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = NotificationCompat.Builder(this, TrackerApp.CH_TRACKING)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("Tracking battery")
            .setContentText("Turn this off in Settings any time")
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 3, n, type)
        ContextCompat.registerReceiver(this, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            runCatching { context.startForegroundService(Intent(context, PreciseTrackingService::class.java)) }
        }
        fun stop(context: Context) {
            context.stopService(Intent(context, PreciseTrackingService::class.java))
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        BatterySampler.record(context)
        Scheduler.ensure(context)
    }
}
