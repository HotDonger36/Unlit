package com.unlit.app.data

/** One stretch of time inside one app, while the screen was on and unlocked. */
data class AppSpan(val pkg: String, val start: Long, val end: Long) {
    val ms: Long get() = end - start
}

/** One pick-up: from screen on to screen off. */
data class Session(
    val start: Long,
    val end: Long,
    val apps: List<AppSpan>,
    val ongoing: Boolean = false,
) {
    val ms: Long get() = end - start
}

/** A stretch of time away from the phone (between two sessions). */
data class Gap(val start: Long, val end: Long, val ongoing: Boolean = false) {
    val ms: Long get() = end - start
}

data class DayData(
    val dayStart: Long,
    /** End of the day, or now for today. */
    val end: Long,
    val sessions: List<Session>,
    val isToday: Boolean,
) {
    val phoneMs: Long get() = sessions.sumOf { it.ms }
    val elapsedMs: Long get() = end - dayStart
    val awayMs: Long get() = (elapsedMs - phoneMs).coerceAtLeast(0)
    val pickups: Int get() = sessions.size

    /** Away stretches inside this day, including the one before the first pick-up. */
    fun gaps(): List<Gap> {
        val out = ArrayList<Gap>()
        var t = dayStart
        for (s in sessions) {
            if (s.start > t) out.add(Gap(t, s.start))
            t = maxOf(t, s.end)
        }
        if (t < end) out.add(Gap(t, end, ongoing = isToday))
        return out
    }
}

data class BatterySample(val time: Long, val level: Int, val charging: Boolean)

data class AppStat(
    val pkg: String,
    val label: String,
    val ms: Long,
    /** Estimated percentage points of battery used while this app was open. */
    val battery: Double,
)

data class AppsSummary(
    val apps: List<AppStat>,
    val phoneMs: Long,
    val appsBattery: Double,
    val idleBattery: Double,
)

data class NightReport(
    val nightOf: Long,
    val windowStart: Long,
    val windowEnd: Long,
    val sessions: List<Session>,
    /** Longest uninterrupted stretch with the phone down. */
    val freeNight: Gap?,
    /** The whole sleep, including quick checks of the phone. */
    val sleep: Gap?,
    val nightPickups: Int,
    val lateMs: Long,
    val lateTopApp: String?,
    val avgFreeNightMs: Long?,
)

data class FirstAppShare(val label: String, val count: Int, val share: Double)

data class WeeklyInsight(
    val from: Long,
    val to: Long,
    val avgPhoneMs: Long,
    val prevAvgPhoneMs: Long?,
    val heaviestDay: Long?,
    val heaviestLateShare: Double,
    val pickupsPerDay: Double,
    val prevPickupsPerDay: Double?,
    val firstApps: List<FirstAppShare>,
    val totalPickups: Int,
    val quickReturnShare: Double?,
    val avgFreeNightMs: Long?,
    val chargeTip: String?,
    /** Each of the 7 days: start of day and time away from the phone. */
    val awayByDay: List<Pair<Long, Long>> = emptyList(),
    val totalAwayMs: Long = 0,
    val prevTotalAwayMs: Long? = null,
    val longestBreakMs: Long = 0,
    /** The day with the least phone time. */
    val calmestDay: Long? = null,
    /** Pickups counted for "first app after a pickup" (the last 7 days at most). */
    val firstAppPickups: Int = 0,
    /** 7 or 30 days, or null for all time. */
    val span: Int? = 7,
)
