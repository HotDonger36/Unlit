package com.unlit.app.data

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max

/** Everything the screens need, computed on demand from usage events and battery samples. */
class Repository(context: Context) {
    val reader = UsageReader(context)
    val db = Db(context)

    // ---------- Days ----------

    fun day(d: LocalDate): DayData {
        val today = Days.today()
        val start = Days.start(d)
        val isToday = d == today
        val end = if (isToday) System.currentTimeMillis() else Days.end(d)
        if (d.isAfter(today)) return DayData(start, start, emptyList(), false)
        if (!isToday) {
            db.cachedDay(d)?.let { return DayData(start, end, it, false) }
        }
        val sessions = reader.sessions(start, end)
        // Cache finished days (not yesterday right after midnight: events can still arrive late).
        if (!isToday && sessions.isNotEmpty() && ChronoUnit.DAYS.between(d, today) >= 1 &&
            System.currentTimeMillis() - Days.end(d) > 2 * 3_600_000L
        ) db.cacheDay(d, sessions)
        return DayData(start, end, sessions, isToday)
    }

    fun days(from: LocalDate, to: LocalDate): List<DayData> {
        val out = ArrayList<DayData>()
        var d = from
        while (!d.isAfter(to)) { out.add(day(d)); d = d.plusDays(1) }
        return out
    }

    fun battery(from: Long, to: Long): BatteryTrack = BatteryTrack(db.battery(from, to))

    // ---------- Apps ----------

    fun apps(from: LocalDate, to: LocalDate): AppsSummary {
        val days = days(from, to)
        val track = battery(Days.start(from), Days.end(to))
        val ms = HashMap<String, Long>()
        val batt = HashMap<String, Double>()
        var phone = 0L
        var appsBatt = 0.0
        for (day in days) for (s in day.sessions) {
            phone += s.ms
            var covered = 0L
            for (a in s.apps) {
                ms[a.pkg] = (ms[a.pkg] ?: 0) + a.ms
                val d = track.drop(a.start, a.end)
                batt[a.pkg] = (batt[a.pkg] ?: 0.0) + d
                covered += a.ms
            }
            val sessionDrop = track.drop(s.start, s.end)
            appsBatt += sessionDrop
            // Time on the lock screen or between apps.
            val rest = s.ms - covered
            if (rest > 0) {
                ms[OTHER] = (ms[OTHER] ?: 0) + rest
                batt[OTHER] = (batt[OTHER] ?: 0.0) + max(0.0, sessionDrop - s.apps.sumOf { track.drop(it.start, it.end) })
            }
        }
        var idle = 0.0
        for (day in days) for (g in day.gaps()) idle += track.drop(g.start, g.end)
        val list = ms.entries
            .map { (pkg, t) -> AppStat(pkg, if (pkg == OTHER) "Lock screen and other" else reader.label(pkg), t, batt[pkg] ?: 0.0) }
            .filter { it.ms >= 30_000 }
            .sortedByDescending { it.ms }
        return AppsSummary(list, phone, appsBatt, idle)
    }

    fun topApp(day: DayData): String? {
        val ms = HashMap<String, Long>()
        for (s in day.sessions) for (a in s.apps) if (a.pkg !in reader.launchers) ms[a.pkg] = (ms[a.pkg] ?: 0) + a.ms
        return ms.maxByOrNull { it.value }?.key?.let { reader.label(it) }
    }

    /** First real app opened in a session (skips the home screen). */
    fun firstApp(s: Session): String? = s.apps.firstOrNull { it.pkg !in reader.launchers }?.pkg

    // ---------- Today ----------

    /** Average pick-ups on the last 7 days up to the same time of day. */
    fun usualPickupsByNow(): Double? {
        val today = Days.today()
        val sinceMidnight = System.currentTimeMillis() - Days.start(today)
        val counts = (1..7).map { today.minusDays(it.toLong()) }.map { d ->
            val day = day(d)
            if (day.sessions.isEmpty()) null else day.sessions.count { it.start - day.dayStart <= sinceMidnight }
        }.filterNotNull()
        return if (counts.size >= 2) counts.average() else null
    }

    // ---------- Night ----------

    /** The night that ends on the morning of [morning]: 21:00 the evening before to 11:00. */
    /**
     * The sleep that ended on [morning]'s date, found from the phone rather than the clock, so
     * shift sleep in the afternoon works as well as a normal night: the longest stretch of 3 h or
     * more with the phone down. Quick checks (under 5 min) between stretches of 30 min or more
     * count as night pickups inside the same sleep.
     */
    fun night(morning: LocalDate): NightReport {
        val eve = morning.minusDays(1)
        val dayStart = Days.start(morning)
        val now = System.currentTimeMillis()
        val from = Days.start(eve)
        val to = minOf(Days.end(morning), now)
        val sessions = (day(eve).sessions + day(morning).sessions).sortedBy { it.start }
        val gaps = ArrayList<Gap>()
        var t = from
        for (s in sessions) { if (s.start > t) gaps.add(Gap(t, s.start)); t = maxOf(t, s.end) }
        if (t < to) gaps.add(Gap(t, to, ongoing = to == now))

        val prefs = com.unlit.app.TrackerApp.instance.prefs
        val core: Gap?
        val sleep: Gap
        if (!prefs.sleepAuto) {
            // Sleep hours set in Settings: the window that ends on this date.
            val sEnd = Days.at(morning, prefs.sleepTo / 60, prefs.sleepTo % 60)
            val sStart = if (prefs.sleepFrom < prefs.sleepTo) Days.at(morning, prefs.sleepFrom / 60, prefs.sleepFrom % 60)
            else Days.at(eve, prefs.sleepFrom / 60, prefs.sleepFrom % 60)
            if (now <= sStart) {
                return NightReport(dayStart, sStart, sEnd, emptyList(), null, null, 0, 0L, null, null)
            }
            sleep = Gap(sStart, minOf(sEnd, now), ongoing = now < sEnd)
            core = gaps.mapNotNull { g ->
                val a0 = maxOf(g.start, sleep.start); val b0 = minOf(g.end, sleep.end)
                if (b0 > a0) Gap(a0, b0, g.ongoing && b0 == g.end) else null
            }.maxByOrNull { it.ms }
        } else {
            core = gaps.filter { it.end > dayStart && it.ms >= MIN_SLEEP }.maxByOrNull { it.ms }
            if (core == null) {
                return NightReport(dayStart, dayStart, minOf(Days.end(morning), now), emptyList(), null, null, 0, 0L, null, null)
            }
            // Grow the sleep across quick checks of the phone.
            val k = gaps.indexOf(core)
            var a = k
            var b = k
            fun quickBetween(g1: Gap, g2: Gap) = g2.start - g1.end <= QUICK_CHECK && g2.ms >= 30 * 60_000L && g1.ms >= 30 * 60_000L
            while (a > 0 && quickBetween(gaps[a - 1], gaps[a])) a--
            while (b < gaps.size - 1 && quickBetween(gaps[b], gaps[b + 1])) b++
            sleep = Gap(gaps[a].start, gaps[b].end, gaps[b].ongoing)
        }
        val pickups = sessions.count { it.start >= sleep.start && it.start < sleep.end && (prefs.sleepAuto.not() || it.end <= sleep.end) }

        val wStart = sleep.start - 2 * 3_600_000L
        val wEnd = minOf(sleep.end + 3_600_000L, now)
        val inWindow = sessions.filter { it.end > wStart && it.start < wEnd }
            .map { Session(maxOf(it.start, wStart), minOf(it.end, wEnd), it.apps.filter { x -> x.end > wStart && x.start < wEnd }, it.ongoing) }

        // Phone time in the 2 hours before falling asleep.
        var lateMs = 0L
        val lateApps = HashMap<String, Long>()
        for (s in inWindow) {
            val x0 = maxOf(s.start, wStart); val x1 = minOf(s.end, sleep.start)
            if (x1 > x0) {
                lateMs += x1 - x0
                for (sp in s.apps) {
                    val y0 = maxOf(sp.start, x0); val y1 = minOf(sp.end, x1)
                    if (y1 > y0 && sp.pkg !in reader.launchers) lateApps[sp.pkg] = (lateApps[sp.pkg] ?: 0) + (y1 - y0)
                }
            }
        }
        return NightReport(
            nightOf = dayStart, windowStart = wStart, windowEnd = sleep.end + 3_600_000L,
            sessions = inWindow, freeNight = core, sleep = sleep, nightPickups = pickups, lateMs = lateMs,
            lateTopApp = lateApps.maxByOrNull { it.value }?.key?.let { reader.label(it) },
            avgFreeNightMs = null,
        )
    }

    fun nightWithAverage(morning: LocalDate): NightReport {
        val r = night(morning)
        val others = (1..7).map { night(morning.minusDays(it.toLong())).freeNight?.ms }.filterNotNull().filter { it > 0 }
        return r.copy(avgFreeNightMs = if (others.size >= 2) others.average().toLong() else null)
    }

    // ---------- Your data ----------

    /** Days of history Unlit can show: from its oldest record, at least today. */
    fun historyDays(): Int {
        val oldest = db.oldest() ?: return 1
        return (ChronoUnit.DAYS.between(Days.of(oldest), Days.today()) + 1).toInt().coerceAtLeast(1)
    }

    /** One line per day: date, minutes on the phone and away, pickups, most used app. */
    fun exportCsv(): String {
        val today = Days.today()
        val n = historyDays().coerceAtMost(120)
        val sb = StringBuilder("date,phone_minutes,away_minutes,pickups,top_app\n")
        for (k in n - 1 downTo 0) {
            val d = today.minusDays(k.toLong())
            val day = day(d)
            val top = topApp(day)?.replace(",", " ") ?: ""
            sb.append("$d,${day.phoneMs / 60_000},${day.awayMs / 60_000},${day.pickups},$top\n")
        }
        return sb.toString()
    }

    // ---------- Weekly insight ----------

    /** A summary of the last [span] full days (7 or 30), or of every day Unlit has (null). */
    fun weekly(span: Int? = 7): WeeklyInsight {
        val today = Days.today()
        val to = today.minusDays(1)
        val firstDay = db.oldest()?.let { Days.of(it) } ?: to
        val from = if (span == null) minOf(firstDay, to) else to.minusDays(span - 1L)
        val length = to.toEpochDay() - from.toEpochDay() + 1
        val week = days(from, to).filter { it.sessions.isNotEmpty() }
        val prev = if (span == null) emptyList() else days(from.minusDays(length), from.minusDays(1)).filter { it.sessions.isNotEmpty() }
        // Which app comes first after a pickup: Android keeps that detail for about a week.
        val recentFirst = week.takeLast(7)

        val avg = if (week.isEmpty()) 0L else week.sumOf { it.phoneMs } / week.size
        val prevAvg = if (prev.size >= 3) prev.sumOf { it.phoneMs } / prev.size else null
        val heavy = week.maxByOrNull { it.phoneMs }
        val lateShare = heavy?.let { d ->
            val cut = d.dayStart + 22 * 3_600_000L
            val late = d.sessions.sumOf { s -> max(0L, s.end - maxOf(s.start, cut)) }
            if (d.phoneMs > 0) late.toDouble() / d.phoneMs else 0.0
        } ?: 0.0

        val pickups = week.sumOf { it.pickups }
        val firstCounts = HashMap<String, Int>()
        var quick = 0
        var topPkgPickups = 0
        for (d in recentFirst) for (s in d.sessions) {
            val p = firstApp(s) ?: continue
            firstCounts[p] = (firstCounts[p] ?: 0) + 1
        }
        val totalFirst = firstCounts.values.sum()
        val sorted = firstCounts.entries.sortedByDescending { it.value }
        val top4 = sorted.take(4).map { FirstAppShare(reader.label(it.key), it.value, it.value.toDouble() / max(1, totalFirst)) }
        val otherCount = sorted.drop(4).sumOf { it.value }
        val firstApps = if (otherCount > 0) top4 + FirstAppShare("Other", otherCount, otherCount.toDouble() / totalFirst) else top4
        val topPkg = sorted.firstOrNull()?.key
        if (topPkg != null) for (d in recentFirst) for (s in d.sessions) if (firstApp(s) == topPkg) {
            topPkgPickups++
            if (s.ms < 2 * 60_000) quick++
        }

        val nights = (0..6).mapNotNull { night(today.minusDays(it.toLong())).freeNight?.ms }.filter { it > 0 }

        // For the weekly card: time away on each day that has data.
        val all = days(from, to)
        val awayByDay = all.map { d -> d.dayStart to (if (d.sessions.isEmpty()) 0L else d.awayMs) }
        val prevAway = if (prev.size >= 3) prev.sumOf { it.awayMs } else null
        val longestBreak = week.flatMap { it.gaps() }.maxOfOrNull { it.ms } ?: 0L

        return WeeklyInsight(
            from = Days.start(from), to = Days.start(to),
            avgPhoneMs = avg, prevAvgPhoneMs = prevAvg,
            heaviestDay = heavy?.dayStart, heaviestLateShare = lateShare,
            pickupsPerDay = if (week.isEmpty()) 0.0 else pickups.toDouble() / week.size,
            prevPickupsPerDay = if (prev.size >= 3) prev.sumOf { it.pickups }.toDouble() / prev.size else null,
            firstApps = firstApps, totalPickups = pickups, firstAppPickups = totalFirst, span = span,
            quickReturnShare = if (topPkgPickups >= 5) quick.toDouble() / topPkgPickups else null,
            avgFreeNightMs = if (nights.size >= 2) nights.average().toLong() else null,
            chargeTip = chargeTip(today),
            awayByDay = awayByDay,
            totalAwayMs = week.sumOf { it.awayMs },
            prevTotalAwayMs = prevAway,
            longestBreakMs = longestBreak,
            calmestDay = week.minByOrNull { it.phoneMs }?.dayStart,
        )
    }

    /** Compares nights when the phone went on the charger early with the others. */
    private fun chargeTip(today: LocalDate): String? {
        val early = ArrayList<Int>(); val late = ArrayList<Int>()
        for (i in 0..13) {
            val morning = today.minusDays(i.toLong())
            val eve = morning.minusDays(1)
            val track = battery(Days.at(eve, 20), Days.at(morning, 6))
            if (track.isEmpty) continue
            val spans = track.chargingSpans(Days.at(eve, 20), Days.at(morning, 6))
            val n = night(morning)
            val firstCharge = spans.firstOrNull()?.first
            if (firstCharge != null && firstCharge <= Days.at(eve, 23, 30)) early.add(n.nightPickups) else late.add(n.nightPickups)
        }
        if (early.size < 2 || late.size < 2) return null
        val diff = late.average() - early.average()
        if (diff < 1) return null
        return "On nights you charged the phone before 23:30, you picked it up ${Math.round(diff)} " +
            (if (Math.round(diff) == 1L) "time" else "times") + " less overnight. Try that again this week."
    }

    companion object {
        const val OTHER = "__other__"
        const val MIN_SLEEP = 3 * 3_600_000L
        const val QUICK_CHECK = 5 * 60_000L
    }
}
