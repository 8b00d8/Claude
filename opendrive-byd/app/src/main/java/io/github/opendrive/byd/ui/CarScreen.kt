package io.github.opendrive.byd.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.vehicle.Ctl
import io.github.opendrive.byd.vehicle.Trip
import io.github.opendrive.byd.vehicle.TripTracker
import io.github.opendrive.byd.vehicle.VehicleState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The car, in one place. On the left, a dark instrument cluster: a lit speedometer with the gear,
 * the turn signals, the steering wheel, acceleration and braking, battery and fuel, and this trip.
 * On the right, the car seen from above (doors, tyres, lights, lock), then energy, climate, earlier
 * trips and every value the car reports. Only what this car actually reports is shown.
 */
@Composable
fun CarScreen(ui: Ui, a: Actions) {
    val c = ui.car
    // turn signals blink together everywhere on the page
    var blink by remember { mutableStateOf(true) }
    val signalling = (c[Ctl.TURN_LEFT] ?: 0) == 1 || (c[Ctl.TURN_RIGHT] ?: 0) == 1
    LaunchedEffect(signalling) { while (signalling) { blink = !blink; kotlinx.coroutines.delay(420) }; blink = true }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Cockpit(c, blink, Modifier.weight(1.45f).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            TopView(c, blink)
            Tyres(c)
            Energy(c)
            SeatCard(ui, a)
            LeaveCar(c, a)
            Parking(c)
            Comfort(c, a)
            Windows(c, a)
            Roof(c, a)
            Climate(c, ui)
            Body(c)
            Trips()
            AllData(c)
            Spacer(Modifier.height(6.dp))
        }
    }
}

internal val Ink: Color get() = Od.Text
internal val InkDim: Color get() = Od.Text.copy(alpha = .62f)
internal val InkFaint: Color get() = Od.Text.copy(alpha = .26f)
internal val Cyan = Color(0xFF22D3EE)
internal val Violet = Color(0xFF8B5CF6)
internal val Signal = Color(0xFF34D399)

/** The instrument cluster: always dark, like the car's own. */
@Composable
private fun Cockpit(c: VehicleState, blink: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(Od.Radius)
    Box(
        modifier.clip(shape)
            .background(Od.Instrument)
            .border(1.dp, Od.Line, shape)
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("Drive", color = InkDim)
                Spacer(Modifier.weight(1f))
                if (c.source != VehicleState.Source.BYD) T(if (c.source == VehicleState.Source.DEMO) "Demo values" else "No data from the car", 13.sp, Od.Amber)
            }
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(150.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                    SteeringWheel(c[Ctl.STEERING])
                    GMeter(c.speedKmh)
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Speedometer(c)
                    val l = (c[Ctl.TURN_LEFT] ?: 0) == 1; val r = (c[Ctl.TURN_RIGHT] ?: 0) == 1
                    Arrow(true, l && blink, Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 6.dp))
                    Arrow(false, r && blink, Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = 6.dp))
                }
                Column(Modifier.width(150.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                    c.batteryPct?.let { Ring(it, Od.Green, "Battery", c.evRangeKm?.let { r -> "$r km" }) }
                    c.fuelPct?.let { Ring(it, Od.Amber, "Fuel", c.fuelRangeKm?.let { r -> "$r km" }) }
                }
            }
            val t = c.trip
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ink.copy(alpha = .05f)).padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                CStat("This trip", t?.let { "%.1f km".format(it.km) } ?: "–")
                CStat("Time", t?.let { "${it.minutes} min" } ?: "–")
                CStat("Average", t?.let { "%.0f km/h".format(it.avgKmh) } ?: "–")
                CStat("Top speed", t?.let { "%.0f km/h".format(it.maxKmh) } ?: "–")
                CStat("Range", c.totalRangeKm?.let { "$it km" } ?: "–")
            }
        }
    }
}

@Composable
private fun CStat(label: String, value: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    T(value, 20.sp, Ink, FontWeight.Medium)
    T(label, 12.sp, InkDim)
}

/** 0 to 200 km/h in lit segments, cool blue to violet to red, with a glowing tip. */
@Composable
internal fun Speedometer(c: VehicleState) {
    val speed by animateFloatAsState(c.speedKmh ?: 0f, tween(700), label = "speed")
    val max = 200f
    val accent = Od.Accent
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val numberStyle = androidx.compose.ui.text.TextStyle(color = InkDim, fontSize = 13.sp)
    fun colorAt(f: Float): Color = when {
        f < .5f -> lerpColor(Cyan, accent, f / .5f)
        f < .8f -> lerpColor(accent, Violet, (f - .5f) / .3f)
        else -> lerpColor(Violet, Od.Red, (f - .8f) / .2f)
    }
    BoxWithConstraints(Modifier.fillMaxHeight().aspectRatio(1f), contentAlignment = Alignment.Center) {
        // smaller on a home card: everything scales with the gauge
        val k = (minOf(maxWidth, maxHeight) / 440.dp).coerceIn(.42f, 1f)
        val nums = numberStyle.copy(fontSize = (13 * k.coerceAtLeast(.75f)).sp)
        Canvas(Modifier.fillMaxSize().padding(8.dp)) {
            val stroke = size.minDimension * .05f
            val inset = stroke * 1.2f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val tl = Offset(inset, inset)
            val segs = 54
            val step = 270f / segs
            val lit = speed / max
            for (i in 0 until segs) {
                val f = i / (segs - 1f)
                val on = f <= lit && lit > 0.005f
                val col = if (on) colorAt(f) else Ink.copy(alpha = .07f)
                if (on) drawArc(col.copy(alpha = .18f), 135f + i * step, step, false, tl, arcSize, style = Stroke(stroke * 2.2f))
                drawArc(col, 135f + i * step + .8f, step - 1.6f, false, tl, arcSize, style = Stroke(stroke))
            }
            // numbers every 20 km/h, inside the arc (0 and 200 are left out: the gears sit there)
            val rNum = size.minDimension / 2 - inset - stroke * 2.1f
            for (i in 1..9) {
                val ang = Math.toRadians(135.0 + 27.0 * i)
                val label = measurer.measure((i * 20).toString(), nums)
                val o = Offset(
                    center.x + (rNum * Math.cos(ang)).toFloat() - label.size.width / 2f,
                    center.y + (rNum * Math.sin(ang)).toFloat() - label.size.height / 2f,
                )
                drawText(label, topLeft = o)
            }
            // the tip: where the speed is now
            val tipAng = Math.toRadians(135.0 + 270.0 * (speed / max).coerceIn(0f, 1f))
            val rArc = arcSize.width / 2
            val tip = Offset(center.x + (rArc * Math.cos(tipAng)).toFloat(), center.y + (rArc * Math.sin(tipAng)).toFloat())
            val tc = colorAt((speed / max).coerceIn(0f, 1f))
            drawCircle(tc.copy(alpha = .25f), stroke * 1.6f, tip)
            drawCircle(Color.White, stroke * .55f, tip)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("%.0f".format(speed), (112 * k).sp, Ink, FontWeight.Thin, spacing = (-3 * k).sp)
            T("km/h", (17 * k.coerceAtLeast(.75f)).sp, InkDim)
            Spacer(Modifier.height((16 * k).dp))
            val g = c.gear?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            Row(horizontalArrangement = Arrangement.spacedBy((6 * k).dp)) {
                listOf("P", "R", "N", "D").forEach { x ->
                    val on = g?.startsWith(x) == true
                    Box(
                        Modifier.size((38 * k).dp).clip(RoundedCornerShape((11 * k).dp)).background(if (on) Od.Accent else Ink.copy(alpha = .06f)),
                        contentAlignment = Alignment.Center,
                    ) { T(x, (17 * k).sp, if (on) Color.White else InkFaint, FontWeight.SemiBold) }
                }
            }
        }
    }
}

/** A turn signal: a green arrow while the indicator is on. */
@Composable
internal fun Arrow(left: Boolean, on: Boolean, modifier: Modifier) {
    val col = if (on) Signal else Ink.copy(alpha = .1f)
    Canvas(modifier.size(46.dp, 34.dp)) {
        val w = size.width; val h = size.height
        val p = androidx.compose.ui.graphics.Path().apply {
            if (left) { moveTo(0f, h / 2); lineTo(w * .48f, 0f); lineTo(w * .48f, h * .28f); lineTo(w, h * .28f); lineTo(w, h * .72f); lineTo(w * .48f, h * .72f); lineTo(w * .48f, h); close() }
            else { moveTo(w, h / 2); lineTo(w * .52f, 0f); lineTo(w * .52f, h * .28f); lineTo(0f, h * .28f); lineTo(0f, h * .72f); lineTo(w * .52f, h * .72f); lineTo(w * .52f, h); close() }
        }
        if (on) drawCircle(Signal.copy(alpha = .18f), w * .7f, center)
        drawPath(p, col)
    }
}

/** The steering wheel, turned as the car's wheel is. */
@Composable
internal fun SteeringWheel(angle: Int?) {
    val a by animateFloatAsState((angle ?: 0).toFloat(), tween(500), label = "steer")
    val accent = Od.Accent
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(96.dp).graphicsLayer { rotationZ = -a }) {
            val r = size.minDimension / 2
            val w = r * .16f
            drawCircle(if (angle == null) InkFaint else Ink.copy(alpha = .85f), r - w / 2, style = Stroke(w))
            drawCircle(Ink.copy(alpha = if (angle == null) .2f else .85f), r * .22f)
            val sp = Ink.copy(alpha = if (angle == null) .2f else .85f)
            drawLine(sp, center, Offset(center.x - r + w, center.y + r * .08f), strokeWidth = w * .9f, cap = StrokeCap.Round)
            drawLine(sp, center, Offset(center.x + r - w, center.y + r * .08f), strokeWidth = w * .9f, cap = StrokeCap.Round)
            drawLine(sp, center, Offset(center.x, center.y + r - w), strokeWidth = w * .9f, cap = StrokeCap.Round)
            drawLine(accent, Offset(center.x, w * .1f), Offset(center.x, w * 1.1f), strokeWidth = w * .7f, cap = StrokeCap.Round)
        }
        Spacer(Modifier.height(10.dp))
        val v = angle
        T(
            when {
                v == null -> "Steering"
                kotlin.math.abs(v) < 3 -> "Straight"
                v > 0 -> "$v° left"
                else -> "${-v}° right"
            }, 16.sp, if (v == null) InkFaint else Ink, FontWeight.Medium,
        )
        if (v == null) T("not reported", 12.sp, InkFaint)
    }
}

/** Acceleration and braking, worked out from how fast the speed changes. */
@Composable
internal fun GMeter(speedKmh: Float?) {
    var last by remember { mutableStateOf<Pair<Float, Long>?>(null) }
    var g by remember { mutableStateOf(0f) }
    LaunchedEffect(speedKmh) {
        val now = System.currentTimeMillis()
        val v = speedKmh ?: return@LaunchedEffect
        last?.let { (pv, pt) ->
            val dt = (now - pt) / 1000f
            if (dt in .2f..5f) g = g * .5f + (((v - pv) / 3.6f) / dt / 9.81f) * .5f
        }
        last = v to now
    }
    val shown by animateFloatAsState(g.coerceIn(-.6f, .6f), tween(500), label = "g")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(26.dp, 112.dp)) {
            val w = size.width; val h = size.height; val mid = h / 2
            drawRoundRect(Ink.copy(alpha = .07f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2))
            val len = (kotlin.math.abs(shown) / .6f) * (h / 2 - 4f)
            if (shown > 0) drawRoundRect(Od.Green, Offset(4f, mid - len), Size(w - 8f, len), androidx.compose.ui.geometry.CornerRadius(w / 2))
            else if (shown < 0) drawRoundRect(Cyan, Offset(4f, mid), Size(w - 8f, len), androidx.compose.ui.geometry.CornerRadius(w / 2))
            drawLine(Ink.copy(alpha = .6f), Offset(0f, mid), Offset(w, mid), strokeWidth = 3f)
        }
        Spacer(Modifier.height(10.dp))
        T("%.2f g".format(kotlin.math.abs(shown)), 16.sp, Ink, FontWeight.Medium)
        T(when { shown > .03f -> "Speeding up"; shown < -.03f -> "Slowing down"; else -> "Steady" }, 12.sp, InkDim)
    }
}

/** Battery or fuel as a ring, with the range under it. */
@Composable
internal fun Ring(pct: Float, color: Color, label: String, sub: String?) {
    val p by animateFloatAsState(pct, tween(700), label = label)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.minDimension * .09f
                val tl = Offset(s / 2, s / 2); val sz = Size(size.width - s, size.height - s)
                drawArc(Ink.copy(alpha = .08f), 0f, 360f, false, tl, sz, style = Stroke(s))
                drawArc(color, -90f, 360f * (p / 100f).coerceIn(0f, 1f), false, tl, sz, style = Stroke(s, cap = StrokeCap.Round))
            }
            T("%.0f%%".format(p), 22.sp, Ink, FontWeight.Light)
        }
        Spacer(Modifier.height(6.dp))
        T(label, 13.sp, InkDim)
        sub?.let { T(it, 15.sp, Ink, FontWeight.Medium) }
    }
}

/** The car from above: doors, boot and bonnet, lights, turn signals, lock and tyres. */
@Composable
private fun TopView(c: VehicleState, blink: Boolean) {
    Panel(Modifier.fillMaxWidth(), pad = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CarFromAbove(c, blink, Modifier.size(170.dp, 250.dp))
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) { CarStatus(c) }
        }
    }
}

/** The car drawn from above: open doors swing out in amber, lights shine, indicators blink. */
@Composable
internal fun CarFromAbove(c: VehicleState, blink: Boolean, modifier: Modifier) {
            val body = Od.CardHi; val line = Od.LineHi; val glass = Od.Text.copy(alpha = .14f)
            val open = Od.Amber; val tyre = Od.Text.copy(alpha = .55f)
            val lights = (c[Ctl.HEADLIGHTS] ?: 0) > 0
            val tl = (c[Ctl.TURN_LEFT] ?: 0) == 1 && blink; val tr = (c[Ctl.TURN_RIGHT] ?: 0) == 1 && blink
            fun isOpen(k: Ctl) = (c[k] ?: 0) == 1
            Canvas(modifier) {
                val w = size.width; val h = size.height
                val bw = w * .56f; val bh = h * .86f
                val x0 = (w - bw) / 2; val y0 = (h - bh) / 2
                val cr = androidx.compose.ui.geometry.CornerRadius(bw * .32f)
                // headlight beams
                if (lights) {
                    val beam = androidx.compose.ui.graphics.Path().apply {
                        moveTo(x0 + bw * .15f, y0); lineTo(x0 - bw * .1f, 0f); lineTo(x0 + bw * 1.1f, 0f); lineTo(x0 + bw * .85f, y0); close()
                    }
                    drawPath(beam, Brush.verticalGradient(listOf(Color(0x00FFF3C4), Color(0x66FFF3C4)), 0f, y0))
                }
                // wheels
                val ww = bw * .16f; val wh = bh * .16f
                listOf(y0 + bh * .14f, y0 + bh * .70f).forEach { wy ->
                    drawRoundRect(tyre, Offset(x0 - ww * .55f, wy), Size(ww, wh), androidx.compose.ui.geometry.CornerRadius(ww / 2))
                    drawRoundRect(tyre, Offset(x0 + bw - ww * .45f, wy), Size(ww, wh), androidx.compose.ui.geometry.CornerRadius(ww / 2))
                }
                drawRoundRect(body, Offset(x0, y0), Size(bw, bh), cr)
                drawRoundRect(line, Offset(x0, y0), Size(bw, bh), cr, style = Stroke(3f))
                // windscreen, roof, rear window
                drawRoundRect(glass, Offset(x0 + bw * .12f, y0 + bh * .25f), Size(bw * .76f, bh * .13f), androidx.compose.ui.geometry.CornerRadius(14f))
                drawRoundRect(glass.copy(alpha = .07f), Offset(x0 + bw * .14f, y0 + bh * .40f), Size(bw * .72f, bh * .30f), androidx.compose.ui.geometry.CornerRadius(10f))
                drawRoundRect(glass, Offset(x0 + bw * .14f, y0 + bh * .72f), Size(bw * .72f, bh * .08f), androidx.compose.ui.geometry.CornerRadius(12f))
                // headlights and turn signals at the corners
                val lightCol = if (lights) Color(0xFFFFF3C4) else line
                drawRoundRect(lightCol, Offset(x0 + bw * .1f, y0 + 4f), Size(bw * .22f, 7f), androidx.compose.ui.geometry.CornerRadius(4f))
                drawRoundRect(lightCol, Offset(x0 + bw * .68f, y0 + 4f), Size(bw * .22f, 7f), androidx.compose.ui.geometry.CornerRadius(4f))
                if (tl) { drawCircle(open, 9f, Offset(x0 + 6f, y0 + 14f)); drawCircle(open, 9f, Offset(x0 + 6f, y0 + bh - 14f)) }
                if (tr) { drawCircle(open, 9f, Offset(x0 + bw - 6f, y0 + 14f)); drawCircle(open, 9f, Offset(x0 + bw - 6f, y0 + bh - 14f)) }
                // doors: a line along each side, swung out in amber when open
                fun door(left: Boolean, top: Float, k: Ctl) {
                    val x = if (left) x0 else x0 + bw
                    val len = bh * .2f
                    if (isOpen(k)) {
                        val dx = if (left) -len * .62f else len * .62f
                        drawLine(open, Offset(x, top), Offset(x + dx, top + len * .78f), strokeWidth = 7f, cap = StrokeCap.Round)
                    } else drawLine(line, Offset(x, top + 4f), Offset(x, top + len), strokeWidth = 5f, cap = StrokeCap.Round)
                }
                door(true, y0 + bh * .36f, Ctl.DOOR_FL); door(false, y0 + bh * .36f, Ctl.DOOR_FR)
                door(true, y0 + bh * .57f, Ctl.DOOR_RL); door(false, y0 + bh * .57f, Ctl.DOOR_RR)
                if (isOpen(Ctl.HOOD)) drawLine(open, Offset(x0 + bw * .2f, y0 + bh * .02f), Offset(x0 + bw * .8f, y0 + bh * .02f), strokeWidth = 8f, cap = StrokeCap.Round)
                if (isOpen(Ctl.TRUNK)) drawLine(open, Offset(x0 + bw * .2f, y0 + bh * .98f), Offset(x0 + bw * .8f, y0 + bh * .98f), strokeWidth = 8f, cap = StrokeCap.Round)
            }
}

/** Doors, lock, lights, windows and indicators in words. */
@Composable
internal fun CarStatus(c: VehicleState) {
                Caption("The car")
                val openings = Ctl.openings.filter { (c[it] ?: 0) == 1 }
                val names = mapOf(Ctl.DOOR_FL to "front left door", Ctl.DOOR_FR to "front right door", Ctl.DOOR_RL to "rear left door",
                    Ctl.DOOR_RR to "rear right door", Ctl.TRUNK to "boot", Ctl.HOOD to "bonnet")
                val known = Ctl.openings.any { it in c.values }
                Status(Icons.Outlined.SensorDoor, when {
                    !known -> "Doors: not reported"
                    openings.isEmpty() -> "All closed"
                    else -> "Open: " + openings.joinToString(", ") { names[it].orEmpty() }
                }, if (openings.isNotEmpty()) Od.Amber else Od.Text)
                c[Ctl.LOCK]?.let { Status(if (it == 1) Icons.Outlined.Lock else Icons.Outlined.LockOpen, if (it == 1) "Locked" else "Unlocked") }
                c[Ctl.HEADLIGHTS]?.let { Status(Icons.Outlined.LightMode, if (it > 0) "Headlights on" else "Headlights off") }
                val wins = Ctl.windows.mapNotNull { c[it] }
                if (wins.isNotEmpty()) Status(Icons.Outlined.Air, if (wins.all { it == 0 }) "Windows closed" else "A window is open", if (wins.any { it > 0 }) Od.Amber else Od.Text)
                if (c.has(Ctl.TURN_LEFT) || c.has(Ctl.TURN_RIGHT)) Status(
                    Icons.Outlined.SwapHoriz,
                    when { (c[Ctl.TURN_LEFT] ?: 0) == 1 -> "Indicating left"; (c[Ctl.TURN_RIGHT] ?: 0) == 1 -> "Indicating right"; else -> "Indicators off" },
                )
}

@Composable
private fun Status(icon: ImageVector, text: String, color: Color = Od.Text) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, tint = if (color == Od.Text) Od.Accent else color, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(10.dp))
    T(text, 16.sp, color, lines = 2)
}

@Composable
private fun Stat(label: String, value: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    T(value, 20.sp, Od.Text, FontWeight.Medium)
    T(label, 13.sp, Od.Dim)
}

@Composable
private fun Card(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Od.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Caption(title)
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun Line2(label: String, value: String, color: Color = Od.Text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        T(label, 16.sp, Od.Dim, modifier = Modifier.weight(1f))
        T(value, 17.sp, color, FontWeight.Medium)
    }
}

@Composable
private fun Bar(label: String, pct: Float, right: String, color: Color) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row { T(label, 16.sp, Od.Dim, modifier = Modifier.weight(1f)); T(right, 17.sp, weight = FontWeight.Medium) }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Od.CardHi)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((pct / 100f).coerceIn(0f, 1f)).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun Energy(c: VehicleState) {
    if (c.batteryPct == null && c.fuelPct == null && c.odometerKm == null) return
    Card("Energy and range", Icons.Outlined.BatteryChargingFull) {
        c.batteryPct?.let { Bar("Battery", it, "%.0f%%".format(it) + (c.evRangeKm?.let { r -> "  ·  $r km" } ?: ""), Od.Green) }
        c.fuelPct?.let { Bar("Fuel", it, "%.0f%%".format(it) + (c.fuelRangeKm?.let { r -> "  ·  $r km" } ?: ""), Od.Amber) }
        c.totalRangeKm?.let { Line2("Total range", "$it km") }
        c.odometerKm?.let { Line2("Odometer", "%,d km".format(it)) }
        c[Ctl.CONSUMPTION]?.let { Line2("Consumption", "%.1f kWh/100 km".format(it / 10f)) }
        c[Ctl.CHARGING]?.let { Line2("Charging", if (it > 0) "Yes" + (c[Ctl.CHARGE_POWER]?.let { p -> "  ·  $p kW" } ?: "") else "No") }
        c[Ctl.CHARGE_LIMIT]?.let { Line2("Charges to", "$it%") }
        c[Ctl.ENERGY_MODE]?.let { Line2("Energy mode", if (it == 0) "EV" else "HEV") }
        c[Ctl.DRIVE_MODE]?.let { Line2("Drive mode", when (it) { 0 -> "Eco"; 2 -> "Sport"; else -> "Normal" }) }
        c[Ctl.REGEN]?.let { Line2("Regenerative braking", if (it == 1) "High" else "Standard") }
        c[Ctl.ENGINE_RPM]?.let { Line2("Engine", "$it rpm") }
        c[Ctl.VOLTAGE_12V]?.let { Line2("12 V battery", "$it V") }
    }
}

@Composable
private fun Tyres(c: VehicleState) {
    val t = c.tyresKpa
    if (t.none { it != null }) return
    Card("Tyres", Icons.Outlined.DonutLarge) {
        val names = listOf("Front left", "Front right", "Rear left", "Rear right")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            names.forEachIndexed { i, n ->
                val kpa = t.getOrNull(i)
                val low = kpa != null && kpa < 200f
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (low) Od.Amber.copy(alpha = .15f) else Od.CardHi).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    T(kpa?.let { "%.0f".format(it) } ?: "–", 26.sp, if (low) Od.Amber else Od.Text, FontWeight.Light)
                    T("kPa  ·  " + (kpa?.let { "%.1f bar".format(it / 100f) } ?: ""), 12.sp, Od.Dim)
                    T(n, 13.sp, Od.Dim)
                }
            }
        }
        if (t.any { it != null && it < 200f }) T("A tyre is low. Check the pressure", 14.sp, Od.Amber, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Climate(c: VehicleState, ui: Ui) {
    val k = c.climate
    if (k.on == null && k.insideTempC == null && c.outsideTempC == null && ui.weather == null) return
    Card("Climate", Icons.Outlined.AcUnit) {
        k.on?.let { Line2("Climate", if (it) "On" else "Off") }
        k.driverTempC?.let { Line2("Set to", "%.1f°".format(it)) }
        k.fanLevel?.let { Line2("Fan", "$it of ${k.fanMax}") }
        k.compressorOn?.let { Line2("A/C", if (it) "On" else "Off") }
        k.recirculation?.let { Line2("Air", if (it) "Recirculating" else "Fresh air") }
        (k.insideTempC ?: c[Ctl.INSIDE_TEMP]?.toFloat())?.let { Line2("Inside", "%.0f°".format(it)) }
        c.outsideTempC?.let { Line2("Outside (car sensor)", "%.0f°".format(it)) }
        ui.weather?.let { Line2("Weather" + (it.place?.let { p -> " in $p" } ?: ""), "%.0f°  %s".format(it.tempC, it.words)) }
    }
}

/** Who's driving and their seat: shown once there are profiles or the car reports the seat. */
@Composable
private fun SeatCard(ui: Ui, a: Actions) {
    val s = ui.setup
    if (s.profiles.isEmpty() && !s.seatReadable) return
    val who = s.profiles.firstOrNull { it.id == s.profile }
    Card("Driver", Icons.Outlined.Person) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(who?.name ?: "No profile yet", 19.sp, weight = FontWeight.SemiBold)
                T(when {
                    !s.seatReadable -> "Profiles: Settings → Profiles"
                    s.seatNoMove -> "Seat position saved; this car did not move the seat"
                    s.seatSaved -> "Seat position saved"
                    else -> "No seat position saved yet"
                }, 13.sp, Od.Dim)
            }
            if (s.seatReadable) SeatButtons(s, a)
        }
        if (s.profiles.size > 1) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.profiles.forEach { p ->
                    val on = p.id == s.profile
                    Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Od.AccentSoft else Od.CardHi.copy(alpha = .5f))
                        .clickable { a.profilePick(p.id) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        T(p.name, 14.sp, if (on) Od.Accent else Od.Text, FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** One tap when getting out: windows and sunroof closed, mirrors folded (only what this car has). */
@Composable
private fun LeaveCar(c: VehicleState, a: Actions) {
    val parts = listOfNotNull(
        if (c.windowControl) "windows" else null,
        if (Ctl.SUNROOF in c.writable) "sunroof" else null,
        if (Ctl.MIRROR_FOLD in c.writable) "mirrors" else null,
    )
    if (parts.isEmpty()) return
    Panel(Modifier.fillMaxWidth(), onClick = { a.leaveCar() }, color = Od.Accent, pad = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Lock, null, tint = Od.OnAccent, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                T("Leaving the car", 19.sp, Od.OnAccent, FontWeight.SemiBold)
                T("Closes the " + parts.joinToString(" and ").replace("mirrors", "mirrors (folds)"), 14.sp, Od.OnAccent.copy(alpha = .8f))
            }
        }
    }
}

/** Parking sensors: each place in its colour, shown while reversing or when something is close. */
@Composable
private fun Parking(c: VehicleState) {
    val r = c.radar ?: return
    if (c.gear != "R" && r.none { it >= 2 }) return
    fun col(v: Int) = when (v) { 4 -> Od.Red; 3 -> Od.Amber; 2 -> Od.Green; 1 -> Od.Text.copy(alpha = .12f); else -> Color.Transparent }
    val worst = r.maxOrNull() ?: 0
    Card("Parking sensors", Icons.Outlined.DirectionsCar) {
        T(when (worst) { 4 -> "Very close: stop"; 3 -> "Close"; 2 -> "Something nearby"; else -> "All clear" }, 18.sp,
            if (worst >= 3) col(worst) else Od.Text, FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        // the car from above: front sensors on top, rear below, sides beside it
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val w = size.width; val h = size.height
            val cw = w * .22f; val ch = h * .62f; val x0 = (w - cw) / 2; val y0 = (h - ch) / 2
            drawRoundRect(Od.Text.copy(alpha = .18f), androidx.compose.ui.geometry.Offset(x0, y0), androidx.compose.ui.geometry.Size(cw, ch), androidx.compose.ui.geometry.CornerRadius(cw * .3f))
            val bar = androidx.compose.ui.geometry.Size(cw * .42f, h * .07f)
            fun at(v: Int, x: Float, y: Float, s: androidx.compose.ui.geometry.Size = bar) = drawRoundRect(col(v), androidx.compose.ui.geometry.Offset(x - s.width / 2, y - s.height / 2), s, androidx.compose.ui.geometry.CornerRadius(s.height / 2))
            val front = y0 - h * .08f; val back = y0 + ch + h * .08f
            at(r.getOrElse(0) { 0 }, x0 + cw * .12f, front); at(r.getOrElse(6) { 0 }, x0 + cw * .38f, front - h * .02f)
            at(r.getOrElse(7) { 0 }, x0 + cw * .62f, front - h * .02f); at(r.getOrElse(1) { 0 }, x0 + cw * .88f, front)
            at(r.getOrElse(2) { 0 }, x0 + cw * .2f, back); at(r.getOrElse(3) { 0 }, x0 + cw * .8f, back)
            val side = androidx.compose.ui.geometry.Size(h * .07f, ch * .4f)
            at(r.getOrElse(4) { 0 }, x0 - w * .05f, h / 2, side); at(r.getOrElse(5) { 0 }, x0 + cw + w * .05f, h / 2, side)
        }
    }
}

/** Seat heating and cooling, and the heated wheel: only what this car has. Each tap steps Off, Low, High. */
@Composable
private fun Comfort(c: VehicleState, a: Actions) {
    val items = listOf(
        Triple(Ctl.SEAT_HEAT_DRIVER, "Driver seat heat", Od.Amber), Triple(Ctl.SEAT_HEAT_PASS, "Passenger seat heat", Od.Amber),
        Triple(Ctl.SEAT_VENT_DRIVER, "Driver seat cooling", Cyan), Triple(Ctl.SEAT_VENT_PASS, "Passenger seat cooling", Cyan),
        Triple(Ctl.WHEEL_HEAT, "Steering wheel heat", Od.Amber),
    ).filter { it.first in c.writable }
    if (items.isEmpty()) return
    Card("Seats and wheel", Icons.Outlined.AcUnit) {
        items.forEachIndexed { i, (ctl, name, tint) ->
            if (i > 0) Spacer(Modifier.height(10.dp))
            val v = c[ctl] ?: 0
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T(name, 16.sp, modifier = Modifier.weight(1f))
                val levels = if (ctl == Ctl.WHEEL_HEAT) listOf("Off", "On") else listOf("Off", "Low", "High")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    levels.forEachIndexed { lv, word ->
                        val on = v == lv
                        Box(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) (if (lv == 0) Od.CardHi else tint.copy(alpha = .25f)) else Od.CardHi.copy(alpha = .5f))
                                .clickable { a.carSet(ctl, lv) }.padding(horizontal = 14.dp, vertical = 9.dp),
                        ) { T(word, 14.sp, if (on && lv > 0) tint else if (on) Od.Text else Od.Dim, FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

/** Sunroof, its blind and folding mirrors: each only when this car has it. */
@Composable
private fun Roof(c: VehicleState, a: Actions) {
    val roof = Ctl.SUNROOF in c.writable; val shade = Ctl.SUNSHADE in c.writable; val mirrors = Ctl.MIRROR_FOLD in c.writable
    if (!roof && !shade && !mirrors) return
    Card(if (roof || shade) "Roof and mirrors" else "Mirrors", Icons.Outlined.DirectionsCar) {
        if (roof) RoofRow("Sunroof", c[Ctl.SUNROOF]) {
            WinButton("Open") { a.carSet(Ctl.SUNROOF, 100) }; WinButton("Air") { a.carSet(Ctl.SUNROOF, 21) }
            WinButton("Close") { a.carSet(Ctl.SUNROOF, 0) }; WinButton("Stop", stop = true) { a.roofStop(Ctl.SUNROOF) }
        }
        if (shade) { if (roof) Spacer(Modifier.height(10.dp)); RoofRow("Sun blind", c[Ctl.SUNSHADE]) {
            WinButton("Open") { a.carSet(Ctl.SUNSHADE, 100) }; WinButton("Close") { a.carSet(Ctl.SUNSHADE, 0) }; WinButton("Stop", stop = true) { a.roofStop(Ctl.SUNSHADE) }
        } }
        if (mirrors) {
            if (roof || shade) Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Mirrors", 16.sp)
                    T(if ((c[Ctl.MIRROR_FOLD] ?: 0) == 1) "Folded" else "Open", 13.sp, Od.Dim)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WinButton("Fold") { a.carSet(Ctl.MIRROR_FOLD, 1) }; WinButton("Unfold") { a.carSet(Ctl.MIRROR_FOLD, 0) }
                }
            }
        }
    }
}

@Composable
private fun RoofRow(name: String, pct: Int?, buttons: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(name, 16.sp)
            pct?.let { v -> T(if (v == 0) "Closed" else if (v >= 100) "Open" else "$v% open", 13.sp, if (v > 0) Od.Amber else Od.Dim) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = buttons)
    }

/** The windows from the screen: each one, or all four at once (open, a crack of air, close, stop). */
@Composable
private fun Windows(c: VehicleState, a: Actions) {
    if (!c.windowControl) return
    Card("Windows", Icons.Outlined.DirectionsCar) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T("All windows", 16.sp, Od.Text, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            WinButtons(a, null)
        }
        val names = listOf("Front left", "Front right", "Rear left", "Rear right")
        Ctl.windows.forEachIndexed { i, w ->
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(names[i], 16.sp)
                    c[w]?.let { v -> T(if (v == 0) "Closed" else if (v >= 100) "Open" else "$v% open", 13.sp, if (v > 0) Od.Amber else Od.Dim) }
                }
                WinButtons(a, i)
            }
        }
    }
}

@Composable
private fun WinButtons(a: Actions, i: Int?) {
    val W = io.github.opendrive.byd.vehicle.WindowCmd
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        WinButton("Open") { a.window(i, W.OPEN) }
        WinButton("Air") { a.window(i, W.VENT) }
        WinButton("Close") { a.window(i, W.CLOSE) }
        WinButton("Stop", stop = true) { a.window(i, W.STOP) }
    }
}

@Composable
private fun WinButton(text: String, stop: Boolean = false, onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(14.dp)).background(if (stop) Od.Red.copy(alpha = .15f) else Od.AccentSoft)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
    contentAlignment = Alignment.Center,
) { T(text, 14.sp, if (stop) Od.Red else Od.Accent, FontWeight.SemiBold) }

@Composable
private fun Body(c: VehicleState) {
    val names = mapOf(
        Ctl.DOOR_FL to "Front left door", Ctl.DOOR_FR to "Front right door", Ctl.DOOR_RL to "Rear left door", Ctl.DOOR_RR to "Rear right door",
        Ctl.TRUNK to "Boot", Ctl.HOOD to "Bonnet", Ctl.LOCK to "Locked",
        Ctl.WINDOW_FL to "Front left window", Ctl.WINDOW_FR to "Front right window", Ctl.WINDOW_RL to "Rear left window", Ctl.WINDOW_RR to "Rear right window",
        Ctl.SUNROOF to "Sunroof", Ctl.HEADLIGHTS to "Headlights", Ctl.MIRROR_FOLD to "Mirrors folded",
    )
    val shown = names.keys.filter { it in c.values }
    if (shown.isEmpty()) return
    Card("Doors, windows and lights", Icons.Outlined.DirectionsCar) {
        shown.forEach { k ->
            val v = c[k] ?: 0
            val text = when {
                k in Ctl.windows || k == Ctl.SUNROOF -> if (v == 0) "Closed" else "$v% open"
                k in Ctl.openings -> if (v == 1) "Open" else "Closed"
                else -> if (v > 0) "Yes" else "No"
            }
            Line2(names[k].orEmpty(), text, if (k in Ctl.openings && v == 1) Od.Amber else Od.Text)
        }
    }
}

@Composable
private fun Trips() {
    val list = remember { TripTracker.history() }
    if (list.isEmpty()) return
    Card("Earlier trips", Icons.Outlined.Timeline) {
        val f = SimpleDateFormat("EEE d MMM  HH:mm", Locale.ENGLISH)
        list.take(6).forEach { t: Trip ->
            Line2(f.format(Date(t.startMs)), "%.1f km  ·  %d min  ·  %.0f km/h".format(t.km, t.minutes, t.avgKmh))
        }
    }
}

/** Every value the car reports, by name, for the curious. */
@Composable
private fun AllData(c: VehicleState) {
    Card("Everything the car reports", Icons.Outlined.FactCheck) {
        val rows = buildList {
            c.speedKmh?.let { add("Speed" to "%.1f km/h".format(it)) }
            c.gear?.let { add("Gear" to it) }
            c.batteryPct?.let { add("Battery" to "%.1f%%".format(it)) }
            c.evRangeKm?.let { add("Electric range" to "$it km") }
            c.fuelPct?.let { add("Fuel" to "%.1f%%".format(it)) }
            c.fuelRangeKm?.let { add("Fuel range" to "$it km") }
            c.odometerKm?.let { add("Odometer" to "$it km") }
            c.outsideTempC?.let { add("Outside temperature" to "%.1f°".format(it)) }
            c.values.toSortedMap(compareBy { it.ordinal }).forEach { (k, v) -> add(k.name.lowercase().replace('_', ' ').replaceFirstChar(Char::uppercase) to v.toString()) }
        }
        if (rows.isEmpty()) T("The car has not reported anything yet. Allow Car data in Permissions", 15.sp, Od.Dim)
        rows.forEach { (k, v) -> Line2(k, v) }
        if (c.writable.isNotEmpty()) T("OpenDrive can also change: " + c.writable.joinToString(", ") { it.name.lowercase().replace('_', ' ') }, 13.sp, Od.Faint, lines = 4, modifier = Modifier.padding(top = 8.dp))
    }
}
