package io.github.opendrive.byd.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** OpenDrive's one look: graphite glass-free surfaces, hairline borders, one blue accent. */
object Od {
    /** Light (day) or dark (night) palette; follows the car's day/night mode unless the driver picks one. */
    var light by mutableStateOf(false)
    /** The Simple style: flat plain colours, no shading, no outlines, smaller corners. */
    var simple by mutableStateOf(false)
    /** Background: 0 soft gradient, 1 plain, 2 pure black at night / pure white by day. */
    var backdrop by mutableStateOf(0)
    private fun pick(day: Long, night: Long) = Color(if (light) day else night)

    val Bg0: Color get() = if (simple) pick(0xFFFFFFFF, 0xFF000000) else pick(0xFFE6EAF0, 0xFF07090C)
    val Bg1: Color get() = if (simple) pick(0xFFFFFFFF, 0xFF000000) else pick(0xFFF2F4F7, 0xFF0E1218)
    /** Cards let a wallpaper show through a little. */
    private val see: Float get() = if (backdrop == 3) .84f else 1f
    val Card: Color get() = (if (simple) pick(0xFFF3F3F3, 0xFF141414) else pick(0xFFFFFFFF, 0xFF12161C)).copy(alpha = see)
    val CardHi: Color get() = if (simple) pick(0xFFE9E9E9, 0xFF1E1E1E) else pick(0xFFEDF0F4, 0xFF181D25)
    /** The dock along the bottom: a shade apart from the screen, like a taskbar. */
    val DockBg: Color get() = if (backdrop == 3) pick(0xFFF7F8FA, 0xFF05070A).copy(alpha = .88f) else if (backdrop == 2) pick(0xFFF4F4F4, 0xFF0B0B0B) else if (simple) pick(0xFFF3F3F3, 0xFF101010) else pick(0xFFF7F8FA, 0xFF05070A)
    val Line: Color get() = if (simple) Color.Transparent else pick(0x1A0E1218, 0x14FFFFFF)
    val LineHi: Color get() = pick(0x2E0E1218, 0x24FFFFFF)
    val Text: Color get() = pick(0xFF0E1218, 0xFFF3F5F8)
    val Dim: Color get() = pick(0xFF5B6474, 0xFF8B95A5)
    val Faint: Color get() = pick(0xFF98A1B0, 0xFF566070)

    /** Accent colours the driver can choose from in Launcher settings. */
    val Accents = listOf(
        "Blue" to Color(0xFF3E9BFF), "Teal" to Color(0xFF2DD4BF), "Green" to Color(0xFF34D399),
        "Amber" to Color(0xFFFFB547), "Coral" to Color(0xFFFF6B6B), "Purple" to Color(0xFFA78BFA),
        "Pink" to Color(0xFFF472B6), "Silver" to Color(0xFFCBD5E1),
    )
    /**
     * Screen size choices. The layout is first fitted to the screen (see [DESIGN_W]), so it looks
     * the same on any car; these then make everything smaller or larger.
     */
    val Sizes = listOf("Very small" to .78f, "Small" to .88f, "Normal" to 1f, "Large" to 1.14f, "Very large" to 1.3f)
    /** The screen the layout is designed and tested for, in dp: 1920 x 1080 pixels at 1.5x. */
    const val DESIGN_W = 1280f
    const val DESIGN_H = 720f

    var Accent by mutableStateOf(Accents[0].second)
    val AccentSoft: Color get() = Accent.copy(alpha = .15f)
    /** Text and icons drawn on the accent: dark on light accents (Silver, Amber), white on the others. */
    val OnAccent: Color get() = if (Accent.red * .299f + Accent.green * .587f + Accent.blue * .114f > .62f) Color(0xFF0E1218) else Color.White
    val Green = Color(0xFF34D399)
    val Amber = Color(0xFFFFB547)
    val Red = Color(0xFFFF5A5F)

    val Radius: Dp get() = if (simple) 16.dp else 28.dp
    val Shape get() = RoundedCornerShape(Radius)

    val background: Brush get() = if (backdrop == 2) androidx.compose.ui.graphics.SolidColor(pick(0xFFFFFFFF, 0xFF000000))
    else if (simple || backdrop == 1) androidx.compose.ui.graphics.SolidColor(Bg0) else Brush.radialGradient(
        if (light) listOf(Color(0xFFFFFFFF), Color(0xFFF2F4F7), Color(0xFFE3E7ED))
        else listOf(Color(0xFF141B26), Color(0xFF0E1218), Color(0xFF07090C)),
        center = androidx.compose.ui.geometry.Offset(900f, -200f), radius = 2200f,
    )
}

/** A rounded graphite panel with a hairline border; pressing it dips it slightly. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = Od.Card,
    radius: Dp = Od.Radius,
    pad: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    var m = modifier
        .scale(if (pressed) 0.98f else 1f)
        .clip(shape)
        .then(
            if (Od.simple) Modifier.background(color)
            else Modifier.background(Brush.verticalGradient(listOf(lerpColor(color, Color.White, .025f), color))).border(1.dp, Od.Line, shape),
        )
    if (onClick != null) m = m.clickable(interactionSource = src, indication = null, onClick = onClick)
    Box(m.padding(pad), content = content)
}

fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha,
)

@Composable
fun T(
    text: String,
    size: TextUnit = 16.sp,
    color: Color = Od.Text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    spacing: TextUnit = TextUnit.Unspecified,
) = Text(
    text, modifier = modifier, color = color, fontSize = size, fontWeight = weight,
    maxLines = lines, overflow = TextOverflow.Ellipsis, letterSpacing = spacing,
    // reports text that does not fit, so the automatic test can list every cut label
    onTextLayout = { if (it.hasVisualOverflow) android.util.Log.w("OpenDriveCut", text) },
)

/** Small capitals above a section or card. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = Od.Dim) =
    T(text.uppercase(), 12.sp, color, FontWeight.SemiBold, modifier, spacing = 1.6.sp)
