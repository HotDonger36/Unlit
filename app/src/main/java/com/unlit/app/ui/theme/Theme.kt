package com.unlit.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.unlit.app.R
import com.unlit.app.data.Prefs

data class Palette(
    val bg: Color,
    val card: Color,
    val cardHigh: Color,
    val border: Color = Color(0xFF232A33),
    val text: Color = Color(0xFFE8EDF2),
    val text2: Color = Color(0xFFC9D1D9),
    val muted: Color = Color(0xFF9AA4AF),
    /** "On phone" colour; follows the accent picked in Settings. */
    val accent: Color,
    /** "Away from phone" colour. */
    val away: Color = Color(0xFF6FD3B8),
    val charging: Color = Color(0xFFF2C94C),
)

val Display = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)
val Body = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val LocalPalette = staticCompositionLocalOf {
    Palette(bg = Color(0xFF0D1117), card = Color(0xFF161B22), cardHigh = Color(0xFF1C232C), accent = Color(0xFFF29B5B))
}

object T {
    val p: Palette @Composable get() = LocalPalette.current
    val title = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp)
    val big = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 40.sp)
    val number = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp)
    val h2 = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 18.sp)
    val body = TextStyle(fontFamily = Body, fontSize = 15.sp, lineHeight = 21.sp)
    val small = TextStyle(fontFamily = Body, fontSize = 13.sp, lineHeight = 18.sp)
    val tiny = TextStyle(fontFamily = Body, fontSize = 11.sp)
    val label = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 13.sp)
}

@Composable
fun UnlitTheme(prefs: Prefs, content: @Composable () -> Unit) {
    val bg = prefs.backgroundOption
    val palette = Palette(
        bg = Color(bg.bg), card = Color(bg.card), cardHigh = Color(bg.cardHigh),
        accent = Color(prefs.accentOption.argb),
    )
    val scheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = Color(0xFF111111),
        secondary = palette.away,
        background = palette.bg,
        surface = palette.card,
        surfaceContainer = palette.card,
        surfaceContainerHigh = palette.cardHigh,
        surfaceContainerHighest = palette.cardHigh,
        onSurface = palette.text,
        onBackground = palette.text,
        onSurfaceVariant = palette.muted,
        outline = palette.border,
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
