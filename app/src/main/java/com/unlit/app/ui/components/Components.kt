package com.unlit.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import com.unlit.app.data.Session
import com.unlit.app.ui.theme.ACCENTS
import com.unlit.app.ui.theme.T
import com.unlit.app.ui.theme.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads data off the main thread; reloads when [key] changes. */
@Composable
fun <R> rememberLoad(vararg key: Any?, block: suspend () -> R): R? {
    var value by remember(*key) { mutableStateOf<R?>(null) }
    LaunchedEffect(*key) { value = withContext(Dispatchers.IO) { block() } }
    return value
}

/**
 * A screen: header (the UNLIT wordmark, or a back arrow and a title), then a scrolling column.
 */
@Composable
fun Screen(
    title: String? = null,
    sub: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(T.p.bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = if (onBack != null) 12.dp else 24.dp, end = 12.dp, top = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (onBack != null) IconBtn(UI.Back, "Back", onBack, tint = T.p.fg)
            if (title == null) {
                Text("UNLIT", style = T.logo, color = T.p.fg, modifier = Modifier.weight(1f).semantics { contentDescription = "Unlit" })
            } else {
                Text(title, style = T.screenTitle, color = T.p.fg, modifier = Modifier.weight(1f))
            }
            actions()
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (sub != null) Text(sub, style = T.mono, color = T.p.muted)
            content()
        }
    }
}

/** A calm placeholder while numbers load: soft shapes where the content will be, no spinner. */
@Composable
fun Loading() {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "loading")
    val a by t.animateFloat(
        0.35f, 0.7f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "pulse",
    )
    val c = T.p.selected
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth(0.55f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = a)))
        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.copy(alpha = a)))
        Box(Modifier.fillMaxWidth(0.8f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.copy(alpha = a)))
    }
}

@Composable
fun HDivider(color: Color = T.p.divider) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun IconBtn(icon: ImageVector, description: String, onClick: () -> Unit, tint: Color = T.p.icon, enabled: Boolean = true) {
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .press(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else T.p.faint, modifier = Modifier.size(20.dp))
    }
}

/** A titled group: small uppercase header, then rows. */
@Composable
fun Section(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title.uppercase(), style = T.section, color = T.p.muted, modifier = Modifier.weight(1f))
            if (trailing != null) Text(trailing, style = T.monoSmall, color = T.p.faint)
        }
        HDivider()
        content()
    }
}

/** Label on the left, value in mono on the right, divider below. Tappable when [onClick] is set. */
@Composable
fun ValueRow(title: String, value: String, sub: String? = null, valueColor: Color = T.p.muted, onClick: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = T.row, color = T.p.fg)
                if (sub != null) Text(sub, style = T.rowSub, color = T.p.muted)
            }
            Spacer(Modifier.width(12.dp))
            Text(value, style = T.monoValue, color = valueColor)
            if (onClick != null) {
                Spacer(Modifier.width(6.dp))
                Icon(UI.Chevron, null, tint = T.p.faint, modifier = Modifier.size(14.dp))
            }
        }
        HDivider()
    }
}

@Composable
fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().press(role = Role.Switch, haptic = true) { onChange(!checked) }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = T.row, color = T.p.fg)
                if (sub != null) Text(sub, style = T.rowSub, color = T.p.muted)
            }
            Spacer(Modifier.width(12.dp))
            MiniSwitch(checked, onChange, title)
        }
        HDivider()
    }
}

/** A few numbers side by side: value in mono, label underneath. */
@Composable
fun Metrics(vararg items: Triple<String, String, Color?>) {
    Row(Modifier.fillMaxWidth()) {
        items.forEach { (value, label, color) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(value, style = T.number, color = color ?: T.p.fg, maxLines = 1)
                Text(label, style = T.rowSub, color = T.p.muted, maxLines = 2)
            }
        }
    }
}

/** "More detail": a quiet pill, closed by default, so screens stay simple until you ask for more. */
@Composable
fun Expander(title: String = "More detail", content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 90f else 0f, Feel.spec(), label = "chevron")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(999.dp)).border(1.dp, T.p.menuBorder, RoundedCornerShape(999.dp))
                .press(role = Role.Button, haptic = true) { open = !open }
                .heightIn(min = 40.dp).padding(horizontal = 16.dp)
                .semantics { stateDescription = if (open) "Open" else "Closed" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(if (open) "Less detail" else title, style = T.row, color = T.p.fg)
            Icon(UI.Chevron, null, tint = T.p.muted, modifier = Modifier.size(14.dp).rotate(turn))
        }
        AnimatedVisibility(
            open,
            enter = expandVertically(Feel.spec()) + fadeIn(Feel.spec()),
            exit = shrinkVertically(Feel.spec()) + fadeOut(Feel.spec()),
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp), content = content)
        }
    }
}

/** Unutma's switch: accent track, dark knob. */
@Composable
fun MiniSwitch(checked: Boolean, onChange: (Boolean) -> Unit, description: String) {
    val x by animateDpAsState(if (checked) 21.dp else 3.dp, Feel.spec(), label = "knob")
    Box(
        Modifier.size(width = 44.dp, height = 26.dp).clip(RoundedCornerShape(13.dp))
            .background(if (checked) T.p.accent else T.p.track)
            .press(role = Role.Switch, haptic = true) { onChange(!checked) }
            .semantics { contentDescription = description },
    ) {
        Box(Modifier.offset(x = x, y = 3.dp).size(20.dp).clip(CircleShape).background(if (checked) T.p.onAccent else T.p.bg))
    }
}

/** Segmented control (Theme: Dark / Light / System, and period pickers). */
@Composable
fun <V> Segmented(options: List<Pair<V, String>>, selected: V?, onSelect: (V) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, T.p.menuBorder, RoundedCornerShape(12.dp))) {
        options.forEachIndexed { i, (value, label) ->
            if (i > 0) Box(Modifier.width(1.dp).height(40.dp).background(T.p.menuBorder))
            val sel = value == selected
            Box(
                Modifier.weight(1f).height(40.dp).background(if (sel) T.p.selected else Color.Transparent)
                    .press(role = Role.RadioButton, haptic = true, padX = (-4).dp, padY = (-4).dp) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = T.tab.copy(fontWeight = if (sel) androidx.compose.ui.text.font.FontWeight.Medium else null),
                    color = if (sel) T.p.fg else T.p.muted, maxLines = 1,
                )
            }
        }
    }
}

/** Accent colours as full circles; the chosen one gets a ring around it. */
@Composable
fun SwatchRow(selected: String, onSelect: (String) -> Unit) {
    val h = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ACCENTS.forEach { sw ->
            val sel = sw.key == selected
            val c = sw.on(T.p.isDark)
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .then(if (sel) Modifier.border(2.dp, c, CircleShape) else Modifier)
                    .clickable(role = Role.RadioButton) { Feel.tick(h); onSelect(sw.key) }
                    .semantics { contentDescription = sw.name },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(if (sel) 30.dp else 34.dp).clip(CircleShape).background(c))
            }
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 6.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Legend(vararg items: Pair<String, Color>) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (t, c) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dot(c); Text(t, style = T.monoSmall, color = T.p.muted)
            }
        }
    }
}

/** Hour labels under a bar. */
@Composable
fun HourAxis(labels: List<String> = listOf("00", "06", "12", "18", "24")) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, style = T.monoSmall, color = T.p.faint) }
    }
}

/**
 * A strip from [from] to [to]: away time in the accent, phone time in the foreground colour.
 * Time after [now] stays empty.
 */
@Composable
fun DayStrip(
    sessions: List<Session>,
    from: Long,
    to: Long,
    now: Long,
    modifier: Modifier = Modifier,
    height: Dp = 22.dp,
    showAway: Boolean = true,
) {
    val away = T.p.away
    val on = T.p.phone
    val empty = T.p.track
    Canvas(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(4.dp))) {
        val w = size.width
        val span = (to - from).toFloat()
        drawRect(empty.copy(alpha = 0.5f))
        val endX = ((minOf(now, to) - from) / span * w).coerceIn(0f, w)
        if (showAway) drawRect(away, size = Size(endX, size.height))
        for (s in sessions) {
            val a = ((s.start - from) / span * w).coerceIn(0f, w)
            val b = ((s.end - from) / span * w).coerceIn(0f, w)
            drawRect(on, topLeft = Offset(a, 0f), size = Size(maxOf(b - a, 1.5f), size.height))
        }
    }
}

/** A thin bar showing a share (0..1). */
@Composable
fun ShareBar(share: Float, color: Color = T.p.accent, modifier: Modifier = Modifier) {
    val bg = T.p.track
    Canvas(modifier.fillMaxWidth().height(3.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(bg, cornerRadius = r)
        drawRoundRect(color, size = Size(size.width * share.coerceIn(0f, 1f), size.height), cornerRadius = r)
    }
}

/** The app's real icon, or its first letter. */
@Composable
fun AppIcon(pkg: String?, label: String, size: Dp = 28.dp) {
    val ctx = LocalContext.current
    val bmp: ImageBitmap? = remember(pkg) {
        if (pkg == null) null else runCatching {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    if (bmp != null) {
        Image(bmp, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(8.dp)))
    } else {
        Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(T.p.selected), contentAlignment = Alignment.Center) {
            Text(label.take(1).uppercase(), style = T.mono, color = T.p.muted)
        }
    }
}

/** Two-line text row with a divider: used for lists like the timeline. */
@Composable
fun ListRow(
    leading: String?,
    title: String,
    sub: String?,
    trailing: String?,
    dot: Color? = null,
    icon: (@Composable () -> Unit)? = null,
    bar: Float? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (leading != null) Text(leading, style = T.mono, color = T.p.muted, modifier = Modifier.width(42.dp))
            if (dot != null) Dot(dot, 8.dp)
            icon?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = T.row, color = T.p.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub != null && sub.isNotBlank()) Text(sub, style = T.rowSub, color = T.p.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (bar != null) ShareBar(bar)
            }
            if (trailing != null) Text(trailing, style = T.monoValue, color = T.p.muted)
        }
        HDivider()
    }
}

@Composable
fun Note(text: String) {
    Text(text, style = T.rowSub, color = T.p.faint)
}

// ─── Dialogs ────────────────────────────────────────────────────────────────

@Composable
fun UDialog(onDismiss: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(T.p.menuBg)
                .border(1.dp, T.p.menuBorder, RoundedCornerShape(18.dp)).padding(vertical = 14.dp),
        ) {
            if (title != null) {
                Text(title, style = T.rowTitle, color = T.p.fg, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                Spacer(Modifier.height(6.dp))
            }
            content()
        }
    }
}

@Composable
fun <V> OptionDialog(title: String, options: List<Pair<V, String>>, selected: V?, onPick: (V) -> Unit, onDismiss: () -> Unit) {
    UDialog(onDismiss, title) {
        options.forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().height(48.dp).press(role = Role.RadioButton, haptic = true, padX = (-8).dp, padY = 0.dp) { onPick(value); onDismiss() }.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = T.row, color = if (value == selected) T.p.fg else T.p.body, modifier = Modifier.weight(1f))
                if (value == selected) Icon(UI.Tick, null, tint = T.p.accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun TextButtonU(text: String, onClick: () -> Unit, color: Color = T.p.accent, enabled: Boolean = true) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).press(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = T.button, color = if (enabled) color else T.p.faint) }
}

/** A full-width outlined button. */
@Composable
fun WideButton(text: String, onClick: () -> Unit, filled: Boolean = false, enabled: Boolean = true) {
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp))
            .then(if (filled && enabled) Modifier.background(T.p.accent) else Modifier.border(1.dp, T.p.menuBorder, RoundedCornerShape(25.dp)))
            .press(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = T.button, color = when { !enabled -> T.p.faint; filled -> T.p.onAccent; else -> T.p.fg })
    }
}

/** Single-line text input styled like the rest of the app. */
@Composable
fun UField(value: String, onChange: (String) -> Unit, placeholder: String, style: TextStyle = T.row) {
    Column {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = T.p.faint)
            BasicTextField(
                value = value, onValueChange = onChange, textStyle = style.copy(color = T.p.fg),
                cursorBrush = SolidColor(T.p.accent), singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        }
        HDivider()
    }
}
