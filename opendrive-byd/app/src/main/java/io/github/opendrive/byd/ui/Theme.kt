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
import androidx.compose.runtime.mutableIntStateOf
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
    /** The Clean look: Simple's flat surfaces on its own quiet colours, with a side bar and large icons. */
    var clean by mutableStateOf(false)
    /** Background: 0 soft gradient, 1 plain, 2 pure black at night / pure white by day. */
    var backdrop by mutableIntStateOf(0)
    private fun pick(day: Long, night: Long) = Color(if (light) day else night)

    /**
     * A colour theme: the screen, cards and dock in one family of colours, for night and for day.
     * Night is a soft slate, not black, so the screen is easy to read; day is clean and bright.
     */
    class Palette(
        val name: String, val swatch: Long,
        val nBg: Long, val nCard: Long, val nHi: Long, val nDock: Long, val nGlow: List<Long>,
        val dBg: Long, val dCard: Long, val dHi: Long, val dDock: Long, val dGlow: List<Long>,
    )
    val Palettes = listOf(
        Palette("Graphite", 0xFF3A4352,
            0xFF1B2029, 0xFF262D38, 0xFF2F3744, 0xFF151A21, listOf(0xFF2C3544, 0xFF1F252F, 0xFF171C24),
            0xFFEEF1F5, 0xFFFFFFFF, 0xFFE6EAF0, 0xFFFAFBFC, listOf(0xFFFFFFFF, 0xFFF0F3F7, 0xFFE2E7EE)),
        Palette("Ocean", 0xFF1F5FA8,
            0xFF13233A, 0xFF1C3150, 0xFF263E61, 0xFF0F1C2E, listOf(0xFF234370, 0xFF172C48, 0xFF101E33),
            0xFFE8F1FB, 0xFFFFFFFF, 0xFFDBE8F7, 0xFFF5F9FE, listOf(0xFFFFFFFF, 0xFFE8F1FC, 0xFFD3E4F7)),
        Palette("Forest", 0xFF2E7D5B,
            0xFF15261F, 0xFF1E352A, 0xFF284437, 0xFF101D17, listOf(0xFF254B3B, 0xFF193227, 0xFF11211A),
            0xFFEAF4EE, 0xFFFFFFFF, 0xFFDCEDE3, 0xFFF6FBF8, listOf(0xFFFFFFFF, 0xFFEAF5EE, 0xFFD5EADD)),
        Palette("Plum", 0xFF6E4BB5,
            0xFF211A33, 0xFF2D2445, 0xFF392F56, 0xFF19142A, listOf(0xFF3F2F63, 0xFF2A2143, 0xFF1C1630),
            0xFFF2EDF9, 0xFFFFFFFF, 0xFFE8E0F4, 0xFFFAF7FD, listOf(0xFFFFFFFF, 0xFFF3EEFA, 0xFFE4DAF3)),
        Palette("Sunset", 0xFFD9774A,
            0xFF2A1D1A, 0xFF382723, 0xFF45322C, 0xFF211714, listOf(0xFF5A372C, 0xFF37251F, 0xFF241915),
            0xFFFBF1EA, 0xFFFFFFFF, 0xFFF4E4D9, 0xFFFEF8F4, listOf(0xFFFFFFFF, 0xFFFCF1E9, 0xFFF6DFCF)),
    )
    /** The colour theme the driver chose (Graphite unless changed). */
    var palette by mutableIntStateOf(0)
    private val P: Palette get() = Palettes[palette.coerceIn(0, Palettes.lastIndex)]

    val Bg0: Color get() = if (clean) pick(0xFFF1F3F7, 0xFF0D0F14) else if (simple) pick(0xFFFFFFFF, 0xFF121418) else pick(P.dBg, P.nBg)
    val Bg1: Color get() = if (clean) Bg0 else if (simple) pick(0xFFFFFFFF, 0xFF121418) else lerpColor(pick(P.dBg, P.nBg), pick(P.dCard, P.nCard), .4f)
    /** Cards let a wallpaper show through a little. */
    private val see: Float get() = if (backdrop == 3) (if (light) .88f else .80f) else 1f
    val Card: Color get() = (if (clean) pick(0xFFFFFFFF, 0xFF1C1F27) else if (simple) pick(0xFFF3F4F6, 0xFF1D2026) else pick(P.dCard, P.nCard)).copy(alpha = see)
    val CardHi: Color get() = if (clean) pick(0xFFE6E9EF, 0xFF2C303A) else if (simple) pick(0xFFE8EAED, 0xFF272B32) else pick(P.dHi, P.nHi)
    /** The dock along the bottom: a shade apart from the screen, like a taskbar. */
    val DockBg: Color get() = when {
        backdrop == 3 -> pick(P.dDock, P.nDock).copy(alpha = if (light) .90f else .86f)
        backdrop == 2 -> pick(0xFFF4F4F4, 0xFF0B0B0B)
        clean -> pick(0xFFE4E8EF, 0xFF07080B)
        simple -> pick(0xFFF3F4F6, 0xFF16181C)
        else -> pick(P.dDock, P.nDock)
    }
    /** The instrument panels (drive, energy, the car): the theme's own colours, lit from above. */
    val Instrument: Brush get() = if (simple) androidx.compose.ui.graphics.SolidColor(CardHi)
        else if (light) Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(P.dHi)))
        else Brush.verticalGradient(listOf(Color(P.nHi), Color(P.nCard)))
    val Line: Color get() = if (simple) Color.Transparent else pick(0x1F0F172A, 0x1AFFFFFF)
    val LineHi: Color get() = pick(0x330F172A, 0x2EFFFFFF)
    val Text: Color get() = pick(0xFF0F172A, 0xFFF5F7FA)
    val Dim: Color get() = pick(0xFF4B5563, 0xFFB0B9C6)
    val Faint: Color get() = pick(0xFF8A94A3, 0xFF7C8796)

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

    val Radius: Dp get() = if (clean) 24.dp else if (simple) 16.dp else 28.dp
    val Shape get() = RoundedCornerShape(Radius)

    val background: Brush get() = if (backdrop == 2) androidx.compose.ui.graphics.SolidColor(pick(0xFFFFFFFF, 0xFF000000))
    else if (clean && backdrop == 0) Brush.linearGradient(
        if (light) listOf(Color(0xFFE3ECFA), Color(0xFFF3F5F9), Color(0xFFECE9F6)) else listOf(Color(0xFF17263F), Color(0xFF0F131C), Color(0xFF1A1730)),
    )
    else if (simple || backdrop == 1) androidx.compose.ui.graphics.SolidColor(Bg0) else Brush.radialGradient(
        (if (light) P.dGlow else P.nGlow).map { Color(it) },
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
    text, modifier = modifier, color = color, fontSize = size,
    // thin numbers are hard to read at a glance: Clean never uses them
    fontWeight = if (Od.clean && weight < FontWeight.Normal) FontWeight.Medium else weight,
    maxLines = lines, overflow = TextOverflow.Ellipsis, letterSpacing = spacing,
    // reports text that does not fit, so the automatic test can list every cut label
    onTextLayout = { if (it.hasVisualOverflow) android.util.Log.w("OpenDriveCut", text) },
)

/** Small capitals above a section or card. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = Od.Dim) =
    if (Od.clean) T(text, 16.sp, color, FontWeight.SemiBold, modifier)
    else T(text.uppercase(), 12.sp, color, FontWeight.SemiBold, modifier, spacing = 1.6.sp)
