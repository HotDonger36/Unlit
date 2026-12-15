package com.unlit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.WeeklyInsight
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.ShareBar
import com.unlit.app.ui.components.StatCard
import com.unlit.app.ui.components.StatRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(refresh: Int) {
    val repo = TrackerApp.instance.repo
    val w = rememberLoad(refresh) { repo.weekly() }
    Screen(
        title = "Insights",
        overline = w?.let { "Week of ${Fmt.range(Days.of(it.from), Days.of(it.to))}" } ?: "This week",
    ) {
        if (w == null) { Loading(); return@Screen }
        if (w.totalPickups == 0) {
            Card {
                Text("Your first weekly insight arrives after a full day of data.", style = T.body, color = T.p.text)
            }
            return@Screen
        }
        Card {
            Text("Your week in plain words", style = T.h2, color = T.p.text)
            plainWords(w).forEach { Text(it, style = T.body, color = T.p.text2) }
        }
        if (w.firstApps.isNotEmpty()) {
            Card {
                Text("First app after pick-up", style = T.h2, color = T.p.text)
                Text("Out of ${w.totalPickups} pickups this week", style = T.small, color = T.p.muted)
                w.firstApps.forEachIndexed { i, f ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                        Text("${i + 1}", style = T.label, color = T.p.muted, modifier = Modifier.width(16.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(f.label, style = T.label, color = T.p.text)
                            ShareBar(f.share.toFloat(), if (i == 0) T.p.accent else T.p.text2)
                        }
                        Text("${(f.share * 100).roundToInt()}%", style = T.label, color = T.p.text2)
                    }
                }
                val top = w.firstApps.firstOrNull()
                val q = w.quickReturnShare
                if (top != null && top.label != "Other" && q != null) {
                    Text(
                        "${top.label} pulls you back most. ${(q * 10).roundToInt()} of 10 of those pickups last under 2 min.",
                        style = T.small, color = T.p.text2,
                    )
                }
            }
        }
        StatRow {
            val prev = w.prevPickupsPerDay
            val d = prev?.let { (it - w.pickupsPerDay).roundToInt() }
            StatCard(
                "Pickups a day", w.pickupsPerDay.roundToInt().toString(),
                when {
                    d == null -> null
                    d > 0 -> "$d fewer"
                    d < 0 -> "${abs(d)} more"
                    else -> "Same as last week"
                },
                Modifier.weight(1f),
            )
            StatCard("Phone-free nights", w.avgFreeNightMs?.let { Fmt.dur(it) } ?: "-", "Average", Modifier.weight(1f), valueColor = T.p.away)
        }
    }
}

private fun plainWords(w: WeeklyInsight): List<String> {
    val out = ArrayList<String>()
    val prev = w.prevAvgPhoneMs
    if (prev != null) {
        val d = w.avgPhoneMs - prev
        out.add(
            if (abs(d) < 5 * 60_000) "You spent about the same time on your phone as last week, ${Fmt.dur(w.avgPhoneMs)} a day."
            else "You spent ${Fmt.dur(abs(d))} a day ${if (d < 0) "less" else "more"} on your phone than last week (${Fmt.dur(w.avgPhoneMs)} a day)."
        )
    } else {
        out.add("You spent ${Fmt.dur(w.avgPhoneMs)} a day on your phone.")
    }
    w.heaviestDay?.let {
        val late = if (w.heaviestLateShare >= 0.35) ", mostly late at night" else ""
        out.add("${Fmt.weekdayLong(Days.of(it))} was your heaviest day$late.")
    }
    w.chargeTip?.let { out.add(it) }
    return out
}
