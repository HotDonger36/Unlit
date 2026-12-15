package com.unlit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.DayStrip
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Legend
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.StatCard
import com.unlit.app.ui.components.StatRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import kotlin.math.abs
import kotlin.math.roundToInt

private class TodayData(
    val day: com.unlit.app.data.DayData,
    val usual: Double?,
    val firstApp: String?,
    val battUsed: Double,
    val hasBattery: Boolean,
)

@Composable
fun TodayScreen(refresh: Int, onSettings: () -> Unit, onTimeline: () -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    val data = rememberLoad(refresh, today) {
        val day = repo.day(today)
        val track = repo.battery(day.dayStart, day.end)
        val first = day.sessions.firstOrNull { it.start - day.dayStart >= 4 * 3_600_000L } ?: day.sessions.firstOrNull()
        TodayData(
            day = day,
            usual = repo.usualPickupsByNow(),
            firstApp = first?.let { repo.firstApp(it) }?.let { repo.reader.label(it) },
            battUsed = day.sessions.sumOf { track.drop(it.start, it.end) },
            hasBattery = !track.isEmpty,
        )
    }
    Screen(
        title = "Today",
        overline = Fmt.longDate(today),
        action = {
            IconButton(onClick = onSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = T.p.text2)
            }
        },
    ) {
        if (data == null) { Loading(); return@Screen }
        val day = data.day

        // Ring: share of the day so far spent away.
        Card(onClick = onTimeline) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                AwayRing(day.awayMs.toFloat() / maxOf(1L, day.elapsedMs))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Away from phone", style = T.small, color = T.p.muted)
                    Text(Fmt.dur(day.awayMs), style = T.big, color = T.p.away)
                    Text("of ${Fmt.dur(day.elapsedMs)} so far", style = T.small, color = T.p.text2)
                }
            }
            DayStrip(day.sessions, day.dayStart, Days.end(today), day.end)
            HourAxis(listOf("00", "06", "12", "18", "24"))
            Legend("Away" to T.p.away, "On phone" to T.p.accent)
        }

        val first = day.sessions.firstOrNull { it.start - day.dayStart >= 4 * 3_600_000L } ?: day.sessions.firstOrNull()
        val longest = day.gaps().maxByOrNull { it.ms }
        StatRow {
            val usual = data.usual
            val diff = if (usual != null) (usual - day.pickups).roundToInt() else 0
            StatCard(
                "Pickups", day.pickups.toString(),
                when {
                    usual == null -> "Learning your usual"
                    diff > 0 -> "$diff fewer than usual"
                    diff < 0 -> "${abs(diff)} more than usual"
                    else -> "About as usual"
                },
                Modifier.weight(1f),
            )
            StatCard(
                "Longest away", longest?.let { Fmt.dur(it.ms) } ?: "-",
                longest?.let { Fmt.time(it.start) + " to " + if (it.ongoing) "now" else Fmt.time(it.end) },
                Modifier.weight(1f),
            )
        }
        StatRow {
            StatCard(
                "First pickup", first?.let { Fmt.time(it.start) } ?: "-",
                data.firstApp?.let { "Opened $it" }, Modifier.weight(1f),
            )
            StatCard(
                "On phone", Fmt.dur(day.phoneMs),
                if (data.hasBattery) "Battery used ${Fmt.pct(data.battUsed)}" else "Battery data builds up over the day",
                Modifier.weight(1f), valueColor = T.p.accent,
            )
        }

        // How long you were away before picking the phone up just now.
        val gaps = day.gaps().filter { !it.ongoing }
        val lastGap = gaps.lastOrNull()
        if (lastGap != null && day.sessions.lastOrNull()?.ongoing == true) {
            Card {
                Text("Away for ${Fmt.dur(lastGap.ms)}", style = T.h2, color = T.p.away)
                Text(
                    "Put down at ${Fmt.time(lastGap.start)}, picked up at ${Fmt.time(lastGap.end)}.",
                    style = T.small, color = T.p.text2,
                )
            }
        }
    }
}

@Composable
private fun AwayRing(share: Float) {
    val away = T.p.away
    val on = T.p.accent
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(92.dp)) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val sz = Size(size.width - stroke, size.height - stroke)
            drawArc(on, -90f, 360f, false, Offset(inset, inset), sz, style = Stroke(stroke))
            drawArc(away, -90f, 360f * share.coerceIn(0f, 1f), false, Offset(inset, inset), sz, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text("${(share * 100).roundToInt()}%", style = T.h2, color = T.p.text)
    }
}
