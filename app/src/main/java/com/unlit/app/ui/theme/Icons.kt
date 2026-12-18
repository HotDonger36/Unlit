package com.unlit.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Thin-stroke icons in the same style as Unutma's (24 × 24 grid), tinted by the Icon. */
object UI {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx},${y}h${w - 2 * rx}a$rx,$rx 0 0 1 $rx,${rx}v${h - 2 * rx}a$rx,$rx 0 0 1 ${-rx},${rx}" +
            "h${-(w - 2 * rx)}a$rx,$rx 0 0 1 ${-rx},${-rx}v${-(h - 2 * rx)}a$rx,$rx 0 0 1 $rx,${-rx}z"

    private fun icon(name: String, stroke: Float, strokes: List<String>, fills: List<String> = emptyList()): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (d in strokes) addPath(
                pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
            for (d in fills) addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black))
        }.build()

    val Back = icon("back", 1.6f, listOf("M15 5l-7 7 7 7"))
    val Chevron = icon("chevron", 2f, listOf("M9 6l6 6-6 6"))
    val Left = icon("left", 1.8f, listOf("M15 6l-6 6 6 6"))
    val Right = icon("right", 1.8f, listOf("M9 6l6 6-6 6"))
    val Sliders = icon("sliders", 1.6f, listOf("M4 8h3M11 8h9M4 16h9M17 16h3", circle(9f, 8f, 2f), circle(15f, 16f, 2f)))
    val Tick = icon("tick", 2f, listOf("M5 12l5 5 9-10"))
    val Share = icon("share", 1.6f, listOf("M12 4v12M7 9l5-5 5 5", "M5 14v5a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-5"))
    val External = icon("external", 2f, listOf("M7 17L17 7M9 7h8v8"))
    /** Today: a ring, mostly closed, like the away ring. */
    val Today = icon("today", 1.6f, listOf("M12 4a8 8 0 1 1-7.4 5"))
    /** Timeline: a bar with a cursor. */
    val Timeline = icon("timeline", 1.6f, listOf(rect(3f, 9f, 18f, 6f, 2f), "M14 5v14"))
    /** Apps: four squares. */
    val Battery = icon("battery", 1.6f, listOf(rect(3f, 7f, 16f, 10f, 2.5f), "M21 10.5v3", "M6.5 10.5v3"))
    val Apps = icon("apps", 1.6f, listOf(rect(4f, 4f, 6.5f, 6.5f, 1.5f), rect(13.5f, 4f, 6.5f, 6.5f, 1.5f), rect(4f, 13.5f, 6.5f, 6.5f, 1.5f), rect(13.5f, 13.5f, 6.5f, 6.5f, 1.5f)))
}
