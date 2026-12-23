package io.github.opendrive.byd.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Screensaver looks, chosen in OpenDrive settings. */
val SAVER_STYLES = listOf("Clock", "Split", "Analog", "Minimal")

/**
 * The screensaver, in the look the driver chose: a large clock, a split screen with the weather and
 * the car, an analog clock, or a small clock on pure black. Weather and car details can be turned off,
 * the brightness set, and a soft glow in the accent colour added. Everything drifts slowly so nothing
 * stays in one place on the screen. A tap anywhere wakes the screen.
 */
@Composable
fun Screensaver(ui: Ui) {
    val s = ui.setup
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // only the analog clock has a seconds hand
    LaunchedEffect(s.saverStyle) { while (true) { now = System.currentTimeMillis(); delay(if (s.saverStyle == 2) 1_000 else 5_000) } }
    val bright = when (s.saverDim) { 0 -> .55f; 2 -> 1f; else -> .8f }
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        // how far everything may wander (less for the full-screen split look)
        val roam = if (s.saverStyle == 1) .03f else if (s.saverStyle == 3) .3f else .12f
        LaunchedEffect(roam) {
            while (true) {
                launch { dx.animateTo((Random.nextFloat() * 2 - 1) * w * roam, tween(30_000)) }
                dy.animateTo((Random.nextFloat() * 2 - 1) * h * roam, tween(30_000))
            }
        }
        if (s.saverGlow) Glow()
        Box(
            Modifier.fillMaxSize().alpha(bright).offset { IntOffset(dx.value.roundToInt(), dy.value.roundToInt()) },
            contentAlignment = Alignment.Center,
        ) {
            when (s.saverStyle) {
                1 -> SplitSaver(ui, now)
                2 -> AnalogSaver(ui, now)
                3 -> T(clockText(Date(now), s.clock24), 64.sp, Color.White.copy(alpha = .7f), FontWeight.Light)
                else -> ClockSaver(ui, now)
            }
        }
    }
}

/** A slow, soft light in the accent colour moving behind everything. */
@Composable
private fun Glow() {
    val t = rememberInfiniteTransition(label = "glow")
    val a by t.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(90_000, easing = LinearEasing), RepeatMode.Restart), label = "a")
    val accent = Od.Accent
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width * (.5f + .28f * cos(a)), size.height * (.5f + .22f * sin(a * 2)))
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .22f), Color.Transparent), c, size.minDimension * .75f), size.minDimension * .75f, c)
    }
}

private val White = Color.White

@Composable
private fun ClockSaver(ui: Ui, now: Long) {
    val s = ui.setup
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        T(clockText(Date(now), s.clock24), 170.sp, White, FontWeight.Thin, spacing = (-4).sp)
        T(SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(Date(now)), 26.sp, White.copy(alpha = .6f), FontWeight.Light)
        val chips = buildList<@Composable () -> Unit> {
            if (s.saverWeather) ui.weather?.let { wx -> add { SaverChip(weatherIcon(wx), "%.0f°  %s".format(wx.tempC, wx.words)) } }
                ?: ui.car.outsideTempC?.let { t -> add { SaverChip(Icons.Outlined.Thermostat, "%.0f°".format(t)) } }
            if (s.saverCar) {
                ui.car.batteryPct?.let { b -> add { SaverChip(Icons.Outlined.BatteryChargingFull, "%.0f%%".format(b) + (ui.car.evRangeKm?.let { "  ·  $it km" } ?: "")) } }
                ui.car.fuelPct?.let { f -> add { SaverChip(Icons.Outlined.LocalGasStation, "%.0f%%".format(f) + (ui.car.fuelRangeKm?.let { "  ·  $it km" } ?: "")) } }
            }
            if (s.saverMedia) ui.media.title?.let { t -> add { SaverChip(Icons.Outlined.MusicNote, t) } }
        }
        if (chips.isNotEmpty()) {
            Spacer(Modifier.height(34.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { chips.forEach { it() } }
        }
    }
}

@Composable
private fun SaverChip(icon: ImageVector, text: String) {
    Row(
        Modifier.clip(CircleShape).background(White.copy(alpha = .08f)).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = White.copy(alpha = .75f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        T(text, 19.sp, White.copy(alpha = .8f), modifier = Modifier.widthIn(max = 360.dp))
    }
}

/** Large time and date on the left; the weather and the car in two quiet cards on the right. */
@Composable
private fun SplitSaver(ui: Ui, now: Long) {
    val s = ui.setup
    Row(Modifier.fillMaxSize().padding(horizontal = 90.dp, vertical = 70.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1.2f)) {
            T(clockText(Date(now), s.clock24), 150.sp, White, FontWeight.Thin, spacing = (-4).sp)
            T(SimpleDateFormat("EEEE", Locale.ENGLISH).format(Date(now)), 30.sp, White.copy(alpha = .75f), FontWeight.Light)
            T(SimpleDateFormat("d MMMM", Locale.ENGLISH).format(Date(now)), 30.sp, White.copy(alpha = .45f), FontWeight.Light)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            val wx = ui.weather
            if (s.saverWeather && wx != null) SaverCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(weatherIcon(wx), null, tint = Od.Accent, modifier = Modifier.size(64.dp))
                    Spacer(Modifier.width(22.dp))
                    Column(Modifier.weight(1f)) {
                        T("%.0f°".format(wx.tempC), 54.sp, White, FontWeight.Light)
                        T(wx.words + (wx.place?.let { "  ·  $it" } ?: ""), 18.sp, White.copy(alpha = .6f))
                    }
                    if (wx.highC != null && wx.lowC != null) Column(horizontalAlignment = Alignment.End) {
                        T("H %.0f°".format(wx.highC), 18.sp, White.copy(alpha = .75f))
                        T("L %.0f°".format(wx.lowC), 18.sp, White.copy(alpha = .45f))
                    }
                }
            }
            val c = ui.car
            if (s.saverCar && (c.batteryPct != null || c.fuelPct != null)) SaverCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    c.batteryPct?.let { SaverBar(Icons.Outlined.BatteryChargingFull, it, c.evRangeKm, Od.Green) }
                    c.fuelPct?.let { SaverBar(Icons.Outlined.LocalGasStation, it, c.fuelRangeKm, Od.Amber) }
                }
            }
            if (s.saverMedia) ui.media.title?.let { t -> SaverCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.MusicNote, null, tint = Od.Accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        T(t, 20.sp, White)
                        ui.media.artist?.let { T(it, 16.sp, White.copy(alpha = .55f)) }
                    }
                }
            } }
        }
    }
}

@Composable
private fun SaverCard(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(White.copy(alpha = .06f)).padding(26.dp)) { content() }

@Composable
private fun SaverBar(icon: ImageVector, pct: Float, km: Int?, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = White.copy(alpha = .7f), modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(White.copy(alpha = .1f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((pct / 100f).coerceIn(0f, 1f)).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(16.dp))
        T("%.0f%%".format(pct) + (km?.let { "  $it km" } ?: ""), 18.sp, White.copy(alpha = .8f), modifier = Modifier.widthIn(min = 120.dp))
    }
}

/** An analog clock face with the date and the weather underneath. */
@Composable
private fun AnalogSaver(ui: Ui, now: Long) {
    val s = ui.setup
    val cal = remember(now) { Calendar.getInstance().apply { timeInMillis = now } }
    val accent = Od.Accent
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(420.dp)) {
            val r = size.minDimension / 2; val c = center
            drawCircle(White.copy(alpha = .05f), r, c)
            for (i in 0 until 60) {
                val ang = Math.toRadians(i * 6.0 - 90).toFloat()
                val long = i % 5 == 0
                val a = r * (if (long) .84f else .9f); val b = r * .95f
                drawLine(White.copy(alpha = if (long) .7f else .25f), Offset(c.x + a * cos(ang), c.y + a * sin(ang)),
                    Offset(c.x + b * cos(ang), c.y + b * sin(ang)), strokeWidth = if (long) 5f else 2f, cap = StrokeCap.Round)
            }
            fun hand(turn: Float, len: Float, width: Float, color: Color) {
                val ang = Math.toRadians(turn * 360.0 - 90).toFloat()
                drawLine(color, c, Offset(c.x + r * len * cos(ang), c.y + r * len * sin(ang)), strokeWidth = width, cap = StrokeCap.Round)
            }
            val sec = cal.get(Calendar.SECOND); val min = cal.get(Calendar.MINUTE) + sec / 60f; val hr = cal.get(Calendar.HOUR) + min / 60f
            hand(hr / 12f, .5f, 14f, White.copy(alpha = .9f))
            hand(min / 60f, .76f, 9f, White.copy(alpha = .9f))
            hand(sec / 60f, .82f, 3f, accent)
            drawCircle(accent, 10f, c)
        }
        Spacer(Modifier.height(26.dp))
        T(SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(Date(now)), 26.sp, White.copy(alpha = .65f), FontWeight.Light)
        if (s.saverWeather) ui.weather?.let { wx ->
            Spacer(Modifier.height(16.dp))
            SaverChip(weatherIcon(wx), "%.0f°  %s".format(wx.tempC, wx.words))
        }
    }
}
