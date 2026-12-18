package com.unlit.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.unlit.app.MainActivity
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Fmt
import com.unlit.app.data.Repository
import com.unlit.app.net.Friend
import com.unlit.app.net.Leaderboard
import com.unlit.app.ui.theme.swatch
import kotlinx.coroutines.withTimeoutOrNull

// Home screen widgets, in Unlit's look: black, thin type, one accent colour.

private val BG = Color(0xFF000000)
private val FG = Color(0xFFEDEDED)
private val MUTED = Color(0xFF8A8A8A)
private val FAINT = Color(0xFF5A5A5A)
private val TRACK = Color(0xFF1C1C1C)
private val DIVIDER = Color(0xFF1E1E1E)

private class TodayNumbers(
    val phoneMs: Long,
    val awayMs: Long,
    val elapsedMs: Long,
    val pickups: Int,
    val apps: List<Pair<String, Long>>,
)

private fun accent(): Color = swatch(TrackerApp.instance.prefs.accent).dark

private fun loadToday(withApps: Boolean): TodayNumbers {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    val day = repo.day(today)
    val apps = if (withApps) repo.apps(today, today).apps.filter { it.pkg != Repository.OTHER }.take(3).map { it.label to it.ms } else emptyList()
    return TodayNumbers(day.phoneMs, day.awayMs, day.elapsedMs, day.pickups, apps)
}

private fun open(context: Context, route: String) =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .putExtra("open", route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )

private fun mono(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = ColorProvider(color), fontSize = size.sp, fontFamily = FontFamily.Monospace, fontWeight = weight)

private fun sans(size: Int, color: Color) = TextStyle(color = ColorProvider(color), fontSize = size.sp)

@Composable
private fun Card(modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxSize().background(BG).cornerRadius(24.dp).padding(16.dp),
        content = content,
    )
}

@Composable
private fun Header(right: String) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("U N L I T", style = mono(10, FAINT), modifier = GlanceModifier.defaultWeight())
        Text(right, style = mono(11, FAINT))
    }
}

/** The premium ring drawn as a picture (widgets can't draw arcs): soft glow, gradient arc, live dot at its end. */
private fun ringBitmap(share: Float, color: Color): Bitmap {
    val px = 360
    val stroke = 16f
    val pad = 30f
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val box = RectF(pad, pad, px - pad, px - pad)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke }
    p.color = Color(0xFF1A1A1A).toArgb()
    c.drawArc(box, 0f, 360f, false, p)
    val sweep = 360f * share.coerceIn(0f, 1f)
    if (sweep > 0.5f) {
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke * 1.7f; strokeCap = Paint.Cap.ROUND
            this.color = color.copy(alpha = 0.45f).toArgb()
            maskFilter = android.graphics.BlurMaskFilter(12f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        c.drawArc(box, -90f, sweep, false, glow)
        val light = androidx.compose.ui.graphics.lerp(color, Color.White, 0.35f)
        p.shader = android.graphics.LinearGradient(box.left, box.top, box.right, box.bottom, light.toArgb(), color.toArgb(), android.graphics.Shader.TileMode.CLAMP)
        p.strokeCap = Paint.Cap.ROUND
        c.drawArc(box, -90f, sweep, false, p)
        val a = Math.toRadians((sweep - 90f).toDouble())
        val r = box.width() / 2
        val x = box.centerX() + r * Math.cos(a).toFloat()
        val y = box.centerY() + r * Math.sin(a).toFloat()
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        dot.color = BG.toArgb(); c.drawCircle(x, y, 15f, dot)
        dot.style = Paint.Style.STROKE; dot.strokeWidth = 5f; dot.color = color.toArgb(); c.drawCircle(x, y, 15f, dot)
        dot.style = Paint.Style.FILL; dot.color = Color.White.toArgb(); c.drawCircle(x, y, 5.5f, dot)
    }
    return bmp
}

// ---------- 0 · Phone time (1×1) ----------

class OneWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = false)
        val a = accent()
        provideContent {
            Box(
                GlanceModifier.fillMaxSize().background(BG).cornerRadius(20.dp).clickable(open(context, "today")),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(compact(n.phoneMs), style = mono(16, FG), maxLines = 1)
                    Spacer(GlanceModifier.height(5.dp))
                    Box(GlanceModifier.width(24.dp).height(2.dp).cornerRadius(1.dp).background(a)) {}
                    Spacer(GlanceModifier.height(4.dp))
                    Text("on phone", style = sans(9, MUTED), maxLines = 1)
                }
            }
        }
    }
}

class OneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OneWidget()
}

// ---------- 1 · Ring (2×2): share of today on the phone ----------

class RingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = false)
        val a = accent()
        val share = n.phoneMs.toFloat() / maxOf(1L, n.elapsedMs)
        val ring = ringBitmap(share, a)
        provideContent {
            Card(GlanceModifier.clickable(open(context, "today"))) {
                Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(ring), contentDescription = null, modifier = GlanceModifier.size(140.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(compact(n.phoneMs), style = mono(18, FG, FontWeight.Normal))
                        Text("ON PHONE · ${(share * 100).toInt()}%", style = mono(8, a))
                    }
                }
            }
        }
    }
}

class RingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RingWidget()
}

// ---------- 2 · Today (4×2): away, on phone, pickups ----------

class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = false)
        val a = accent()
        val awayShare = n.awayMs.toFloat() / maxOf(1L, n.elapsedMs)
        val time = Fmt.time(System.currentTimeMillis())
        provideContent {
            Card(GlanceModifier.clickable(open(context, "today"))) {
                Column(GlanceModifier.fillMaxSize()) {
                    Header(time)
                    Spacer(GlanceModifier.defaultWeight())
                    Row(GlanceModifier.fillMaxWidth()) {
                        Figure(compact(n.awayMs), "away", a, GlanceModifier.defaultWeight())
                        Figure(compact(n.phoneMs), "on phone", FG, GlanceModifier.defaultWeight())
                        Figure(n.pickups.toString(), "pickups", FG, GlanceModifier.defaultWeight())
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    LinearProgressIndicator(
                        progress = awayShare.coerceIn(0f, 1f),
                        modifier = GlanceModifier.fillMaxWidth().height(5.dp),
                        color = ColorProvider(a),
                        backgroundColor = ColorProvider(TRACK),
                    )
                }
            }
        }
    }
}

/** Tight hours and minutes for narrow widget columns: "12h 54", "48m". */
private fun compact(ms: Long): String {
    val min = ms / 60_000
    return if (min < 60) "${min}m" else "${min / 60}h\u2009%02d".format(min % 60)
}

@Composable
private fun Figure(value: String, label: String, color: Color, modifier: GlanceModifier) {
    Column(modifier) {
        Text(value, style = mono(17, color), maxLines = 1)
        Text(label, style = sans(12, MUTED), maxLines = 1)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

// ---------- 6 · Top 3 apps (4×2) ----------

class TopAppsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = true)
        val top = n.apps.firstOrNull()?.second ?: 1L
        provideContent {
            Card(GlanceModifier.clickable(open(context, "apps"))) {
                Column(GlanceModifier.fillMaxSize()) {
                    Header("${compact(n.phoneMs)} today")
                    if (n.apps.isEmpty()) {
                        Spacer(GlanceModifier.height(14.dp))
                        Text("No app use yet today", style = sans(13, MUTED))
                    }
                    n.apps.forEach { (label, ms) ->
                        Spacer(GlanceModifier.height(9.dp))
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text(label, style = sans(13, FG), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                            Text(Fmt.dur(ms), style = mono(13, FG))
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = (ms.toFloat() / top).coerceIn(0f, 1f),
                            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                            color = ColorProvider(MUTED),
                            backgroundColor = ColorProvider(TRACK),
                        )
                    }
                }
            }
        }
    }
}

class TopAppsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TopAppsWidget()
}

// ---------- 10 · Friends leaderboard (4×2) ----------

class FriendsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = TrackerApp.instance
        val joined = app.prefs.leaderboardJoined && Leaderboard.configured
        val friends: List<Friend>? = if (!joined) null else withTimeoutOrNull(15_000) {
            runCatching { Leaderboard.load(app, Days.today()) }.getOrNull()
        }
        val a = accent()
        provideContent {
            Card(GlanceModifier.clickable(open(context, if (joined) "leaderboard" else "settings"))) {
                Column(GlanceModifier.fillMaxSize()) {
                    Header("FRIENDS TODAY")
                    Spacer(GlanceModifier.height(6.dp))
                    when {
                        !joined -> Text("Join a group in Unlit to see friends here", style = sans(13, MUTED))
                        friends == null -> Text("Couldn't reach the leaderboard", style = sans(13, MUTED))
                        friends.isEmpty() -> Text("No one has shared today yet", style = sans(13, MUTED))
                        else -> friends.take(3).forEachIndexed { i, f ->
                            Row(GlanceModifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", style = mono(12, FAINT), modifier = GlanceModifier.width(18.dp))
                                Text(if (f.isMe) "You" else f.nickname, style = sans(14, if (f.isMe) a else FG), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                                Text(Fmt.dur(f.avgMinutes * 60_000L), style = mono(13, FG))
                            }
                            if (i < minOf(3, friends.size) - 1) Box(GlanceModifier.fillMaxWidth().height(1.dp).background(DIVIDER)) {}
                        }
                    }
                }
            }
        }
    }
}

class FriendsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FriendsWidget()
}

object Widgets {
    /** Redraw every placed widget. Cheap when none are placed. */
    suspend fun refresh(context: Context) {
        runCatching { OneWidget().updateAll(context) }
        runCatching { RingWidget().updateAll(context) }
        runCatching { TodayWidget().updateAll(context) }
        runCatching { TopAppsWidget().updateAll(context) }
        runCatching { FriendsWidget().updateAll(context) }
    }
}
