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

    fun scheduleNightReport(context: Context) {
        val prefs = TrackerApp.instance.prefs
        val wm = WorkManager.getInstance(context)
        if (!prefs.nightReport) { wm.cancelUniqueWork("night"); return }
        val now = LocalTime.now()
        val target = LocalTime.of(prefs.nightReportMinutes / 60, prefs.nightReportMinutes % 60)
        var delayMin = java.time.Duration.between(now, target).toMinutes()
        if (delayMin <= 0) delayMin += 24 * 60
        wm.enqueueUniquePeriodicWork(
            "night", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<NightReportWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delayMin, TimeUnit.MINUTES).build()
        )
    }
}

/** Every 15 minutes: note the battery level, and share totals if the leaderboard is on. */
class SampleWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        BatterySampler.record(applicationContext)
        val app = TrackerApp.instance
        app.repo.db.pruneBattery(System.currentTimeMillis() - 120L * 24 * 3_600_000)
        if (app.prefs.leaderboardJoined && System.currentTimeMillis() - app.prefs.lastUpload > 3 * 3_600_000L) {
            runCatching { Leaderboard.upload(app) }
        }
        return Result.success()
    }
}

class NightReportWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = TrackerApp.instance
        if (!app.prefs.nightReport) return Result.success()
        val r = app.repo.night(Days.today())
        val free = r.freeNight ?: return Result.success()
        val text = "Phone-free for ${Fmt.dur(free.ms)}. Put down ${Fmt.time(free.start)}, " +
            "${r.nightPickups} night " + (if (r.nightPickups == 1) "pickup" else "pickups") + "."
        val open = PendingIntent.getActivity(
            applicationContext, 1,
            Intent(applicationContext, MainActivity::class.java).putExtra("open", "night"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(applicationContext, TrackerApp.CH_REPORT)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("Your night report")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(applicationContext).notify(2, n) }
        return Result.success()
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
