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
    val Bg0 = Color(0xFF07090C)
    val Bg1 = Color(0xFF0E1218)
    val Card = Color(0xFF12161C)
    val CardHi = Color(0xFF181D25)
    val Line = Color(0x14FFFFFF)
    val LineHi = Color(0x24FFFFFF)
    val Text = Color(0xFFF3F5F8)
    val Dim = Color(0xFF8B95A5)
    val Faint = Color(0xFF566070)
    /** Accent colours the driver can choose from in Launcher settings. */
    val Accents = listOf(
        "Blue" to Color(0xFF3E9BFF), "Teal" to Color(0xFF2DD4BF), "Green" to Color(0xFF34D399),
        "Amber" to Color(0xFFFFB547), "Coral" to Color(0xFFFF6B6B), "Purple" to Color(0xFFA78BFA),
        "Pink" to Color(0xFFF472B6), "Silver" to Color(0xFFCBD5E1),
    )
    var Accent by mutableStateOf(Accents[0].second)
    val AccentSoft: Color get() = Accent.copy(alpha = .15f)
    val Green = Color(0xFF34D399)
    val Amber = Color(0xFFFFB547)
    val Red = Color(0xFFFF5A5F)

    val Radius = 28.dp
    val Shape = RoundedCornerShape(Radius)

    val background = Brush.radialGradient(
        0f to Color(0xFF141B26), 0.55f to Bg1, 1f to Bg0,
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
        .background(Brush.verticalGradient(listOf(lerpColor(color, Color.White, .025f), color)))
        .border(1.dp, Od.Line, shape)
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
)

/** Small capitals above a section or card. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = Od.Dim) =
    T(text.uppercase(), 12.sp, color, FontWeight.SemiBold, modifier, spacing = 1.6.sp)
