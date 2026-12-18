package com.unlit.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** European formats: 24 h clock, day before month, "2h 45" durations. */
object Fmt {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
    private val longDate = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.UK)
    private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.UK)
    private val weekday = DateTimeFormatter.ofPattern("EEE", Locale.UK)
    private val weekdayLong = DateTimeFormatter.ofPattern("EEEE", Locale.UK)
    private val weekdayNum = DateTimeFormatter.ofPattern("EEE d", Locale.UK)

    fun dur(ms: Long): String {
        val m = (ms / 60_000.0).roundToInt()
        if (m < 60) return "$m\u2009min"
        val h = m / 60
        val mm = m % 60
        return "${h}h\u2009" + mm.toString().padStart(2, '0')
    }

    fun time(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(time)
    fun longDate(d: LocalDate): String = d.format(longDate)
    fun shortDate(d: LocalDate): String = d.format(shortDate)
    fun dayMonth(d: LocalDate): String = d.format(dayMonth)
    fun weekday(d: LocalDate): String = d.format(weekday)
    fun weekdayLong(d: LocalDate): String = d.format(weekdayLong)
    fun weekdayNum(d: LocalDate): String = d.format(weekdayNum)
    fun pct(v: Double): String = "${v.roundToInt()}%"

    /** "9 to 15 December" or "28 November to 4 December". */
    fun range(a: LocalDate, b: LocalDate): String =
        if (a.month == b.month) "${a.dayOfMonth} to ${b.format(dayMonth)}"
        else "${a.format(dayMonth)} to ${b.format(dayMonth)}"
}

object Days {
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun today(): LocalDate = LocalDate.now(zone)
    fun start(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun end(d: LocalDate): Long = start(d.plusDays(1))
    fun of(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun at(d: LocalDate, hour: Int, minute: Int = 0): Long =
        d.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    /** Hours since midnight (0..24) of a time on the given day. */
    fun hourOf(d: LocalDate, ms: Long): Float = ((ms - start(d)) / 3_600_000.0).toFloat()
}
