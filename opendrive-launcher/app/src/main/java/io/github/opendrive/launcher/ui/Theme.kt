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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object C {
    val Bg = Color(0xFF07090D)
    val BgTop = Color(0xFF0E1420)
    val Card = Color(0xFF10151D)
    val CardHi = Color(0xFF161D28)
    val Stroke = Color(0xFF1F2733)
    val Text = Color(0xFFF2F5F8)
    val Dim = Color(0xFF8A96A8)
    val Faint = Color(0xFF4A5566)
    val Accent = Color(0xFF3DDC97)
    val Cool = Color(0xFF4FC3F7)
    val Warm = Color(0xFFFF7A59)
    val Fuel = Color(0xFFFFC857)
}

private val scheme = darkColorScheme(
    primary = C.Accent, onPrimary = Color.Black,
    background = C.Bg, onBackground = C.Text,
    surface = C.Card, onSurface = C.Text,
    surfaceVariant = C.CardHi, onSurfaceVariant = C.Dim,
    outline = C.Stroke,
)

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
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}

val Backdrop = Brush.verticalGradient(listOf(C.BgTop, C.Bg))

/** Rounded glass-like panel used for every block on the home screen. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(C.CardHi, C.Card)))
            .border(BorderStroke(1.dp, C.Stroke), shape)
            .padding(padding),
        content = content,
    )
}
