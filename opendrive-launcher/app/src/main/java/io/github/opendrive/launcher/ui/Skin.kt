package io.github.opendrive.launcher.ui

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class Style { GLASS, CLEAR, SOLID, OUTLINE, HUD, BRUTAL }
enum class FontKind { SANS, SERIF, MONO }
enum class GaugeStyle { ARC, RING, NEEDLE, SEGMENT, DIGITAL }
enum class Wall { MESH, SYNTH, CARBON, VIGNETTE, SCAN, PAPER, AURORA, DOTS, HEX, CONFETTI, TOPO }

/** One full app theme: wallpaper, panel material, shapes, type and gauge style. List in Skins.kt. */
data class Skin(
    val id: String,
    val name: String,
    val apple: Boolean,
    val light: Boolean,
    val style: Style,
    val corner: Int,
    val cut: Boolean,
    val font: FontKind,
    val gauge: GaugeStyle,
    val caps: Boolean,
    val glow: Int,
    val border: Float,
    val wall: Wall,
    val wallColors: List<Color>,
    val bg: Color, val panel: Color, val line: Color, val ink: Color, val dim: Color,
    val acc: Color, val on: Color, val warm: Color, val cool: Color, val ok: Color,
) {
    val isGlass get() = style == Style.GLASS || style == Style.CLEAR
}

/** The current theme. Reading these inside a composable recomposes it when the theme changes. */
object C {
    var skin by mutableStateOf(Skins.all.first())

    val Bg get() = skin.bg
    val Panel get() = skin.panel
    val Line get() = skin.line
    val Text get() = skin.ink
    val Dim get() = skin.dim
    val Accent get() = skin.acc
    val OnAccent get() = skin.on
    val Warm get() = skin.warm
    val Cool get() = skin.cool
    val Ok get() = skin.ok

    fun shape(corner: Dp = skin.corner.dp): CornerBasedShape =
        if (skin.cut) CutCornerShape(corner * 0.6f) else RoundedCornerShape(corner)

    val Shape get() = shape()
    val Small get() = shape((skin.corner * 0.6f).coerceAtLeast(if (skin.corner == 0) 0f else 8f).dp)

    /** Background for round buttons and chips. */
    val Button: Color
        get() = when (skin.style) {
            Style.BRUTAL -> Color.White
            Style.OUTLINE, Style.HUD -> skin.acc.copy(alpha = 0.10f)
            else -> skin.ink.copy(alpha = if (skin.light) 0.08f else 0.12f)
        }

    val Family: FontFamily
        get() = when (skin.font) {
            FontKind.SANS -> FontFamily.SansSerif
            FontKind.SERIF -> FontFamily.Serif
            FontKind.MONO -> FontFamily.Monospace
        }

    fun label(s: String) = if (skin.caps) s.uppercase() else s

    /** Neon glow for themes that have one; a soft dark shadow for clear glass. */
    fun shadow(color: Color = skin.acc): Shadow? = when (skin.glow) {
        1 -> Shadow(color.copy(alpha = 0.75f), Offset.Zero, 18f)
        2 -> Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1.5f), 6f)
        else -> null
    }
}

@Composable
fun OpenDriveTheme(content: @Composable () -> Unit) {
    val s = C.skin
    val f = C.Family
    val sh = C.shadow(s.ink)
    fun t(size: Int, w: FontWeight, ls: Double = 0.0) =
        TextStyle(fontFamily = f, fontSize = size.sp, fontWeight = w, letterSpacing = ls.sp, shadow = sh, color = s.ink)
    val type = Typography(
        displayLarge = t(96, if (s.font == FontKind.SANS) FontWeight.SemiBold else FontWeight.Normal, -3.0),
        headlineMedium = t(30, FontWeight.SemiBold),
        titleLarge = t(22, FontWeight.SemiBold),
        titleMedium = t(18, FontWeight.Medium),
        bodyLarge = t(17, FontWeight.Normal),
        bodyMedium = t(15, FontWeight.Normal),
        labelLarge = t(15, FontWeight.Medium, 0.3),
        labelMedium = t(13, FontWeight.Medium, if (s.caps) 1.4 else 0.4),
    )
    val scheme = if (s.light) {
        lightColorScheme(
            primary = s.acc, onPrimary = s.on, background = s.bg, onBackground = s.ink,
            surface = s.bg, onSurface = s.ink, surfaceVariant = s.panel, onSurfaceVariant = s.dim,
            outline = s.line, secondaryContainer = s.acc.copy(alpha = 0.18f), onSecondaryContainer = s.ink,
        )
    } else {
        darkColorScheme(
            primary = s.acc, onPrimary = s.on, background = s.bg, onBackground = s.ink,
            surface = s.bg, onSurface = s.ink, surfaceVariant = s.panel, onSurfaceVariant = s.dim,
            outline = s.line, secondaryContainer = s.acc.copy(alpha = 0.18f), onSecondaryContainer = s.ink,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
