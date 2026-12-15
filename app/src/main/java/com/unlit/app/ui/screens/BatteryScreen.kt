package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Chips
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Legend
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.StatCard
import com.unlit.app.ui.components.StatRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import java.time.LocalDate

@Composable
fun BatteryScreen(refresh: Int, onBack: () -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var date by remember { mutableStateOf(today) }
    var picking by remember { mutableStateOf(false) }
    val data = rememberLoad(refresh, date) {
        val day = repo.day(date)
        val track = repo.battery(day.dayStart, Days.end(date))
        val apps = repo.apps(date, date)
        Triple(day, track, apps)
    }
    if (picking) RangePickerDialog(onDismiss = { picking = false }, onPick = { a, _ -> date = a; picking = false })

    Screen(title = "Battery", overline = Fmt.longDate(date), onBack = onBack) {
        val sel = when (date) { today -> 0; today.minusDays(1) -> 1; else -> 2 }
        Chips(listOf("Today", "Yesterday", "Pick a day"), sel) {
            when (it) { 0 -> date = today; 1 -> date = today.minusDays(1); else -> picking = true }
        }
        if (data == null) { Loading(); return@Screen }
        val (day, track, apps) = data
        val dayEnd = Days.end(date)
        val pts = track.points(day.dayStart, day.end)
        if (pts.size < 2) {
            Card {
                Text("Not enough battery data for this day yet.", style = T.body, color = T.p.text)
                Text("The app notes the battery level every 15 minutes, or every 1% with precise tracking on. Check back in a few hours.", style = T.small, color = T.p.muted)
            }
            return@Screen
        }
        val now = if (day.isToday) pts.last().level else null
        StatRow {
            StatCard(if (now != null) "Battery now" else "End of day", "${pts.last().level}%", null, Modifier.weight(1f))
            StatCard("Lowest", "${pts.minOf { it.level }}%", null, Modifier.weight(1f))
        }
        val accent = T.p.accent
        val charging = T.p.charging
        val line = T.p.text
        val grid = T.p.border
        Card {
            Row(Modifier.fillMaxWidth().height(180.dp)) {
                Column(Modifier.fillMaxHeight().padding(end = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("100%", style = T.tiny, color = T.p.muted)
                    Text("50%", style = T.tiny, color = T.p.muted)
                    Text("0%", style = T.tiny, color = T.p.muted)
                }
                Canvas(Modifier.weight(1f).fillMaxHeight()) {
                    val w = size.width; val h = size.height
                    val span = (dayEnd - day.dayStart).toFloat()
                    fun x(t: Long) = ((t - day.dayStart) / span * w).coerceIn(0f, w)
                    fun y(l: Int) = h - h * l / 100f
                    for (g in listOf(0, 50, 100)) drawLine(grid, Offset(0f, y(g)), Offset(w, y(g)), 1f)
                    for (s in day.sessions) drawRect(accent.copy(alpha = 0.25f), Offset(x(s.start), 0f), Size(maxOf(x(s.end) - x(s.start), 1.5f), h))
                    for ((a, b) in track.chargingSpans(day.dayStart, day.end)) drawRect(charging.copy(alpha = 0.22f), Offset(x(a), 0f), Size(x(b) - x(a), h))
                    val path = Path()
                    pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.time), y(p.level)) else path.lineTo(x(p.time), y(p.level)) }
                    drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            Row(Modifier.padding(start = 34.dp)) { HourAxis() }
            Legend("Level" to T.p.text, "On phone" to T.p.accent, "Charging" to T.p.charging)
        }
        val charges = track.chargingSpans(day.dayStart, day.end)
        StatRow {
            StatCard("Used by apps", Fmt.pct(apps.appsBattery), "Estimated", Modifier.weight(1f), valueColor = T.p.accent)
            StatCard("Idle drain", Fmt.pct(apps.idleBattery), "While away", Modifier.weight(1f), valueColor = T.p.away)
        }
        if (charges.isNotEmpty()) {
            Card {
                Text("Charged", style = T.small, color = T.p.muted)
                charges.forEach { (a, b) ->
                    Text("${Fmt.time(a)} to ${if (b >= System.currentTimeMillis() - 60_000) "now" else Fmt.time(b)}", style = T.body, color = T.p.text)
                }
            }
        }
        val big = apps.apps.filter { it.label != "Lock screen and other" }.maxByOrNull { it.battery }
        if (big != null && big.battery >= 1) {
            Card {
                Text("Biggest drain", style = T.small, color = T.p.muted)
                Text("${big.label}: ${Fmt.pct(big.battery)} in ${Fmt.dur(big.ms)}", style = T.h2, color = T.p.text)
            }
        }
    }
}

