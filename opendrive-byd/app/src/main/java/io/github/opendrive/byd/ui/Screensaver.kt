package io.github.opendrive.byd.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The screensaver: a dim clock on black, with the date and the car's charge, fuel and range.
 * It drifts slowly around the screen so nothing stays in one place. A tap anywhere wakes the screen.
 */
@Composable
fun Screensaver(ui: Ui) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val h24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        // how far the clock may wander from the centre, in pixels
        val roamX = constraints.maxWidth * 0.22f
        val roamY = constraints.maxHeight * 0.20f
        LaunchedEffect(roamX, roamY) {
            while (true) {
                launch { dx.animateTo(Random.nextFloat() * 2 * roamX - roamX, tween(20_000)) }
                dy.animateTo(Random.nextFloat() * 2 * roamY - roamY, tween(20_000))
                delay(10_000)
            }
        }
        val c = ui.car
        val moving = (c.speedKmh ?: 0f) >= 3f
        val bits = buildList {
            if (moving) add("%.0f km/h".format(c.speedKmh))
            c.batteryPct?.let { add("%.0f%%".format(it) + (c.evRangeKm?.let { r -> "  $r km" } ?: "")) }
            c.fuelPct?.let { add("Fuel %.0f%%".format(it) + (c.fuelRangeKm?.let { r -> "  $r km" } ?: "")) }
            c.outsideTempC?.let { add("%.0f°".format(it)) }
        }
        Column(
            Modifier.offset { IntOffset(dx.value.roundToInt(), dy.value.roundToInt()) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            T(
                SimpleDateFormat(if (h24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now)),
                150.sp, Color.White.copy(alpha = .78f), FontWeight.ExtraLight, spacing = (-3).sp,
            )
            T(SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(Date(now)), 24.sp, Color.White.copy(alpha = .45f))
            if (bits.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                T(bits.joinToString("   ·   "), 20.sp, Color.White.copy(alpha = .38f))
            }
        }
    }
}
