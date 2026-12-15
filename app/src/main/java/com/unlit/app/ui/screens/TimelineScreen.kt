package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Chips
import com.unlit.app.ui.components.Dot
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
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

    Screen(title = "Timeline", overline = Fmt.longDate(date), onBack = onBack) {
        val sel = when (date) { today -> 0; today.minusDays(1) -> 1; else -> -1 }
        Chips(listOf("Today", "Yesterday", "History"), sel) {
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

        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    range?.let { "${Fmt.time(msAt(it.first))} to ${Fmt.time(msAt(it.second))} · drag the bars" }
                        ?: "Drag to inspect · hold to select a period",
                    style = T.small, color = T.p.muted, modifier = Modifier.weight(1f),
                )
                if (range != null) {
                    Text(
                        "Clear", style = T.label, color = T.p.accent,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { range = null }
                            .heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 12.dp),
                    )
                }
            }

            // Tooltip for the scrub cursor.
            val c = cursor
            Box(Modifier.fillMaxWidth().heightIn(min = 76.dp)) {
                if (c != null && range == null) Tooltip(data, msAt(c))
            }

            val accent = T.p.accent
            val away = T.p.away
            val empty = T.p.cardHigh
            val text = T.p.text
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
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
                drawRect(away.copy(alpha = 0.85f), Offset(0f, barTop), Size(nowX, barH))
                for (s in day.sessions) {
                    val a = Days.hourOf(date, s.start) / 24f * w
                    val b = Days.hourOf(date, s.end) / 24f * w
                    drawRect(accent, Offset(a, barTop), Size(max(b - a, 2f), barH))
                }
                val rr = range
                if (rr != null) {
                    val a = rr.first / 24f * w
                    val b = rr.second / 24f * w
                    val shade = Color.Black.copy(alpha = 0.55f)
                    drawRect(shade, Offset(0f, barTop), Size(a, barH))
                    drawRect(shade, Offset(b, barTop), Size(w - b, barH))
                    for (x in listOf(a, b)) {
                        drawRoundRect(text, Offset(x - 3.dp.toPx(), 0f), Size(6.dp.toPx(), size.height), CornerRadius(3.dp.toPx()))
                    }
                }
                val cc = cursor
                if (cc != null && rr == null) {
                    val x = cc / 24f * w
                    drawRoundRect(text, Offset(x - 1.5.dp.toPx(), 2.dp.toPx()), Size(3.dp.toPx(), size.height - 4.dp.toPx()), CornerRadius(2f))
                }
            }
            HourAxis()
        }

        // Summary of the whole day, or of the selected period.
        val a = range?.let { msAt(it.first) } ?: day.dayStart
        val b = range?.let { msAt(it.second) } ?: day.end
        var on = 0L
        for (s in day.sessions) on += max(0L, minOf(s.end, b) - maxOf(s.start, a))
        val awayMs = max(0L, (b - a) - on)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Summary("On phone", Fmt.dur(on), T.p.accent, Modifier.weight(1f))
            Summary("Away", Fmt.dur(awayMs), T.p.away, Modifier.weight(1f))
            Summary("Battery", if (data.track.isEmpty) "-" else Fmt.pct(data.track.drop(a, b)), T.p.text, Modifier.weight(1f))
        }

        Row {
            Text(if (range != null) "In this period" else if (day.isToday) "All of today" else "All day", style = T.h2, color = T.p.text, modifier = Modifier.weight(1f))
            Text("Time · battery", style = T.small, color = T.p.muted)
        }
        Card {
            val rows = blocks(data, a, b)
            if (rows.isEmpty()) Text("Nothing recorded here yet.", style = T.small, color = T.p.muted)
            rows.forEach { row ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(row.time, style = T.label, color = T.p.muted, modifier = Modifier.width(44.dp))
                    Box(Modifier.padding(top = 5.dp)) { Dot(if (row.on) T.p.accent else T.p.away) }
                    Column(Modifier.weight(1f)) {
                        Text(row.title, style = T.label, color = T.p.text)
                        if (row.sub.isNotBlank()) Text(row.sub, style = T.small, color = T.p.muted)
                    }
                    Text(row.batt, style = T.label, color = T.p.text2)
                }
            }
        }
    }
}

@Composable
private fun Summary(label: String, value: String, color: Color, modifier: Modifier) {
    Card(modifier) {
        Text(label, style = T.small, color = T.p.muted)
        Text(value, style = T.h2, color = color)
    }
}

@Composable
private fun Tooltip(data: TimelineData, t: Long) {
    val day = data.day
    val s = day.sessions.firstOrNull { t >= it.start && t <= it.end }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (s != null) {
            val app = s.apps.firstOrNull { t >= it.start && t < it.end }
            val name = app?.let { data.labels[it.pkg] } ?: "Phone unlocked"
            val inApp = app?.let { a -> s.apps.filter { it.pkg == a.pkg }.sumOf { it.ms } } ?: 0L
            Text("$name  ${Fmt.time(t)}", style = T.h2, color = T.p.accent)
            Text("Session ${Fmt.time(s.start)} to ${if (s.ongoing) "now" else Fmt.time(s.end)}, ${Fmt.dur(s.ms)}", style = T.small, color = T.p.text2)
            if (app != null) {
                val batt = if (data.track.isEmpty) "" else " · " + Fmt.pct(s.apps.filter { it.pkg == app.pkg }.sumOf { data.track.drop(it.start, it.end) }) + " battery"
                Text("${Fmt.dur(inApp)} in $name$batt", style = T.small, color = T.p.muted)
            }
        } else {
            val g = day.gaps().firstOrNull { t >= it.start && t <= it.end }
            Text("Away  ${Fmt.time(t)}", style = T.h2, color = T.p.away)
            if (g != null) {
                Text(
                    "Put down ${Fmt.time(g.start)}, picked up ${if (g.ongoing) "not yet" else Fmt.time(g.end)}",
                    style = T.small, color = T.p.text2,
                )
                val batt = if (data.track.isEmpty) "" else " · " + Fmt.pct(data.track.drop(g.start, g.end)) + " battery"
                Text("${Fmt.dur(g.ms)} away$batt", style = T.small, color = T.p.muted)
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

