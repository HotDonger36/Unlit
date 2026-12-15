package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.BatteryTrack
import com.unlit.app.data.DayData
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.Session
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.ListRow
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.Segmented
import com.unlit.app.ui.components.TextButtonU
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max

private class TimelineData(val day: DayData, val track: BatteryTrack, val labels: Map<String, String>)

private const val HOUR = 3_600_000L

@Composable
fun TimelineScreen(
    refresh: Int,
    startDate: LocalDate?,
    onHistory: () -> Unit,
    onBack: (() -> Unit)?,
) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var date by remember(startDate) { mutableStateOf(startDate ?: today) }
    val data = rememberLoad(refresh, date) {
        val day = repo.day(date)
        val labels = HashMap<String, String>()
        for (s in day.sessions) for (a in s.apps) labels.getOrPut(a.pkg) { repo.reader.label(a.pkg) }
        TimelineData(day, repo.battery(day.dayStart, Days.end(date)), labels)
    }
    var cursor by remember(date) { mutableStateOf<Float?>(null) }
    var range by remember(date) { mutableStateOf<Pair<Float, Float>?>(null) }
    val haptics = LocalHapticFeedback.current

    Screen(title = "Timeline", onBack = onBack) {
        Text(Fmt.longDate(date), style = T.mono, color = T.p.muted)
        val sel = when (date) { today -> 0; today.minusDays(1) -> 1; else -> -1 }
        Segmented(listOf(0 to "Today", 1 to "Yesterday", 2 to "History"), sel) {
            when (it) {
                0 -> date = today
                1 -> date = today.minusDays(1)
                else -> onHistory()
            }
        }
        if (data == null) { Loading(); return@Screen }
        val day = data.day
        val maxHour = if (day.isToday) Days.hourOf(date, day.end) else 24f
        fun msAt(h: Float) = day.dayStart + (h * HOUR).toLong()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // What's under your finger, or the selected period.
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                val c = cursor
                val r = range
                when {
                    r != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${Fmt.time(msAt(r.first))} to ${Fmt.time(msAt(r.second))}", style = T.number, color = T.p.fg)
                            Text("Drag the bars to change the period", style = T.rowSub, color = T.p.muted)
                        }
                        TextButtonU("Clear", { range = null })
                    }
                    c != null -> Tooltip(data, msAt(c))
                    else -> Text("Drag along the bar to see any moment.\nHold still to pick a period.", style = T.rowSub, color = T.p.muted)
                }
            }

            val away = T.p.away
            val phone = T.p.phone
            val empty = T.p.track
            val handleColor = T.p.fg
            val bg = T.p.bg
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .pointerInput(date, maxHour) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val w = size.width.toFloat()
                            fun hourAt(x: Float) = (x / w * 24f).coerceIn(0f, maxHour)
                            val h0 = hourAt(down.position.x)
                            val r = range
                            if (r != null) {
                                // Move whichever bar is closer.
                                var handle = if (abs(h0 - r.first) < abs(h0 - r.second)) 0 else 1
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val h = hourAt(ch.position.x)
                                    val cur = range ?: break
                                    var a = if (handle == 0) h else cur.first
                                    var b = if (handle == 1) h else cur.second
                                    if (a > b) { val t = a; a = b; b = t; handle = 1 - handle }
                                    range = a to b
                                    ch.consume()
                                }
                            } else {
                                cursor = h0
                                // Wait up to 450 ms: a still finger means "hold", a moving one means "scrub".
                                var released = false
                                val held = withTimeoutOrNull(450L) {
                                    var done = false
                                    while (!done) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id }
                                        if (ch == null || !ch.pressed) {
                                            released = true
                                            done = true
                                        } else if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                            cursor = hourAt(ch.position.x); ch.consume()
                                            done = true
                                        }
                                    }
                                    false
                                }
                                if (held == null) {
                                    // Held still: switch to a period with two bars.
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val cc = cursor ?: h0
                                    range = (cc - 1f).coerceIn(0f, maxHour) to (cc + 1f).coerceIn(0f, maxHour)
                                    cursor = null
                                }
                                // Keep scrubbing (or moving the new end bar) until the finger lifts.
                                while (!released) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val h = hourAt(ch.position.x)
                                    val cur = range
                                    if (cur != null) {
                                        range = if (h >= cur.first) cur.first to h else h to cur.first
                                    } else cursor = h
                                    ch.consume()
                                }
                            }
                        }
                    }
            ) {
                val w = size.width
                val barTop = 12.dp.toPx()
                val barH = size.height - 24.dp.toPx()
                val nowX = maxHour / 24f * w
                val r6 = CornerRadius(6.dp.toPx())
                drawRoundRect(empty, Offset(0f, barTop), Size(w, barH), r6)
                drawRect(away, Offset(0f, barTop), Size(nowX, barH))
                for (s in day.sessions) {
                    val a = Days.hourOf(date, s.start) / 24f * w
                    val b = Days.hourOf(date, s.end) / 24f * w
                    drawRect(phone, Offset(a, barTop), Size(max(b - a, 2f), barH))
                }
                val rr = range
                if (rr != null) {
                    val a = rr.first / 24f * w
                    val b = rr.second / 24f * w
                    val shade = bg.copy(alpha = 0.7f)
                    drawRect(shade, Offset(0f, barTop), Size(a, barH))
                    drawRect(shade, Offset(b, barTop), Size(w - b, barH))
                    for (x in listOf(a, b)) {
                        drawRoundRect(handleColor, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height), CornerRadius(2.dp.toPx()))
                    }
                }
                val cc = cursor
                if (cc != null && rr == null) {
                    val x = cc / 24f * w
                    drawRoundRect(handleColor, Offset(x - 1.dp.toPx(), 2.dp.toPx()), Size(2.dp.toPx(), size.height - 4.dp.toPx()), CornerRadius(2f))
                }
            }
            HourAxis()
        }

        // Totals for the whole day, or the selected period.
        val a = range?.let { msAt(it.first) } ?: day.dayStart
        val b = range?.let { msAt(it.second) } ?: day.end
        var on = 0L
        for (s in day.sessions) on += max(0L, minOf(s.end, b) - maxOf(s.start, a))
        val awayMs = max(0L, (b - a) - on)
        Metrics(
            Triple(Fmt.dur(awayMs), "away", T.p.away),
            Triple(Fmt.dur(on), "on phone", null),
            Triple(if (data.track.isEmpty) "-" else Fmt.pct(data.track.drop(a, b)), "battery", null),
        )

        Section(if (range != null) "In this period" else if (day.isToday) "All of today" else "All day", "time · battery") {
            val rows = blocks(data, a, b)
            if (rows.isEmpty()) ListRow(null, "Nothing recorded here yet", null, null)
            rows.forEach { row ->
                ListRow(row.time, row.title, row.sub, row.batt.ifBlank { null }, dot = if (row.on) T.p.phone else T.p.away)
            }
        }
    }
}

@Composable
private fun Tooltip(data: TimelineData, t: Long) {
    val day = data.day
    val s = day.sessions.firstOrNull { t >= it.start && t <= it.end }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (s != null) {
            val app = s.apps.firstOrNull { t >= it.start && t < it.end }
            val name = app?.let { data.labels[it.pkg] } ?: "Phone unlocked"
            val inApp = app?.let { a -> s.apps.filter { it.pkg == a.pkg }.sumOf { it.ms } } ?: 0L
            Text("${Fmt.time(t)}  $name", style = T.number, color = T.p.fg)
            Text("Picked up ${Fmt.time(s.start)}, ${if (s.ongoing) "still on" else "put down " + Fmt.time(s.end)} · ${Fmt.dur(s.ms)}", style = T.rowSub, color = T.p.muted)
            if (app != null) {
                val batt = if (data.track.isEmpty) "" else " · " + Fmt.pct(s.apps.filter { it.pkg == app.pkg }.sumOf { data.track.drop(it.start, it.end) }) + " battery"
                Text("${Fmt.dur(inApp)} in $name$batt", style = T.rowSub, color = T.p.muted)
            }
        } else {
            val g = day.gaps().firstOrNull { t >= it.start && t <= it.end }
            Text("${Fmt.time(t)}  Away", style = T.number, color = T.p.away)
            if (g != null) {
                Text("Put down ${Fmt.time(g.start)}, ${if (g.ongoing) "not picked up yet" else "picked up " + Fmt.time(g.end)}", style = T.rowSub, color = T.p.muted)
                val batt = if (data.track.isEmpty) "" else " · " + Fmt.pct(data.track.drop(g.start, g.end)) + " battery"
                Text("${Fmt.dur(g.ms)} away$batt", style = T.rowSub, color = T.p.muted)
            }
        }
    }
}

private class Block(val time: String, val on: Boolean, val title: String, val sub: String, val batt: String)

private fun blocks(data: TimelineData, a: Long, b: Long): List<Block> {
    val day = data.day
    val out = ArrayList<Block>()
    val all: List<Triple<Long, Long, Session?>> =
        day.sessions.map { Triple(it.start, it.end, it) } + day.gaps().map { Triple<Long, Long, Session?>(it.start, it.end, null) }
    for ((s0, e0, sess) in all.sortedByDescending { it.first }) {
        val lo = maxOf(a, s0); val hi = minOf(b, e0)
        if (hi <= lo) continue
        val batt = if (data.track.isEmpty) "" else Fmt.pct(data.track.drop(lo, hi))
        if (sess != null) {
            val per = HashMap<String, Long>()
            for (sp in sess.apps) {
                val x = maxOf(sp.start, lo); val y = minOf(sp.end, hi)
                if (y > x) per[sp.pkg] = (per[sp.pkg] ?: 0) + (y - x)
            }
            val sub = per.entries.sortedByDescending { it.value }.take(4)
                .joinToString(" · ") { (data.labels[it.key] ?: it.key) + " " + Fmt.dur(it.value) }
            out.add(Block(Fmt.time(lo), true, "On phone " + Fmt.dur(hi - lo), sub, batt))
        } else {
            val until = if (hi >= day.end && day.isToday) "now" else Fmt.time(hi)
            out.add(Block(Fmt.time(lo), false, "Away " + Fmt.dur(hi - lo), "Until $until", batt))
        }
    }
    return out
}

