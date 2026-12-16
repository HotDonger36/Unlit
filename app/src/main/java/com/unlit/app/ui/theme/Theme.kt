package com.unlit.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.unlit.app.R

// The look follows Unutma: black or white, thin dividers instead of cards,
// Geist for words, Geist Mono for numbers and times, one accent colour.

/** An accent colour, with a deeper shade so it stays readable on white. */
data class Swatch(val key: String, val name: String, val dark: Color, val light: Color) {
    fun on(isDark: Boolean) = if (isDark) dark else light
}

val ACCENTS: List<Swatch> = listOf(
    Swatch("PURPLE", "Purple", Color(0xFFA98BFF), Color(0xFF6B4FD8)),
    Swatch("AMBER", "Amber", Color(0xFFF2B84B), Color(0xFF9A6400)),
    Swatch("GREEN", "Green", Color(0xFF6DD3A0), Color(0xFF1C7F51)),
    Swatch("BLUE", "Blue", Color(0xFF6CB4FF), Color(0xFF1F67C2)),
    Swatch("CORAL", "Coral", Color(0xFFFF8C7A), Color(0xFFBC3F2B)),
    Swatch("PINK", "Pink", Color(0xFFF28BBD), Color(0xFFB2326C)),
    Swatch("RED", "Red", Color(0xFFFF5A5F), Color(0xFFC62828)),
)

fun swatch(key: String?): Swatch = ACCENTS.firstOrNull { it.key == key } ?: ACCENTS[0]

@Immutable
data class Palette(
    val isDark: Boolean,
    val bg: Color,
    val fg: Color,
    val body: Color,
    val muted: Color,
    val faint: Color,
    val icon: Color,
    val divider: Color,
    val menuBg: Color,
    val menuBorder: Color,
    val selected: Color,
    val track: Color,
    val accent: Color,
    val onAccent: Color,
    val charging: Color,
) {
    /** Time away from the phone: the thing Unlit celebrates, so it gets the accent. */
    val away: Color get() = accent
    /** Time on the phone: plain foreground, so the accent stands out. */
    val phone: Color get() = fg
}

fun darkPalette(accent: Color) = Palette(
    isDark = true,
    bg = Color(0xFF000000), fg = Color(0xFFEDEDED), body = Color(0xFFD4D4D4),
    muted = Color(0xFF8A8A8A), faint = Color(0xFF5A5A5A), icon = Color(0xFFA8A8A8),
    divider = Color(0xFF1E1E1E), menuBg = Color(0xFF111111), menuBorder = Color(0xFF262626),
    selected = Color(0xFF1C1C1C), track = Color(0xFF333333),
    accent = accent, onAccent = Color(0xFF0A0A0A), charging = Color(0xFFF2B84B),
)

fun lightPalette(accent: Color) = Palette(
    isDark = false,
    bg = Color(0xFFFFFFFF), fg = Color(0xFF141414), body = Color(0xFF2A2A2A),
    muted = Color(0xFF6B6B6B), faint = Color(0xFFA6A6A6), icon = Color(0xFF555555),
    divider = Color(0xFFE6E6E6), menuBg = Color(0xFFFFFFFF), menuBorder = Color(0xFFE0E0E0),
    selected = Color(0xFFF0F0F0), track = Color(0xFFDDDDDD),
    accent = accent, onAccent = Color(0xFFFFFFFF), charging = Color(0xFF9A6400),
)

val Geist = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
)
val GeistMono = FontFamily(
    Font(R.font.geist_mono_light, FontWeight.Light),
    Font(R.font.geist_mono_regular, FontWeight.Normal),
    Font(R.font.geist_mono_medium, FontWeight.Medium),
)

val LocalPalette = staticCompositionLocalOf { darkPalette(ACCENTS[0].dark) }

/** Short alias used everywhere: `T.p.fg`, `T.row`… */
object T {
    val p: Palette @Composable get() = LocalPalette.current

    /** "UNLIT": thin, widely spaced monospace capitals. */
    val logo = TextStyle(fontFamily = GeistMono, fontWeight = FontWeight.Light, fontSize = 22.sp, letterSpacing = 0.5.em)
    val section = TextStyle(fontFamily = Geist, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.1.em)
    val screenTitle = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = (-0.2).sp)
    /** The one big number on a screen. */
    val hero = TextStyle(fontFamily = GeistMono, fontWeight = FontWeight.Light, fontSize = 52.sp, letterSpacing = (-1).sp)
    val number = TextStyle(fontFamily = GeistMono, fontSize = 20.sp)
    val rowTitle = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp)
    val row = TextStyle(fontFamily = Geist, fontSize = 15.sp, lineHeight = 21.sp)
    val rowSub = TextStyle(fontFamily = Geist, fontSize = 13.sp, lineHeight = 19.sp)
    val body = TextStyle(fontFamily = Geist, fontSize = 15.sp, lineHeight = 24.sp)
    val tab = TextStyle(fontFamily = Geist, fontSize = 14.sp)
    val button = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    val mono = TextStyle(fontFamily = GeistMono, fontSize = 12.sp)
    val monoSmall = TextStyle(fontFamily = GeistMono, fontSize = 11.sp)
    val monoValue = TextStyle(fontFamily = GeistMono, fontSize = 13.sp)
}

private val base = Typography()
private val typography = Typography(
    titleLarge = base.titleLarge.copy(fontFamily = Geist),
    titleMedium = base.titleMedium.copy(fontFamily = Geist),
    bodyLarge = base.bodyLarge.copy(fontFamily = Geist, letterSpacing = 0.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = Geist, letterSpacing = 0.sp),
    bodySmall = base.bodySmall.copy(fontFamily = Geist),
    labelLarge = base.labelLarge.copy(fontFamily = Geist),
    labelMedium = base.labelMedium.copy(fontFamily = Geist),
    headlineSmall = base.headlineSmall.copy(fontFamily = Geist),
)

@Composable
fun UnlitTheme(dark: Boolean, accentKey: String, textScale: Float, content: @Composable () -> Unit) {
    val accent = swatch(accentKey).on(dark)
    val c = if (dark) darkPalette(accent) else lightPalette(accent)
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = accent, onPrimary = c.onAccent, secondary = accent, onSecondary = c.onAccent,
        background = c.bg, onBackground = c.fg, surface = c.bg, onSurface = c.fg,
        surfaceVariant = c.menuBg, onSurfaceVariant = c.muted,
        surfaceContainer = c.menuBg, surfaceContainerHigh = c.menuBg, surfaceContainerHighest = c.selected,
        surfaceContainerLow = c.bg, outline = c.menuBorder, outlineVariant = c.divider,
    )
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalPalette provides c,
        LocalDensity provides Density(density.density, density.fontScale * textScale),
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
