package com.unlit.app.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.DayStrip
import com.unlit.app.ui.components.HourAxis
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.StatCard
import com.unlit.app.ui.components.StatRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import kotlin.math.abs

@Composable
fun NightScreen(refresh: Int) {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    var morning by remember { mutableStateOf(today) }
    val r = rememberLoad(refresh, morning) { repo.nightWithAverage(morning) }
    val eve = morning.minusDays(1)
    Screen(
        title = "Night report",
        overline = "Night of ${Fmt.range(eve, morning)}",
        action = {
            Row {
                IconButton(onClick = { morning = morning.minusDays(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier night", tint = T.p.text2)
                }
                IconButton(onClick = { if (morning < today) morning = morning.plusDays(1) }, enabled = morning < today) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later night", tint = if (morning < today) T.p.text2 else T.p.border)
                }
            }
        },
    ) {
        if (r == null) { Loading(); return@Screen }
        val free = r.freeNight
        Card {
            Text("Phone-free night", style = T.small, color = T.p.muted)
            Text(free?.let { Fmt.dur(it.ms) } ?: "-", style = T.big, color = T.p.away)
            val avg = r.avgFreeNightMs
            if (free != null && avg != null) {
                val d = free.ms - avg
                Text(
                    if (abs(d) < 10 * 60_000) "About your usual"
                    else "${Fmt.dur(abs(d))} ${if (d > 0) "longer" else "shorter"} than your recent average",
                    style = T.small, color = if (d >= 0) T.p.away else T.p.text2,
                )
            }
            // 22:00 to 08:00
            val a = Days.at(eve, 22); val b = Days.at(morning, 8)
            DayStrip(r.sessions, a, b, minOf(System.currentTimeMillis(), b))
            HourAxis(listOf("22:00", "00:00", "02:00", "04:00", "06:00", "08:00"))
        }
        StatRow {
            StatCard("Last put-down", free?.let { Fmt.time(it.start) } ?: "-", null, Modifier.weight(1f))
            StatCard("Night pickups", r.nightPickups.toString(), "00:00 to 06:00", Modifier.weight(1f))
            StatCard("First pick-up", free?.let { if (it.ongoing) "-" else Fmt.time(it.end) } ?: "-", null, Modifier.weight(1f))
        }
        if (r.lateMs > 60_000) {
            Card {
                Text("Before bed", style = T.small, color = T.p.muted)
                Text("${Fmt.dur(r.lateMs)} on phone after 23:00", style = T.h2, color = T.p.accent)
                r.lateTopApp?.let { Text("Mostly $it.", style = T.small, color = T.p.text2) }
            }
        }
        Text("A phone-free night is the longest stretch you didn't touch the phone between 21:00 and 11:00.", style = T.tiny, color = T.p.muted)
    }
}
