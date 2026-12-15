package com.unlit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.Repository
import com.unlit.app.tracking.BatterySampler
import com.unlit.app.ui.components.AppIcon
import com.unlit.app.ui.components.Card
import com.unlit.app.ui.components.Chips
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.SectionTitle
import com.unlit.app.ui.components.ShareBar
import com.unlit.app.ui.components.StatCard
import com.unlit.app.ui.components.StatRow
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import java.time.LocalDate

@Composable
fun AppsScreen(refresh: Int, onBattery: () -> Unit) {
    val app = TrackerApp.instance
    val repo = app.repo
    val today = Days.today()
    var mode by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    var picking by remember { mutableStateOf(false) }
    val (from, to) = when (mode) {
        0 -> today to today
        1 -> today.minusDays(6) to today
        2 -> today.minusDays(29) to today
        else -> custom ?: (today to today)
    }
    val data = rememberLoad(refresh, from, to) {
        val unplug = repo.battery(Days.start(today.minusDays(2)), System.currentTimeMillis()).lastUnplug(System.currentTimeMillis())
        Triple(repo.apps(from, to), BatterySampler.read(app), unplug)
    }
    if (picking) RangePickerDialog(onDismiss = { picking = false }, onPick = { a, b -> custom = a to b; mode = 3; picking = false })

    val days = to.toEpochDay() - from.toEpochDay() + 1
    val overline = when (mode) {
        0 -> "Today"
        else -> Fmt.range(from, to)
    }
    Screen(title = "Apps", overline = data?.let { "$overline, ${Fmt.dur(it.first.phoneMs)} on phone" } ?: overline) {
        Chips(listOf("Today", "7 days", "30 days", "Custom"), mode) { if (it == 3) picking = true else mode = it }
        if (data == null) { Loading(); return@Screen }
        val (sum, now, unplug) = data
        StatRow {
            StatCard(
                "Battery used by apps", Fmt.pct(sum.appsBattery),
                if (days > 1) "Estimated · ${Fmt.pct(sum.appsBattery / days)} a day" else "Estimated",
                Modifier.weight(1f), valueColor = T.p.accent,
            )
            StatCard(
                "Battery now", now?.let { "${it.level}%" } ?: "-",
                when {
                    now?.charging == true -> "Charging"
                    unplug != null -> "Off charger ${Fmt.time(unplug)}"
                    else -> null
                },
                Modifier.weight(1f),
            )
        }
        SectionTitle("Most used", "Battery chart", onBattery)
        Card {
            if (sum.apps.isEmpty()) Text("No app use recorded yet.", style = T.small, color = T.p.muted)
            val top = sum.apps.firstOrNull()?.ms ?: 1L
            val shown = sum.apps.take(12)
            val rest = sum.apps.drop(12)
            shown.forEach { a ->
                AppRow(if (a.pkg == Repository.OTHER) null else a.pkg, a.label, a.ms, a.battery, a.ms.toFloat() / top)
            }
            if (rest.isNotEmpty()) {
                AppRow(null, "Other (${rest.size} apps)", rest.sumOf { it.ms }, rest.sumOf { it.battery }, rest.sumOf { it.ms }.toFloat() / top)
            }
        }
        Text(
            "Android doesn't share real battery use per app with other apps, so it's estimated from how much the charge dropped while each app was open. " +
                "Turn on precise battery tracking in Settings for sharper numbers.",
            style = T.tiny, color = T.p.muted,
        )
    }
}

@Composable
private fun AppRow(pkg: String?, label: String, ms: Long, battery: Double, share: Float) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        AppIcon(pkg, label)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(label, style = T.label, color = T.p.text, modifier = Modifier.weight(1f), maxLines = 1)
                Text(Fmt.dur(ms), style = T.label, color = T.p.text2)
            }
            ShareBar(share, T.p.accent)
            Text("${Fmt.pct(battery)} battery", style = T.tiny, color = T.p.muted)
        }
    }
}
