package io.github.opendrive.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shape for round buttons: circles, or chamfered / squared for the themes that want hard edges. */
val BtnShape: CornerBasedShape
    get() = when {
        C.skin.cut -> CutCornerShape(28)
        C.skin.corner <= 8 -> RoundedCornerShape(C.skin.corner.dp)
        else -> CircleShape
    }

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = C.Dim) {
    Text(C.label(text), modifier, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun RoundButton(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
    size: Dp = 56.dp,
    selected: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null,
) {
    Box(
        Modifier
            .size(size)
            .alpha(if (enabled) 1f else .35f)
            .chip(BtnShape, selected)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(size * .46f), tint = tint ?: if (selected) C.OnAccent else C.Text)
    }
}

/** A labelled toggle tile, e.g. "Lock", "Front defrost". */
@Composable
fun Tile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val ink = if (active) C.OnAccent else C.Text
    Column(
        modifier
            .defaultMinSize(minHeight = 84.dp)
            .alpha(if (enabled) 1f else .38f)
            .chip(C.Small, active)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = ink)
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (value != null) Text(value, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = .7f), maxLines = 1)
    }
}

/** Level 0..max shown as dots; tapping steps through the levels. */
@Composable
fun LevelTile(
    icon: ImageVector,
    label: String,
    level: Int?,
    max: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLevel: (Int) -> Unit,
) {
    val lv = level ?: 0
    val active = lv > 0
    val ink = if (active) C.OnAccent else C.Text
    Column(
        modifier
            .defaultMinSize(minHeight = 84.dp)
            .alpha(if (enabled) 1f else .38f)
            .chip(C.Small, active)
            .clickable(enabled = enabled) { onLevel((lv + 1) % (max + 1)) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(26.dp), tint = ink)
            Spacer(Modifier.weight(1f))
            repeat(max) { i ->
                Box(Modifier.padding(start = 4.dp).size(7.dp).clip(BtnShape).background(if (i < lv) ink else ink.copy(alpha = .25f)))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Segmented(
    options: List<String>,
    selected: Int?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier.alpha(if (enabled) 1f else .38f).chip(C.Small).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(C.Small)
                    .background(if (on) C.Accent else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(C.label(o), style = MaterialTheme.typography.labelLarge, color = if (on) C.OnAccent else C.Text, maxLines = 1)
            }
        }
    }
}

/** A horizontal level meter (battery, fuel). Segmented for the retro/racing themes. */
@Composable
fun Meter(fraction: Float?, color: Color, modifier: Modifier = Modifier) {
    val f = (fraction ?: 0f).coerceIn(0f, 1f)
    val segmented = C.skin.gauge == GaugeStyle.SEGMENT || C.skin.gauge == GaugeStyle.DIGITAL
    val track = C.Text.copy(alpha = .12f)
    val r = if (C.skin.corner <= 8 || C.skin.cut) 2.dp else 6.dp
    Canvas(modifier.fillMaxWidth().height(if (segmented) 14.dp else 10.dp)) {
        val rad = CornerRadius(r.toPx())
        if (segmented) {
            val n = 20; val gap = 3.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
            for (i in 0 until n) {
                val lit = (i + .5f) / n <= f
                drawRoundRect(if (lit) color else track, Offset(i * (w + gap), 0f), Size(w, size.height), rad)
            }
        } else {
            drawRoundRect(track, cornerRadius = rad)
            if (f > 0f) drawRoundRect(
                Brush.horizontalGradient(listOf(color.copy(alpha = .75f), color)),
                size = Size(size.width * f, size.height), cornerRadius = rad,
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        C.label(text), modifier.padding(bottom = 12.dp),
        style = MaterialTheme.typography.titleMedium, color = C.Text, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun PageHeader(title: String, onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            RoundButton(Ic.Back, "Back", onBack, size = 48.dp)
            Spacer(Modifier.width(14.dp))
        }
        Text(
            C.label(title), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium,
            color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        trailing()
    }
}

/** Text that wraps big numbers in the theme's glow. */
@Composable
fun BigNumber(text: String, size: Int, modifier: Modifier = Modifier, color: Color = C.Text, weight: FontWeight? = null) {
    Text(
        text, modifier,
        style = MaterialTheme.typography.displayLarge.copy(
            fontSize = size.sp, lineHeight = size.sp, letterSpacing = (-size / 32f).sp,
            shadow = C.shadow(if (C.skin.glow == 1) C.Accent else C.Text),
        ),
        color = color, fontWeight = weight, maxLines = 1,
    )
}

/** Small pill used for status ("Live · BYD", gear letters...). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = C.Text, fill: Color = C.Button) {
    Box(
        modifier
            .clip(BtnShape)
            .background(fill)
            .then(if (C.skin.style == Style.BRUTAL) Modifier.border(2.dp, C.Line, BtnShape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Text(C.label(text), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1) }
}
