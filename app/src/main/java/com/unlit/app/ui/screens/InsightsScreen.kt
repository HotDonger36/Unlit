package com.unlit.app.ui.screens

import com.unlit.app.ui.components.Segmented
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.unlit.app.data.Sharing
import com.unlit.app.ui.components.WideButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.WeeklyInsight
import com.unlit.app.ui.components.Expander
import com.unlit.app.ui.components.ListRow
import com.unlit.app.ui.components.Loading
import com.unlit.app.ui.components.Metrics
import com.unlit.app.ui.components.Note
import com.unlit.app.ui.components.Screen
import com.unlit.app.ui.components.Section
import com.unlit.app.ui.components.rememberLoad
import com.unlit.app.ui.theme.T
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(refresh: Int, onBack: () -> Unit) {
    val repo = TrackerApp.instance.repo
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val span: Int? = when (mode) { 0 -> 7; 1 -> 30; else -> null }
    val w = rememberLoad(refresh, mode) { repo.weekly(span) }
    Screen(title = "This week", onBack = onBack) {
        Segmented(listOf(0 to "7 days", 1 to "30 days", 2 to "All time"), mode) { mode = it }
        if (w == null) { Loading(); return@Screen }
        Text(
            when (span) { 7 -> "Your last 7 days, ready to share"; null -> "Every day Unlit has seen, ready to share"; else -> "Your last $span days, ready to share" },
            style = T.rowSub, color = T.p.muted,
        )
        if (w.totalPickups == 0) {
            Text("Your first weekly summary arrives after a full day of data.", style = T.row, color = T.p.fg)
            return@Screen
        }
        // The weekly card: drawn into a layer so it can be shared or saved as a picture.
        val layer = rememberGraphicsLayer()
        val scope = rememberCoroutineScope()
        val ctx = LocalContext.current
        Box(
            Modifier.fillMaxWidth().drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
        ) { WeekCard(w) }
        val name = "unlit-week-${Days.of(w.to)}.png"
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                WideButton("Share image", {
                    scope.launch {
                        val bmp = layer.toImageBitmap().asAndroidBitmap()
                        val f = withContext(Dispatchers.IO) { Sharing.writePng(ctx, bmp, name) }
                        Sharing.shareFile(ctx, f, "image/png", "Share your week")
                    }
                }, filled = true)
            }
            Box(Modifier.weight(1f)) {
                WideButton("Save", {
                    scope.launch {
                        val bmp = layer.toImageBitmap().asAndroidBitmap()
                        val ok = withContext(Dispatchers.IO) { Sharing.savePng(ctx, bmp, name) }
                        Toast.makeText(ctx, if (ok) "Saved to Pictures/Unlit" else "Use Share image to save it on this Android version", Toast.LENGTH_SHORT).show()
                    }
                })
            }
        }

        Expander {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                plainWords(w).forEach { Text(it, style = T.body, color = T.p.body) }
            }
            val prev = w.prevPickupsPerDay
            val d = prev?.let { (it - w.pickupsPerDay).roundToInt() }
            Metrics(
                Triple(Fmt.dur(w.avgPhoneMs), "on phone a day", null),
                Triple(w.pickupsPerDay.roundToInt().toString(), when {
                    d == null -> "pickups a day"
                    d > 0 -> "pickups a day, $d fewer"
                    d < 0 -> "pickups a day, ${abs(d)} more"
                    else -> "pickups a day"
                }, null),
                Triple(w.avgFreeNightMs?.let { Fmt.dur(it) } ?: "-", "phone-free nights", T.p.away),
            )
        }
        if (w.firstApps.isNotEmpty()) {
            Expander("First app after a pickup") {
                Section(if (w.span == 7) "Out of ${w.firstAppPickups} pickups" else "Out of ${w.firstAppPickups} pickups in the last 7 days") {
                    w.firstApps.forEachIndexed { i, f ->
                        ListRow("${i + 1}", f.label, null, "${(f.share * 100).roundToInt()}%", bar = f.share.toFloat())
                    }
                }
                val top = w.firstApps.firstOrNull()
                val q = w.quickReturnShare
                if (top != null && top.label != "Other" && q != null) {
                    Note("${top.label} pulls you back most. ${(q * 10).roundToInt()} of 10 of those pickups last under 2 min.")
                }
            }
        }
    }
}

private fun plainWords(w: WeeklyInsight): List<String> {
    val out = ArrayList<String>()
    val prev = w.prevAvgPhoneMs
    if (prev != null) {
        val d = w.avgPhoneMs - prev
        out.add(
            if (abs(d) < 5 * 60_000) "You spent about as long on your phone as last week, ${Fmt.dur(w.avgPhoneMs)} a day."
            else "You spent ${Fmt.dur(abs(d))} a day ${if (d < 0) "less" else "more"} on your phone than last week."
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

/** The shareable summary of the week, styled like a card you'd post. */
@Composable
private fun WeekCard(w: WeeklyInsight) {
    val accent = T.p.accent
    val deep = lerp(accent, Color.Black, 0.82f)
    val border = lerp(accent, Color.Black, 0.78f)
    val barC = lerp(accent, Color.Black, 0.72f)
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.radialGradient(listOf(deep, Color(0xFF0B0A10), Color.Black), center = Offset(120f, 0f), radius = 1100f))
            .border(1.dp, border, shape)
            .padding(horizontal = 22.dp, vertical = 26.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("UNLIT", style = T.logo.copy(fontSize = 12.sp), color = Color(0xFFCFCFCF), modifier = Modifier.weight(1f))
            Text("${Fmt.shortDate(Days.of(w.from))} to ${Fmt.shortDate(Days.of(w.to))}".uppercase(), style = T.monoSmall, color = Color(0xFF8A8A8A))
        }
        Spacer(Modifier.height(26.dp))
        Text(when (w.span) { 7 -> "This week you were away"; null -> "Since you started, you were away"; else -> "In ${w.span} days you were away" }, style = T.row, color = Color(0xFF8A8A8A))
        Text(Fmt.dur(w.totalAwayMs), style = T.hero.copy(fontSize = 50.sp), color = Color(0xFFEDEDED))
        val prev = w.prevTotalAwayMs
        if (prev != null) {
            val d = w.totalAwayMs - prev
            Text("${Fmt.dur(abs(d))} ${if (d >= 0) "more" else "less"} than ${if (w.span == 7) "last week" else "the ${w.span} days before"}", style = T.row, color = accent)
        }
        Spacer(Modifier.height(26.dp))
        // Up to 30 bars: longer spans are grouped, each bar the average day of its group.
        val bars = bucket(w.awayByDay, 30)
        val max = (bars.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
        val daily = bars.size <= 7
        Row(Modifier.fillMaxWidth().height(170.dp), horizontalArrangement = Arrangement.spacedBy(if (daily) 8.dp else 3.dp)) {
            bars.forEachIndexed { i, (day, ms) ->
                val last = i == bars.lastIndex
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight((ms.toFloat() / max).coerceIn(0.04f, 1f)).clip(RoundedCornerShape(6.dp))
                                .background(if (last) Brush.verticalGradient(listOf(lerp(accent, Color.White, 0.35f), accent)) else Brush.verticalGradient(listOf(barC, barC)))
                        )
                    }
                    if (daily) Text(Fmt.weekday(Days.of(day)).take(1), style = T.monoSmall, color = Color(0xFF5A5A5A))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(border))
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.dur(w.longestBreakMs), style = T.number.copy(fontSize = 22.sp, fontWeight = FontWeight.Light), color = Color(0xFFEDEDED))
                Text("longest break", style = T.rowSub, color = Color(0xFF8A8A8A))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(w.calmestDay?.let { if (w.span == 7) Fmt.weekday(Days.of(it)) else Fmt.shortDate(Days.of(it)) } ?: "-", style = T.number.copy(fontSize = 22.sp, fontWeight = FontWeight.Light), color = Color(0xFFEDEDED))
                Text("calmest day", style = T.rowSub, color = Color(0xFF8A8A8A))
            }
        }
    }
}

/** Groups days into at most [n] bars, each the average of its days. */
private fun bucket(days: List<Pair<Long, Long>>, n: Int): List<Pair<Long, Long>> {
    if (days.size <= n) return days
    val size = (days.size + n - 1) / n
    return days.chunked(size).map { c -> c.last().first to c.sumOf { it.second } / c.size }
}
