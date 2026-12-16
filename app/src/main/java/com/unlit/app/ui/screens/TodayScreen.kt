package com.unlit.app.ui.screens

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import com.unlit.app.ui.components.Feel
import com.unlit.app.ui.components.HDivider
import com.unlit.app.ui.components.RollingText
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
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
    /** No data before today: Unlit was installed today. */
    val firstDay: Boolean,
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
            firstDay = repo.day(today.minusDays(1)).sessions.isEmpty() && week.isEmpty(),
        )
    }
    // A live clock for the date line, ticking each minute.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - now % 60_000L); now = System.currentTimeMillis() } }

    Screen(actions = {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(34.dp).clip(CircleShape).border(1.dp, T.p.menuBorder, CircleShape))
            IconBtn(UI.Sliders, "Settings", onSettings)
        }
    }) {
        Text("${Fmt.longDate(today).replace(",", "")} · ${Fmt.time(now)}", style = T.rowSub, color = T.p.muted)
        if (data == null) { Loading(); return@Screen }
        val day = data.day

        // One glowing ring: the share of today so far spent on the phone, with a live dot at its end.
        val phoneShare = (day.phoneMs.toFloat() / maxOf(1L, day.elapsedMs)).coerceIn(0f, 1f)
        val sweep by animateFloatAsState(360f * phoneShare, Feel.spec(), label = "ring")
        val accent = T.p.accent
        val light = lerp(accent, Color.White, 0.35f)
        val trackC = T.p.selected
        val tickC = T.p.faint
        val dotBg = T.p.bg
        val dotC = T.p.fg
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(250.dp)) {
                val stroke = 6.dp.toPx()
                val r = size.minDimension / 2 - 18.dp.toPx()
                val c = Offset(size.width / 2, size.height / 2)
                val tl = Offset(c.x - r, c.y - r)
                val box = Size(r * 2, r * 2)
                drawCircle(trackC, r, c, style = Stroke(stroke))
                // Quarter marks just outside the ring.
                for (k in 0 until 4) {
                    val a = Math.toRadians(k * 90.0 - 90.0)
                    val p1 = Offset(c.x + (r + 12.dp.toPx()) * cos(a).toFloat(), c.y + (r + 12.dp.toPx()) * sin(a).toFloat())
                    val p2 = Offset(c.x + (r + 16.dp.toPx()) * cos(a).toFloat(), c.y + (r + 16.dp.toPx()) * sin(a).toFloat())
                    drawLine(tickC, p1, p2, 1.2.dp.toPx())
                }
                if (sweep > 0.5f) {
                    // Soft glow under the arc.
                    drawIntoCanvas { cv ->
                        val glow = Paint().asFrameworkPaint().apply {
                            isAntiAlias = true
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = 10.dp.toPx()
                            strokeCap = android.graphics.Paint.Cap.ROUND
                            color = accent.copy(alpha = 0.45f).toArgb()
                            maskFilter = BlurMaskFilter(7.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                        }
                        cv.nativeCanvas.drawArc(tl.x, tl.y, tl.x + box.width, tl.y + box.height, -90f, sweep, false, glow)
                    }
                    drawArc(
                        Brush.linearGradient(listOf(light, accent), start = tl, end = Offset(tl.x + box.width, tl.y + box.height)),
                        -90f, sweep, false, tl, box, style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                    val end = Math.toRadians((sweep - 90f).toDouble())
                    val endPt = Offset(c.x + r * cos(end).toFloat(), c.y + r * sin(end).toFloat())
                    drawCircle(dotBg, 7.dp.toPx(), endPt)
                    drawCircle(accent, 7.dp.toPx(), endPt, style = Stroke(2.dp.toPx()))
                    drawCircle(dotC, 2.5.dp.toPx(), endPt)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RollingText(Fmt.dur(day.phoneMs), T.hero.copy(fontSize = 40.sp), T.p.fg)
                Text(
                    "ON THE PHONE · ${(phoneShare * 100).roundToInt()}%",
                    style = T.monoSmall.copy(letterSpacing = 0.18.em), color = T.p.accent,
                )
            }
        }

        // Three figures, split by hairlines.
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Figure(Fmt.dur(day.awayMs), "away", Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(T.p.divider))
            Figure(day.pickups.toString(), "pickups", Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(T.p.divider))
            Figure(data.batteryNow?.let { "$it%" } ?: "-", "battery", Modifier.weight(1f))
        }

        // One sentence that says what the day was like.
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            HDivider()
            if (data.firstDay) {
                Text(
                    "Unlit only counts from when you installed it. Your first full day is ready tomorrow morning, together with the first night report.",
                    style = T.body, color = T.p.body,
                )
            } else {
                val longest = day.gaps().maxByOrNull { it.ms }
                if (longest != null) {
                    Text(
                        buildAnnotatedString {
                            append("Your longest break was ")
                            withStyle(SpanStyle(color = T.p.accent)) { append(Fmt.dur(longest.ms)) }
                            append(if (longest.ongoing) ", since ${Fmt.time(longest.start)} and counting." else ", from ${Fmt.time(longest.start)} to ${Fmt.time(longest.end)}.")
                        },
                        style = T.body.copy(fontSize = 16.sp), color = T.p.body,
                    )
                }
            }
        }

        Expander {
            val first = day.sessions.firstOrNull { it.start - day.dayStart >= 4 * 3_600_000L } ?: day.sessions.firstOrNull()
            val longest = day.gaps().maxByOrNull { it.ms }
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
                ValueRow(
                    "Battery used on phone", if (data.hasBattery) Fmt.pct(data.battUsed) else "-",
                    if (data.hasBattery) "Estimated" else "Builds up over the day",
                )
            }
        }

        Section("More") {
            ValueRow("Night report", data.night.freeNight?.let { Fmt.dur(it.ms) } ?: "-", "Phone-free in your last sleep", valueColor = T.p.away, onClick = onNight)
            ValueRow("This week", data.weekAvg?.let { Fmt.dur(it) } ?: "-", "Average on phone a day", onClick = onInsights)
            ValueRow("History", "", "Day by day", onClick = onHistory)
            ValueRow("Battery", data.batteryNow?.let { "$it%" } ?: "-", "Level through the day", onClick = onBattery)
            ValueRow("Timeline", "", "Every pickup and put-down", onClick = onTimeline)
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RollingText(value, T.number.copy(fontSize = 22.sp, fontWeight = FontWeight.Light), T.p.fg)
        Text(label, style = T.rowSub, color = T.p.muted, maxLines = 1)
    }
}
