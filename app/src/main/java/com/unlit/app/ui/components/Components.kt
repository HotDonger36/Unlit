package com.unlit.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.unlit.app.data.Session
import com.unlit.app.ui.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads data off the main thread; reloads when [key] changes. */
@Composable
fun <R> rememberLoad(vararg key: Any?, block: suspend () -> R): R? {
    var value by remember(*key) { mutableStateOf<R?>(null) }
    LaunchedEffect(*key) { value = withContext(Dispatchers.IO) { block() } }
    return value
}

@Composable
fun Screen(
    title: String,
    overline: String? = null,
    onBack: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.padding(end = 4.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = T.p.text)
                }
            }
            Column(Modifier.weight(1f)) {
                if (overline != null) Text(overline, style = T.small, color = T.p.muted)
                Text(title, style = T.title, color = T.p.text)
            }
            action?.invoke()
        }
        content()
    }
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = T.p.accent)
    }
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    var m = modifier.clip(shape).background(T.p.card).border(1.dp, T.p.border, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun StatCard(label: String, value: String, sub: String?, modifier: Modifier = Modifier, valueColor: Color = T.p.text) {
    Card(modifier) {
        Text(label, style = T.small, color = T.p.muted)
        Text(value, style = T.number, color = valueColor)
        if (sub != null) Text(sub, style = T.small, color = T.p.text2)
    }
}

@Composable
fun StatRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** A row of pill buttons where one is selected. */
@Composable
fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) T.p.accent else T.p.card)
                    .border(1.dp, if (on) T.p.accent else T.p.border, RoundedCornerShape(50))
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(o, style = T.label, color = if (on) Color(0xFF111111) else T.p.text2)
            }
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Legend(vararg items: Pair<String, Color>) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (t, c) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dot(c); Text(t, style = T.small, color = T.p.text2)
            }
        }
    }
}

/** Hour labels under a 24 h bar. */
@Composable
fun HourAxis(labels: List<String> = listOf("00", "06", "12", "18", "24")) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, style = T.tiny, color = T.p.muted) }
    }
}

/**
 * A horizontal strip from [from] to [to]: away time in mint, phone time in the accent.
 * Time after [now] stays empty.
 */
@Composable
fun DayStrip(
    sessions: List<Session>,
    from: Long,
    to: Long,
    now: Long,
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    showAway: Boolean = true,
) {
    val away = T.p.away
    val on = T.p.accent
    val empty = T.p.cardHigh
    Canvas(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(6.dp))) {
        val w = size.width
        val span = (to - from).toFloat()
        drawRect(empty)
        val endX = ((minOf(now, to) - from) / span * w).coerceIn(0f, w)
        if (showAway) drawRect(away.copy(alpha = 0.85f), size = Size(endX, size.height))
        for (s in sessions) {
            val a = ((s.start - from) / span * w).coerceIn(0f, w)
            val b = ((s.end - from) / span * w).coerceIn(0f, w)
            drawRect(on, topLeft = Offset(a, 0f), size = Size(maxOf(b - a, 1.5f), size.height))
        }
    }
}

/** A thin bar showing a share (0..1). */
@Composable
fun ShareBar(share: Float, color: Color, modifier: Modifier = Modifier) {
    val bg = T.p.cardHigh
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(bg, cornerRadius = r)
        drawRoundRect(color, size = Size(size.width * share.coerceIn(0f, 1f), size.height), cornerRadius = r)
    }
}

/** The app's real icon, or a letter if it can't be loaded. */
@Composable
fun AppIcon(pkg: String?, label: String, size: Dp = 40.dp) {
    val ctx = LocalContext.current
    val bmp: ImageBitmap? = remember(pkg) {
        if (pkg == null) null else runCatching {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    if (bmp != null) {
        Image(bmp, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(10.dp)))
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(T.p.cardHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(label.take(1).uppercase(), style = T.h2, color = T.p.text2, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun SectionTitle(text: String, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = T.h2, color = T.p.text, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(
                trailing, style = T.label, color = T.p.accent,
                modifier = if (onTrailing != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onTrailing).padding(8.dp) else Modifier,
            )
        }
    }
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))
