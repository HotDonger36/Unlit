package com.unlit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.DayStrip
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.IconBtn
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.ValueRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import com.unlit.app.ui.theme.UI
import kotlin.math.abs

@Composable
fun NightScreen(refresh: Int, onBack: () -> Unit) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var morning by remember { mutableStateOf(today) }
    val r = rememberLoad(refresh, morning) { repo.nightWithAverage(morning) }
    val eve = morning.minusDays(1)
    Screen(
        title = "Night report",
        onBack = onBack,
        actions = {
            IconBtn(UI.Left, "Earlier night", { morning = morning.minusDays(1) })
            IconBtn(UI.Right, "Later night", { if (morning < today) morning = morning.plusDays(1) }, enabled = morning < today)
        },
    ) {
        Text(r?.sleep?.let { "Sleep of ${Fmt.range(eve, morning)}, ${Fmt.time(it.start)} to ${if (it.ongoing) "now" else Fmt.time(it.end)}" } ?: "Sleep ending ${Fmt.longDate(morning)}", style = T.mono, color = T.p.muted)
        if (r == null) { Loading(); return@Screen }
        val free = r.freeNight
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(free?.let { Fmt.dur(it.ms) } ?: "-", style = T.hero, color = T.p.away)
            Text("without touching your phone, longest stretch", style = T.row, color = T.p.muted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val a = r.windowStart; val b = maxOf(r.windowEnd, a + 3_600_000L)
            DayStrip(r.sessions, a, b, minOf(System.currentTimeMillis(), b))
            HourAxis((0..4).map { Fmt.time(a + (b - a) * it / 4) })
        }
        Metrics(
            Triple(r.sleep?.let { Fmt.time(it.start) } ?: "-", "put down", null),
            Triple(r.sleep?.let { if (it.ongoing) "-" else Fmt.time(it.end) } ?: "-", "picked up", null),
            Triple(r.nightPickups.toString(), "pickups in between", null),
        )
        Expander {
            Column {
                val avg = r.avgFreeNightMs
                if (free != null && avg != null) {
                    val d = free.ms - avg
                    ValueRow(
                        "Compared with your week", (if (d >= 0) "+" else "-") + Fmt.dur(abs(d)),
                        "Your recent average is ${Fmt.dur(avg)}",
                        valueColor = if (d >= 0) T.p.away else T.p.muted,
                    )
                }
                ValueRow(
                    "On phone before sleep", Fmt.dur(r.lateMs),
                    r.lateTopApp?.let { "Mostly $it" } ?: "In the 2 hours before you put it down",
                )
                ValueRow("Pickups in between", r.nightPickups.toString(), "Quick checks while you slept")
            }
            Note(if (TrackerApp.instance.prefs.sleepAuto) "Unlit finds your sleep from your phone, not the clock: the longest stretch of 3 hours or more it lay untouched, any time of day. Quick checks under 5 minutes stay part of the same sleep. You can set your own sleep hours in Settings." else "Using the sleep hours you set in Settings. The longest stretch is the longest time inside them you didn't touch the phone.")
        }
    }
}
