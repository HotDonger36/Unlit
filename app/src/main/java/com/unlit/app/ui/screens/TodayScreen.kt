package com.unlit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import com.unlit.app.TrackerApp
import com.unlit.app.data.DayData
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.NightReport
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.IconBtn
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import com.unlit.app.ui.theme.UI
import kotlin.math.abs
import kotlin.math.roundToInt

private class TodayData(
    val day: DayData,
    val usual: Double?,
    val firstApp: String?,
    val battUsed: Double,
    val hasBattery: Boolean,
    val batteryNow: Int?,
    val night: NightReport,
    val weekAvg: Long?,
)

@Composable
fun TodayScreen(
    refresh: Int,
    onSettings: () -> Unit,
    onTimeline: () -> Unit,
    onNight: () -> Unit,
    onInsights: () -> Unit,
    onHistory: () -> Unit,
    onBattery: () -> Unit,
) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    val data = rememberLoad(refresh, today) {
        val day = repo.day(today)
        val track = repo.battery(day.dayStart, day.end)
        val first = day.sessions.firstOrNull { it.start - day.dayStart >= 4 * 3_600_000L } ?: day.sessions.firstOrNull()
        val week = repo.days(today.minusDays(7), today.minusDays(1)).filter { it.sessions.isNotEmpty() }
        TodayData(
            day = day,
            usual = repo.usualPickupsByNow(),
            firstApp = first?.let { repo.firstApp(it) }?.let { repo.reader.label(it) },
            battUsed = day.sessions.sumOf { track.drop(it.start, it.end) },
            hasBattery = !track.isEmpty,
            batteryNow = repo.db.lastBattery()?.level,
            night = repo.night(today),
            weekAvg = if (week.isEmpty()) null else week.sumOf { it.phoneMs } / week.size,
        )
    }
    Screen(actions = { IconBtn(UI.Sliders, "Settings", onSettings) }) {
        Text(Fmt.longDate(today), style = T.mono, color = T.p.muted)
        if (data == null) { Loading(); return@Screen }
        val day = data.day

        // One ring: the share of today so far spent away from the phone.
        val awayShare = (day.awayMs.toFloat() / maxOf(1L, day.elapsedMs)).coerceIn(0f, 1f)
        val track = T.p.track
        val arc = T.p.away
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(220.dp)) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2
                val box = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
                if (awayShare > 0f) drawArc(arc, -90f, 360f * awayShare, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${(awayShare * 100).roundToInt()}%",
                    style = T.mono.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
                    color = T.p.away,
                )
                Text("of today away", style = T.rowSub, color = T.p.muted)
            }
        }
        Metrics(
            Triple(Fmt.dur(day.awayMs), "away", T.p.away),
            Triple(Fmt.dur(day.phoneMs), "on the phone", null),
            Triple(day.pickups.toString(), "pickups", null),
        )

        Expander {
            val first = day.sessions.firstOrNull { it.start - day.dayStart >= 4 * 3_600_000L } ?: day.sessions.firstOrNull()
            val longest = day.gaps().maxByOrNull { it.ms }
            val lastGap = day.gaps().lastOrNull { !it.ongoing }
            Column {
                val usual = data.usual
                val diff = if (usual != null) (usual - day.pickups).roundToInt() else null
                ValueRow(
                    "Pickups", day.pickups.toString(),
                    when {
                        diff == null -> "Learning what's usual for you"
                        diff > 0 -> "$diff fewer than usual by now"
                        diff < 0 -> "${abs(diff)} more than usual by now"
                        else -> "About usual for this time"
                    },
                )
                ValueRow(
                    "Longest away", longest?.let { Fmt.dur(it.ms) } ?: "-",
                    longest?.let { Fmt.time(it.start) + " to " + if (it.ongoing) "now" else Fmt.time(it.end) },
                )
                ValueRow("First pickup", first?.let { Fmt.time(it.start) } ?: "-", data.firstApp?.let { "Opened $it" })
                if (lastGap != null && day.sessions.lastOrNull()?.ongoing == true) {
                    ValueRow("Before this pickup", Fmt.dur(lastGap.ms), "Away from ${Fmt.time(lastGap.start)} to ${Fmt.time(lastGap.end)}")
                }
                ValueRow(
                    "Battery used on phone", if (data.hasBattery) Fmt.pct(data.battUsed) else "-",
                    if (data.hasBattery) "Estimated" else "Builds up over the day",
                )
            }
        }

        Section("More") {
            ValueRow("Night report", data.night.freeNight?.let { Fmt.dur(it.ms) } ?: "-", "Phone-free last night", valueColor = T.p.away, onClick = onNight)
            ValueRow("This week", data.weekAvg?.let { Fmt.dur(it) } ?: "-", "Average on phone a day", onClick = onInsights)
            ValueRow("History", "", "Day by day", onClick = onHistory)
            ValueRow("Battery", data.batteryNow?.let { "$it%" } ?: "-", "Level through the day", onClick = onBattery)
            ValueRow("Timeline", "", "Every pickup and put-down", onClick = onTimeline)
        }
    }
}
