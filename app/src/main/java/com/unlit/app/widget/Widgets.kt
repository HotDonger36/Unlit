package com.unlit.app.widget

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.collection.intSetOf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.setWidgetPreviews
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.unlit.app.MainActivity
import com.unlit.app.TrackerApp
import com.unlit.app.data.Days
import com.unlit.app.data.Repository
import com.unlit.app.data.ThemeMode
import com.unlit.app.net.Friend
import com.unlit.app.net.Leaderboard
import com.unlit.app.ui.theme.swatch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

// Home screen widgets in Unlit's premium look: lots of empty space, one accent colour,
// tabular numbers, a thin glowing ring with a live end dot, one short sentence at most.
//
// Every widget is responsive: it picks one of four layouts (1×1, 2×1, 2×2, 4×2) by the
// space the launcher gives it, uses the system's widget corner radius, and comes in
// dark, light or wallpaper (dynamic) colours, picked per widget (long-press → Style).

// ---------- Sizes ----------

internal val TINY = DpSize(48.dp, 48.dp)
internal val SMALL = DpSize(110.dp, 48.dp)
internal val MEDIUM = DpSize(110.dp, 110.dp)
internal val WIDE = DpSize(250.dp, 110.dp)
private val RESPONSIVE = SizeMode.Responsive(setOf(TINY, SMALL, MEDIUM, WIDE))

private enum class Layout { TINY, SMALL, MEDIUM, WIDE }

@Composable
private fun layout(): Layout {
    val s = LocalSize.current
    return when {
        s.width >= WIDE.width && s.height >= WIDE.height -> Layout.WIDE
        s.height >= MEDIUM.height && s.width >= MEDIUM.width -> Layout.MEDIUM
        s.width >= SMALL.width -> Layout.SMALL
        else -> Layout.TINY
    }
}

// ---------- Colours ----------

/** How a widget is coloured. Saved per widget; MATCH follows Unlit's own Dark/Light/System setting. */
enum class WidgetStyle(val label: String) { MATCH("Match Unlit"), DARK("Dark"), LIGHT("Light"), DYNAMIC("Wallpaper colours") }

internal object WidgetPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun style(c: Context, appWidgetId: Int): WidgetStyle =
        runCatching { WidgetStyle.valueOf(sp(c).getString("style_$appWidgetId", null) ?: "MATCH") }.getOrDefault(WidgetStyle.MATCH)
    fun setStyle(c: Context, appWidgetId: Int, s: WidgetStyle) = sp(c).edit().putString("style_$appWidgetId", s.name).apply()
    var lastRefresh = 0L
    fun previewsVersion(c: Context) = sp(c).getInt("previews_version", 0)
    fun setPreviewsVersion(c: Context, v: Int) = sp(c).edit().putInt("previews_version", v).apply()
}

/** Concrete colours for one render. Checked for at least 4.5:1 text contrast against [bg]. */
internal data class Pal(
    val bg: Color, val fg: Color, val muted: Color, val faint: Color,
    val track: Color, val divider: Color, val accent: Color, val dark: Boolean,
)

internal fun darkPal(accent: Color) = Pal(
    bg = Color(0xFF000000), fg = Color(0xFFEDEDED), muted = Color(0xFF9B9B9B), faint = Color(0xFF7C7C7C),
    track = Color(0xFF1F1F1F), divider = Color(0xFF1E1E1E), accent = accent, dark = true,
)

internal fun lightPal(accent: Color) = Pal(
    bg = Color(0xFFF7F7F5), fg = Color(0xFF111111), muted = Color(0xFF5C5C5C), faint = Color(0xFF6B6B6B),
    track = Color(0xFFE4E4E1), divider = Color(0xFFE6E6E3), accent = accent, dark = false,
)

private fun systemNight(c: Context) =
    (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

internal fun palette(c: Context, style: WidgetStyle): Pal {
    val sw = swatch(TrackerApp.instance.prefs.accent)
    val night = when (style) {
        WidgetStyle.DARK -> true
        WidgetStyle.LIGHT -> false
        WidgetStyle.DYNAMIC -> systemNight(c)
        WidgetStyle.MATCH -> when (TrackerApp.instance.prefs.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemNight(c)
        }
    }
    if (style == WidgetStyle.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
        fun k(id: Int) = Color(c.getColor(id))
        return if (night) Pal(
            bg = k(android.R.color.system_neutral1_900), fg = k(android.R.color.system_neutral1_50),
            muted = k(android.R.color.system_neutral2_200), faint = k(android.R.color.system_neutral2_300),
            track = k(android.R.color.system_neutral1_800), divider = k(android.R.color.system_neutral1_800),
            accent = k(android.R.color.system_accent1_200), dark = true,
        ) else Pal(
            bg = k(android.R.color.system_neutral1_10), fg = k(android.R.color.system_neutral1_900),
            muted = k(android.R.color.system_neutral2_700), faint = k(android.R.color.system_neutral2_600),
            track = k(android.R.color.system_neutral2_100), divider = k(android.R.color.system_neutral2_100),
            accent = k(android.R.color.system_accent1_600), dark = false,
        )
    }
    return if (night) darkPal(sw.dark) else lightPal(sw.light)
}

private suspend fun paletteFor(c: Context, id: GlanceId): Pal {
    val appWidgetId = runCatching { GlanceAppWidgetManager(c).getAppWidgetId(id) }.getOrDefault(-1)
    return palette(c, WidgetPrefs.style(c, appWidgetId))
}

// ---------- Data ----------

internal class TodayNumbers(
    val phoneMs: Long,
    val awayMs: Long,
    val elapsedMs: Long,
    val pickups: Int,
    val longestBreakMs: Long,
    val apps: List<Pair<String, Long>>,
) {
    val share: Float get() = (phoneMs.toFloat() / maxOf(1L, elapsedMs)).coerceIn(0f, 1f)
}

private fun loadToday(withApps: Boolean): TodayNumbers {
    val repo = TrackerApp.instance.repo
    val today = Days.today()
    val day = repo.day(today)
    val apps = if (withApps) repo.apps(today, today).apps.filter { it.pkg != Repository.OTHER }.take(3).map { it.label to it.ms } else emptyList()
    val longest = day.gaps().maxOfOrNull { it.ms } ?: 0L
    return TodayNumbers(day.phoneMs, day.awayMs, day.elapsedMs, day.pickups, longest, apps)
}

/** The numbers the widget picker shows: the same example day as the premium canvas. */
internal val SAMPLE = TodayNumbers(
    phoneMs = (4 * 60 + 52) * 60_000L, awayMs = (12 * 60 + 54) * 60_000L, elapsedMs = (17 * 60 + 46) * 60_000L,
    pickups = 59, longestBreakMs = (1 * 60 + 54) * 60_000L,
    apps = listOf("Instagram" to 84 * 60_000L, "YouTube" to 58 * 60_000L, "WhatsApp" to 41 * 60_000L),
)

// ---------- Building blocks ----------

private fun open(context: Context, route: String): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .putExtra("open", route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )

/**
 * One render's look. [big] is on when the phone's font size is 130 % or more: numbers
 * shrink to 70 % of their base size (the system then scales them back up) and each layout
 * drops its secondary lines, so nothing is clipped up to the largest font size (200 %).
 */
internal class Look(val p: Pal, val big: Boolean) {
    fun z(size: Int) = if (big) (size * 0.7f).roundToInt() else size

    /** Numbers: the system sans, whose digits are all one width (tabular), so times don't jiggle. */
    fun num(size: Int, color: Color) = TextStyle(color = ColorProvider(color), fontSize = z(size).sp, fontFamily = FontFamily.SansSerif)
    fun sans(size: Int, color: Color) = TextStyle(color = ColorProvider(color), fontSize = z(size).sp)
    fun caps(size: Int, color: Color) = TextStyle(color = ColorProvider(color), fontSize = z(size).sp, fontFamily = FontFamily.Monospace)
}

private fun bigFont(c: Context) = c.resources.configuration.fontScale >= 1.3f

/** Tight hours and minutes with a thin gap: "12h 54", "48m". */
internal fun compact(ms: Long): String {
    val min = ms / 60_000
    return if (min < 60) "${min}m" else "${min / 60}h\u2009%02d".format(min % 60)
}

/**
 * The card every widget sits on: the system's widget corner radius (Android 12+),
 * marked as the widget background so launchers can animate it, and one tap target
 * that covers the whole widget (always at least 48 dp).
 */
@Composable
private fun Card(k: Look, l: Layout, onTap: Action, description: String, content: @Composable () -> Unit) {
    val radius = if (Build.VERSION.SDK_INT >= 31) GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
    else GlanceModifier.cornerRadius(20.dp)
    val pad = when (l) {
        Layout.TINY -> GlanceModifier.padding(6.dp)
        Layout.SMALL -> GlanceModifier.padding(horizontal = 14.dp, vertical = 8.dp)
        else -> GlanceModifier.padding(16.dp)
    }
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().then(radius).background(k.p.bg)
            .clickable(onTap).semantics { contentDescription = description }.then(pad),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun Header(k: Look, right: String?) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("U N L I T", style = k.caps(10, k.p.faint), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
        if (right != null) Text(right, style = k.caps(11, k.p.faint), maxLines = 1)
    }
}

@Composable
private fun AccentLine(k: Look, width: Dp) {
    Box(GlanceModifier.width(width).height(2.dp).cornerRadius(1.dp).background(k.p.accent)) {}
}

@Composable
private fun Bar(k: Look, progress: Float, color: Color, height: Dp) {
    LinearProgressIndicator(
        progress = progress.coerceIn(0f, 1f),
        modifier = GlanceModifier.fillMaxWidth().height(height).cornerRadius(height / 2),
        color = ColorProvider(color),
        backgroundColor = ColorProvider(k.p.track),
    )
}

@Composable
private fun Figure(k: Look, value: String, label: String, color: Color, size: Int, modifier: GlanceModifier = GlanceModifier, gap: Dp = 0.dp) {
    Column(modifier.padding(end = gap)) {
        Text(value, style = k.num(size, color), maxLines = 1)
        Text(label, style = k.sans(12, k.p.muted), maxLines = 1)
    }
}

/**
 * The premium ring drawn as a picture, because widgets can't draw arcs: soft glow,
 * gradient arc, a live dot at its end. Drawn at the screen's own density for the size
 * it's shown at, so it is sharp at 2× and 3× without wasting memory.
 */
internal fun ringBitmap(c: Context, sizeDp: Dp, share: Float, p: Pal): Bitmap {
    val density = c.resources.displayMetrics.density
    val px = (sizeDp.value * density).roundToInt().coerceIn(48, 720)
    val u = px / 120f // drawing units: the ring is designed on a 120-unit square
    val stroke = 5f * u
    val pad = 10f * u
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    val box = RectF(pad, pad, px - pad, px - pad)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke }
    paint.color = p.track.toArgb()
    cv.drawArc(box, 0f, 360f, false, paint)
    val sweep = 360f * share.coerceIn(0f, 1f)
    if (sweep > 0.5f) {
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke * 1.7f; strokeCap = Paint.Cap.ROUND
            color = p.accent.copy(alpha = if (p.dark) 0.45f else 0.25f).toArgb()
            maskFilter = BlurMaskFilter(4f * u, BlurMaskFilter.Blur.NORMAL)
        }
        cv.drawArc(box, -90f, sweep, false, glow)
        val light = lerp(p.accent, if (p.dark) Color.White else p.accent, 0.35f)
        paint.shader = LinearGradient(box.left, box.top, box.right, box.bottom, light.toArgb(), p.accent.toArgb(), Shader.TileMode.CLAMP)
        paint.strokeCap = Paint.Cap.ROUND
        cv.drawArc(box, -90f, sweep, false, paint)
        val a = Math.toRadians((sweep - 90f).toDouble())
        val r = box.width() / 2
        val x = box.centerX() + r * Math.cos(a).toFloat()
        val y = box.centerY() + r * Math.sin(a).toFloat()
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        dot.color = p.bg.toArgb(); cv.drawCircle(x, y, 5f * u, dot)
        dot.style = Paint.Style.STROKE; dot.strokeWidth = 1.7f * u; dot.color = p.accent.toArgb(); cv.drawCircle(x, y, 5f * u, dot)
        dot.style = Paint.Style.FILL; dot.color = (if (p.dark) Color.White else p.fg).toArgb(); cv.drawCircle(x, y, 1.9f * u, dot)
    }
    return bmp
}

// ---------- 0 · Phone time ----------

@Composable
private fun PhoneTimeContent(c: Context, n: TodayNumbers, k: Look) {
    val p = k.p
    val pct = (n.share * 100).roundToInt()
    val l = layout()
    Card(k, l, open(c, "today"), "${compact(n.phoneMs)} on the phone today") {
        when (l) {
            Layout.TINY -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(compact(n.phoneMs), style = k.num(14, p.fg), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                AccentLine(k, 18.dp)
            }
            Layout.SMALL -> Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(compact(n.phoneMs), style = k.num(18, p.fg), maxLines = 1)
                if (!k.big) {
                    Spacer(GlanceModifier.width(10.dp))
                    Text("on phone", style = k.sans(12, p.muted), maxLines = 1)
                }
            }
            Layout.MEDIUM -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(compact(n.phoneMs), style = k.num(24, p.fg), maxLines = 1)
                Spacer(GlanceModifier.height(8.dp))
                AccentLine(k, 28.dp)
                Spacer(GlanceModifier.height(8.dp))
                Text("on phone · $pct%", style = k.sans(12, p.muted), maxLines = 1)
            }
            Layout.WIDE -> Column(GlanceModifier.fillMaxSize()) {
                Header(k, null)
                Spacer(GlanceModifier.defaultWeight())
                Text(compact(n.phoneMs), style = k.num(30, p.fg), maxLines = 1)
                Text("on the phone today · $pct%", style = k.sans(12, p.muted), maxLines = 1)
                Spacer(GlanceModifier.height(12.dp))
                Bar(k, n.share, p.accent, 3.dp)
            }
        }
    }
}

class OneWidget : GlanceAppWidget() {
    override val sizeMode = RESPONSIVE
    override val previewSizeMode = SizeMode.Responsive(setOf(TINY, MEDIUM))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = false)
        val k = Look(paletteFor(context, id), bigFont(context))
        provideContent { PhoneTimeContent(context, n, k) }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val k = Look(palette(context, WidgetStyle.MATCH), false)
        provideContent { PhoneTimeContent(context, SAMPLE, k) }
    }
}

class OneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OneWidget()
}

// ---------- 1 · Ring: share of today on the phone ----------

@Composable
private fun RingContent(c: Context, n: TodayNumbers, k: Look, rings: Map<Layout, Bitmap>, sentence: Boolean) {
    val p = k.p
    val pct = (n.share * 100).roundToInt()
    val l = layout()
    Card(k, l, open(c, "today"), "${compact(n.phoneMs)} on the phone, $pct% of today") {
        when (l) {
            Layout.TINY -> Box(contentAlignment = Alignment.Center) {
                Image(ImageProvider(rings.getValue(Layout.TINY)), null, GlanceModifier.size(44.dp))
                Text("$pct%", style = k.num(10, p.fg), maxLines = 1)
            }
            Layout.SMALL -> Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(rings.getValue(Layout.SMALL)), null, GlanceModifier.size(36.dp))
                Spacer(GlanceModifier.width(10.dp))
                Column {
                    Text(compact(n.phoneMs), style = k.num(16, p.fg), maxLines = 1)
                    if (!k.big) Text("$pct%", style = k.sans(11, p.muted), maxLines = 1)
                }
            }
            Layout.MEDIUM -> Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(ImageProvider(rings.getValue(Layout.MEDIUM)), null, GlanceModifier.size(128.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(compact(n.phoneMs), style = k.num(18, p.fg), maxLines = 1)
                    Text("ON PHONE · $pct%", style = k.caps(8, p.accent), maxLines = 1)
                }
            }
            Layout.WIDE -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(rings.getValue(Layout.WIDE)), null, GlanceModifier.size(96.dp))
                Spacer(GlanceModifier.width(18.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Text(compact(n.phoneMs), style = k.num(26, p.fg), maxLines = 1)
                    Text(if (k.big) "$pct%" else "ON THE PHONE · $pct%", style = k.caps(9, p.accent), maxLines = 1)
                    if (sentence && !k.big && n.longestBreakMs > 0) {
                        Spacer(GlanceModifier.height(10.dp))
                        Text("Longest break ${compact(n.longestBreakMs)}.", style = k.sans(12, p.muted), maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun rings(c: Context, share: Float, p: Pal) = mapOf(
    Layout.TINY to ringBitmap(c, 44.dp, share, p),
    Layout.SMALL to ringBitmap(c, 36.dp, share, p),
    Layout.MEDIUM to ringBitmap(c, 128.dp, share, p),
    Layout.WIDE to ringBitmap(c, 96.dp, share, p),
)

class RingWidget : GlanceAppWidget() {
    override val sizeMode = RESPONSIVE
    override val previewSizeMode = SizeMode.Responsive(setOf(MEDIUM, WIDE))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = false)
        val k = Look(paletteFor(context, id), bigFont(context))
        val r = rings(context, n.share, k.p)
        provideContent { RingContent(context, n, k, r, sentence = true) }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val k = Look(palette(context, WidgetStyle.MATCH), false)
        val r = rings(context, SAMPLE.share, k.p)
        provideContent { RingContent(context, SAMPLE, k, r, sentence = true) }
    }
}

class RingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RingWidget()
}

// ---------- 2 · Today: away, on phone, pickups ----------

@Composable
private fun TodayContent(c: Context, n: TodayNumbers, k: Look, clock: String) {
    val p = k.p
    val awayShare = n.awayMs.toFloat() / maxOf(1L, n.elapsedMs)
    val l = layout()
    Card(k, l, open(c, "today"), "${compact(n.awayMs)} away, ${compact(n.phoneMs)} on the phone, ${n.pickups} pickups") {
        when (l) {
            Layout.TINY -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(compact(n.awayMs), style = k.num(13, p.accent), maxLines = 1)
                Text("away", style = k.sans(10, p.muted), maxLines = 1)
            }
            Layout.SMALL -> Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (k.big) Text(compact(n.awayMs), style = k.num(16, p.accent), maxLines = 1)
                else {
                    Figure(k, compact(n.awayMs), "away", p.accent, 16, GlanceModifier.defaultWeight(), 8.dp)
                    Figure(k, compact(n.phoneMs), "on phone", p.fg, 16, GlanceModifier.defaultWeight())
                }
            }
            Layout.MEDIUM -> Column(GlanceModifier.fillMaxSize()) {
                Figure(k, compact(n.awayMs), "away", p.accent, 20)
                Spacer(GlanceModifier.defaultWeight())
                if (k.big) Figure(k, compact(n.phoneMs), "on phone", p.fg, 14)
                else {
                    Row(GlanceModifier.fillMaxWidth()) {
                        Figure(k, compact(n.phoneMs), "on phone", p.fg, 14, GlanceModifier.defaultWeight())
                        Figure(k, n.pickups.toString(), "pickups", p.fg, 14)
                    }
                    Spacer(GlanceModifier.height(10.dp))
                    Bar(k, awayShare, p.accent, 3.dp)
                }
            }
            Layout.WIDE -> Column(GlanceModifier.fillMaxSize()) {
                Header(k, clock)
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.fillMaxWidth()) {
                    Figure(k, compact(n.awayMs), "away", p.accent, 18, GlanceModifier.defaultWeight(), 8.dp)
                    Figure(k, compact(n.phoneMs), "on phone", p.fg, 18, GlanceModifier.defaultWeight(), 8.dp)
                    Figure(k, n.pickups.toString(), "pickups", p.fg, 18, GlanceModifier.defaultWeight())
                }
                Spacer(GlanceModifier.defaultWeight())
                Bar(k, awayShare, p.accent, 4.dp)
            }
        }
    }
}

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = RESPONSIVE
    override val previewSizeMode = SizeMode.Responsive(setOf(MEDIUM, WIDE))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = false)
        val k = Look(paletteFor(context, id), bigFont(context))
        val clock = com.unlit.app.data.Fmt.time(System.currentTimeMillis())
        provideContent { TodayContent(context, n, k, clock) }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val k = Look(palette(context, WidgetStyle.MATCH), false)
        provideContent { TodayContent(context, SAMPLE, k, "17:46") }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

// ---------- 3 · Top apps ----------

@Composable
private fun AppsContent(c: Context, n: TodayNumbers, k: Look) {
    val p = k.p
    val top = n.apps.firstOrNull()?.second ?: 1L
    val l = layout()
    val first = n.apps.firstOrNull()
    Card(k, l, open(c, "apps"), "Top apps today" + (first?.let { ": ${it.first}, ${compact(it.second)}" } ?: "")) {
        when {
            first == null -> Text("No app use yet", style = k.sans(12, p.muted), maxLines = 2)
            l == Layout.TINY -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(compact(first.second), style = k.num(13, p.fg), maxLines = 1)
                Text(first.first, style = k.sans(9, p.muted), maxLines = 1)
            }
            l == Layout.SMALL -> Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!k.big) {
                    Text(first.first, style = k.sans(13, p.fg), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(6.dp))
                }
                Text(compact(first.second), style = k.num(14, p.fg), maxLines = 1)
            }
            l == Layout.MEDIUM && k.big -> Column(GlanceModifier.fillMaxWidth()) {
                Text(compact(first.second), style = k.num(20, p.fg), maxLines = 1)
                Text(first.first, style = k.sans(12, p.muted), maxLines = 1)
            }
            else -> Column(GlanceModifier.fillMaxSize()) {
                Header(k, if (l == Layout.WIDE) "${compact(n.phoneMs)} today" else null)
                n.apps.take(3).forEach { (label, ms) ->
                    Spacer(GlanceModifier.defaultWeight())
                    Row(GlanceModifier.fillMaxWidth()) {
                        Text(label, style = k.sans(13, p.fg), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(compact(ms), style = k.num(13, p.fg), maxLines = 1)
                    }
                    if (l == Layout.WIDE) {
                        Spacer(GlanceModifier.height(4.dp))
                        Bar(k, ms.toFloat() / top, p.muted, 3.dp)
                    }
                }
            }
        }
    }
}

class TopAppsWidget : GlanceAppWidget() {
    override val sizeMode = RESPONSIVE
    override val previewSizeMode = SizeMode.Responsive(setOf(MEDIUM, WIDE))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val n = loadToday(withApps = true)
        val k = Look(paletteFor(context, id), bigFont(context))
        provideContent { AppsContent(context, n, k) }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val k = Look(palette(context, WidgetStyle.MATCH), false)
        provideContent { AppsContent(context, SAMPLE, k) }
    }
}

class TopAppsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TopAppsWidget()
}

// ---------- 4 · Friends ----------

private val SAMPLE_FRIENDS = listOf(
    Friend("a", "Deniz", 190, null, false), Friend("b", "You", 292, null, true), Friend("c", "Mert", 401, null, false),
)

@Composable
private fun FriendsContent(c: Context, joined: Boolean, friends: List<Friend>?, k: Look) {
    val p = k.p
    val l = layout()
    val me = friends?.indexOfFirst { it.isMe } ?: -1
    val rank = if (me >= 0) "#${me + 1}" else "—"
    Card(k, l, open(c, if (joined) "leaderboard" else "settings"), "Friends today") {
        when {
            !joined -> Text("Join a group in Unlit to see friends here", style = k.sans(12, p.muted), maxLines = 3)
            friends == null -> Text("Couldn't reach the leaderboard", style = k.sans(12, p.muted), maxLines = 2)
            friends.isEmpty() -> Text("No one has shared today yet", style = k.sans(12, p.muted), maxLines = 2)
            l == Layout.TINY -> Text(rank, style = k.num(16, p.accent), maxLines = 1)
            l == Layout.SMALL -> Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(rank, style = k.num(20, p.accent), maxLines = 1)
                if (!k.big) {
                    Spacer(GlanceModifier.width(10.dp))
                    Text("of ${friends.size}", style = k.sans(12, p.muted), maxLines = 1)
                }
            }
            l == Layout.MEDIUM && k.big -> Column(GlanceModifier.fillMaxWidth()) {
                Text(rank, style = k.num(20, p.accent), maxLines = 1)
                Text("of ${friends.size}", style = k.sans(12, p.muted), maxLines = 1)
            }
            else -> Column(GlanceModifier.fillMaxSize()) {
                Header(k, if (l == Layout.WIDE) "FRIENDS TODAY" else null)
                friends.take(3).forEachIndexed { i, f ->
                    Spacer(GlanceModifier.defaultWeight())
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = k.caps(12, p.faint), modifier = GlanceModifier.width(18.dp), maxLines = 1)
                        Text(if (f.isMe) "You" else f.nickname, style = k.sans(13, if (f.isMe) p.accent else p.fg), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(compact(f.avgMinutes * 60_000L), style = k.num(13, p.fg), maxLines = 1)
                    }
                }
            }
        }
    }
}

class FriendsWidget : GlanceAppWidget() {
    override val sizeMode = RESPONSIVE
    override val previewSizeMode = SizeMode.Responsive(setOf(MEDIUM, WIDE))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = TrackerApp.instance
        val joined = app.prefs.leaderboardJoined && Leaderboard.configured
        val friends: List<Friend>? = if (!joined) null else withTimeoutOrNull(15_000) {
            runCatching { Leaderboard.load(app, Days.today()) }.getOrNull()
        }
        val k = Look(paletteFor(context, id), bigFont(context))
        provideContent { FriendsContent(context, joined, friends, k) }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val k = Look(palette(context, WidgetStyle.MATCH), false)
        provideContent { FriendsContent(context, true, SAMPLE_FRIENDS, k) }
    }
}

class FriendsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FriendsWidget()
}

// ---------- 5 · Night: last sleep without the phone ----------

internal class NightNumbers(val freeMs: Long?, val sleepMs: Long?, val pickups: Int)

@Composable
private fun NightContent(c: Context, n: NightNumbers, k: Look) {
    val p = k.p
    val l = layout()
    val free = n.freeMs?.let { compact(it) } ?: "—"
    Card(k, l, open(c, "night"), "Last sleep: $free without your phone") {
        when (l) {
            Layout.TINY -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(free, style = k.num(13, p.fg), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                AccentLine(k, 18.dp)
            }
            Layout.SMALL -> Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(free, style = k.num(18, p.fg), maxLines = 1)
                if (!k.big) {
                    Spacer(GlanceModifier.width(10.dp))
                    Text("night", style = k.sans(12, p.muted), maxLines = 1)
                }
            }
            Layout.MEDIUM -> Column(GlanceModifier.fillMaxSize()) {
                if (!k.big) Text("LAST SLEEP", style = k.caps(9, p.faint), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                Text(free, style = k.num(24, p.fg), maxLines = 1)
                Text("phone-free", style = k.sans(12, p.muted), maxLines = 1)
                Spacer(GlanceModifier.height(10.dp))
                AccentLine(k, 28.dp)
            }
            Layout.WIDE -> Column(GlanceModifier.fillMaxSize()) {
                Header(k, "LAST SLEEP")
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.fillMaxWidth()) {
                    Figure(k, free, "phone-free", p.accent, 18, GlanceModifier.defaultWeight(), 8.dp)
                    Figure(k, n.sleepMs?.let { compact(it) } ?: "—", "total sleep", p.fg, 18, GlanceModifier.defaultWeight(), 8.dp)
                    if (!k.big) Figure(k, n.pickups.toString(), "pickups", p.fg, 18, GlanceModifier.defaultWeight())
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

class NightWidget : GlanceAppWidget() {
    override val sizeMode = RESPONSIVE
    override val previewSizeMode = SizeMode.Responsive(setOf(MEDIUM, WIDE))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val r = TrackerApp.instance.repo.night(Days.today())
        val n = NightNumbers(r.freeNight?.ms, r.sleep?.ms, r.nightPickups)
        val k = Look(paletteFor(context, id), bigFont(context))
        provideContent { NightContent(context, n, k) }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val k = Look(palette(context, WidgetStyle.MATCH), false)
        provideContent { NightContent(context, NightNumbers(275 * 60_000L, 276 * 60_000L, 0), k) }
    }
}

class NightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NightWidget()
}

// ---------- Refresh ----------

object Widgets {
    /** Redraw every placed widget. Cheap when none are placed. */
    suspend fun refresh(context: Context) {
        WidgetPrefs.lastRefresh = System.currentTimeMillis()
        runCatching { OneWidget().updateAll(context) }
        runCatching { RingWidget().updateAll(context) }
        runCatching { TodayWidget().updateAll(context) }
        runCatching { TopAppsWidget().updateAll(context) }
        runCatching { FriendsWidget().updateAll(context) }
        runCatching { NightWidget().updateAll(context) }
    }

    /**
     * Screen on/off: phone time only grows while the screen is on, so refreshing when it
     * turns off makes the widget exact for the next look, and refreshing when it turns on
     * catches the time spent away. At most once every 30 s, so quick on/off bursts cost nothing.
     */
    suspend fun refreshOnScreenChange(context: Context) {
        if (System.currentTimeMillis() - WidgetPrefs.lastRefresh < 30_000L) return
        refresh(context)
    }

    /** Android 15+: let the widget picker draw live previews from the widgets' own code. Once per app version. */
    suspend fun publishPreviews(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt() }.getOrDefault(0)
        if (WidgetPrefs.previewsVersion(context) == version) return
        val m = GlanceAppWidgetManager(context)
        val home = intSetOf(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        val results = listOf(
            runCatching { m.setWidgetPreviews<OneWidgetReceiver>(home) }.getOrDefault(-1),
            runCatching { m.setWidgetPreviews<RingWidgetReceiver>(home) }.getOrDefault(-1),
            runCatching { m.setWidgetPreviews<TodayWidgetReceiver>(home) }.getOrDefault(-1),
            runCatching { m.setWidgetPreviews<TopAppsWidgetReceiver>(home) }.getOrDefault(-1),
            runCatching { m.setWidgetPreviews<FriendsWidgetReceiver>(home) }.getOrDefault(-1),
            runCatching { m.setWidgetPreviews<NightWidgetReceiver>(home) }.getOrDefault(-1),
        )
        if (results.all { it == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS }) WidgetPrefs.setPreviewsVersion(context, version)
    }
}
