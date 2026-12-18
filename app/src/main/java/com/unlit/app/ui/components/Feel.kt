package com.unlit.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import com.unlit.app.TrackerApp
import com.unlit.app.ui.theme.T

// How Unlit feels to touch: an instant press, a light haptic tick on choices,
// one speed and one curve for everything that moves, and numbers that roll.

object Feel {
    /** Everything that moves uses this: 250 ms, ease-out. Reduce motion makes it instant. */
    fun <V> spec(): FiniteAnimationSpec<V> =
        if (TrackerApp.instance.prefs.reduceMotion) snap() else tween(250, easing = LinearOutSlowInEasing)

    /** A light tick for toggles, tab changes and choices. Never on scrolling. */
    fun tick(h: HapticFeedback) {
        if (TrackerApp.instance.prefs.haptics) h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
}

/**
 * A tap target that reacts the moment a finger lands: it darkens and shrinks 1.5 %
 * within 100 ms, instead of waiting for the finger to lift.
 */
@Composable
fun Modifier.press(
    enabled: Boolean = true,
    role: Role? = null,
    haptic: Boolean = false,
    // How far the rounded shade reaches past the element; negative keeps it inside.
    padX: Dp = 10.dp,
    padY: Dp = 4.dp,
    onClick: () -> Unit,
): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val reduce = TrackerApp.instance.prefs.reduceMotion
    val scale by animateFloatAsState(
        if (pressed && !reduce) 0.985f else 1f,
        if (reduce) snap() else tween(100, easing = LinearOutSlowInEasing), label = "press",
    )
    val h = LocalHapticFeedback.current
    val shade = T.p.selected
    val alpha by animateFloatAsState(
        if (pressed) 1f else 0f,
        if (reduce) snap() else tween(100, easing = LinearOutSlowInEasing), label = "shade",
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        // A rounded shade that reaches a little past the content, so it never hugs the letters.
        .drawBehind {
            if (alpha > 0f) {
                val px = padX.toPx()
                val py = padY.toPx()
                drawRoundRect(
                    color = shade.copy(alpha = shade.alpha * alpha),
                    topLeft = Offset(-px, -py),
                    size = Size(size.width + 2 * px, size.height + 2 * py),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                )
            }
        }
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = role) {
            if (haptic) Feel.tick(h)
            onClick()
        }
}

/** Text whose characters roll up when they change, e.g. 12h 53 → 12h 54. */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val reduce = TrackerApp.instance.prefs.reduceMotion
    if (reduce) {
        Text(text, style = style, color = color, modifier = modifier, maxLines = 1)
        return
    }
    Row(modifier) {
        // Align from the right so units stay put while digits change.
        text.forEachIndexed { i, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (slideInVertically(tween(250, easing = LinearOutSlowInEasing)) { it } + fadeIn(tween(250)))
                        .togetherWith(slideOutVertically(tween(250, easing = LinearOutSlowInEasing)) { -it } + fadeOut(tween(250)))
                },
                label = "roll$i",
            ) { c -> Text(c.toString(), style = style, color = color, maxLines = 1) }
        }
    }
}
