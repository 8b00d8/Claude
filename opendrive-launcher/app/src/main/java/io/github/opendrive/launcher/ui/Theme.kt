package io.github.opendrive.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One colour theme. Generated list in Themes.kt (from tools/themes.py). */
data class AppTheme(
    val id: String,
    val name: String,
    val finish: Boolean, // the "Finishes" group: product-style metal and glass looks
    val light: Boolean,
    val radius: Int,
    val glass: Boolean,
    val wall: List<Color>,
    val bg: Color, val top: Color, val card: Color, val hi: Color, val line: Color,
    val ink: Color, val dim: Color, val faint: Color,
    val acc: Color, val on: Color, val cool: Color, val warm: Color, val fuel: Color,
)

/** Current theme colours. Reading them inside a composable recomposes it when the theme changes. */
object C {
    var theme by mutableStateOf(Themes.all.first())

    val Bg get() = theme.bg
    val BgTop get() = theme.top
    val Card get() = theme.card
    val CardHi get() = theme.hi
    val Stroke get() = theme.line
    val Text get() = theme.ink
    val Dim get() = theme.dim
    val Faint get() = theme.faint
    val Accent get() = theme.acc
    val OnAccent get() = theme.on
    val Cool get() = theme.cool
    val Warm get() = theme.warm
    val Fuel get() = theme.fuel
    val Radius get() = theme.radius.dp
    /** Background for round buttons and chips: a faint tint on light themes, a raised card on dark ones. */
    val Button get() = if (theme.light) theme.ink.copy(alpha = 0.07f) else theme.hi
}

private val type = Typography(
    displayLarge = TextStyle(fontSize = 96.sp, fontWeight = FontWeight.Light, letterSpacing = (-3).sp),
    headlineMedium = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp),
)

@Composable
fun OpenDriveTheme(content: @Composable () -> Unit) {
    val t = C.theme
    val scheme = if (t.light) {
        lightColorScheme(
            primary = t.acc, onPrimary = t.on, background = t.bg, onBackground = t.ink,
            surface = t.hi, onSurface = t.ink, surfaceVariant = t.hi, onSurfaceVariant = t.dim,
            outline = t.line, secondaryContainer = t.acc.copy(alpha = 0.18f), onSecondaryContainer = t.ink,
        )
    } else {
        darkColorScheme(
            primary = t.acc, onPrimary = t.on, background = t.bg, onBackground = t.ink,
            surface = t.card, onSurface = t.ink, surfaceVariant = t.hi, onSurfaceVariant = t.dim,
            outline = t.line, secondaryContainer = t.acc.copy(alpha = 0.18f), onSecondaryContainer = t.ink,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}

/** Screen background: a soft wallpaper for glass themes, otherwise a gentle top-to-bottom fade. */
val Backdrop: Brush
    get() = C.theme.wall.takeIf { it.size >= 2 }?.let { Brush.linearGradient(it) }
        ?: Brush.verticalGradient(listOf(C.BgTop, C.Bg))

/** Rounded glass-like panel used for every block on the home screen. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(C.Radius)
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(C.CardHi, C.Card)))
            .border(BorderStroke(1.dp, C.Stroke), shape)
            .padding(padding),
        content = content,
    )
}
