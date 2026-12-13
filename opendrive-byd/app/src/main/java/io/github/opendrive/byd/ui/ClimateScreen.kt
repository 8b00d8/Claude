package io.github.opendrive.byd.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.vehicle.ClimateState
import io.github.opendrive.byd.vehicle.Ctl

/** Air direction, BYD numbering (see ClimateState.windMode). */
private val MODES = listOf(1 to "Face", 2 to "Face + feet", 3 to "Feet", 4 to "Feet + screen", 5 to "Screen")

/**
 * The full climate screen: a drawing of the cabin seen from above with the air flowing where it is
 * set to go (coloured by each side's temperature, faster with more fan), the two temperatures on
 * either side, and every climate control the car reports underneath.
 */
@Composable
fun ClimateScreen(ui: Ui, a: Actions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val c = ui.car.climate
    val tall = maxHeight >= 470.dp
    Column(
        Modifier.fillMaxSize().then(if (tall) Modifier else Modifier.verticalScroll(rememberScrollState())),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().then(if (tall) Modifier.weight(1f) else Modifier.height(380.dp)),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Side(ui, a, driver = true, Modifier.weight(.27f).fillMaxHeight())
            Panel(Modifier.weight(.46f).fillMaxHeight(), pad = 18.dp) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Caption(if (c.on == true) "Climate on" else "Climate off", Modifier.weight(1f), if (c.on == true) Od.Accent else Od.Dim)
                        ui.car[Ctl.INSIDE_TEMP]?.let { T("Inside $it°", 14.sp, Od.Dim) }
                        ui.car.outsideTempC?.let { T("   Outside ${"%.0f".format(it)}°", 14.sp, Od.Dim) }
                    }
                    // the drawing, with where the air goes right beside it
                    Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cabin(c, Modifier.weight(1f).fillMaxHeight())
                        Spacer(Modifier.width(12.dp))
                        AirTo(c, a)
                    }
                    Fan(c, a)
                }
            }
            Side(ui, a, driver = false, Modifier.weight(.27f).fillMaxHeight())
        }
        Controls(ui, a)
    }
}

// ---------------------------------------------------------------- the two sides

@Composable
private fun Side(ui: Ui, a: Actions, driver: Boolean, modifier: Modifier) {
    val c = ui.car.climate
    val t = if (driver) c.driverTempC else c.passengerTempC
    val key = if (driver) "d" else "p"
    Panel(modifier, pad = 22.dp) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Caption(if (driver) "Driver" else "Passenger")
            Row(verticalAlignment = Alignment.Bottom) {
                T(t?.let { "%.1f".format(it) } ?: "--", 60.sp, tempColor(t, c.on == true), FontWeight.ExtraLight, spacing = (-2).sp)
                T("°C", 18.sp, Od.Dim, modifier = Modifier.padding(bottom = 12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Big(Icons.Rounded.Remove, if (driver) "Driver colder" else "Passenger colder") { a.climate("temp_$key-") }
                Big(Icons.Rounded.Add, if (driver) "Driver warmer" else "Passenger warmer") { a.climate("temp_$key+") }
            }
            // only what this car has: seat heating and ventilation appear when the car reports them
            val heat = if (driver) Ctl.SEAT_HEAT_DRIVER else Ctl.SEAT_HEAT_PASS
            val vent = if (driver) Ctl.SEAT_VENT_DRIVER else Ctl.SEAT_VENT_PASS
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ui.car.has(heat)) Level(Icons.Outlined.LocalFireDepartment, "Seat heating", ui.car[heat] ?: 0, Od.Amber) { a.climate("seat_heat_$key") }
                if (ui.car.has(vent)) Level(Icons.Outlined.Air, "Seat ventilation", ui.car[vent] ?: 0, Od.Accent) { a.climate("seat_vent_$key") }
                if (driver && ui.car.has(Ctl.WHEEL_HEAT)) Level(Icons.Outlined.TripOrigin, "Steering wheel heating", ui.car[Ctl.WHEEL_HEAT] ?: 0, Od.Amber, max = 1) { a.climate("wheel_heat") }
            }
        }
    }
}

/** 17 °C blue to 30 °C red; grey when the climate is off. */
private fun tempColor(t: Float?, on: Boolean): Color {
    if (!on || t == null) return Od.Text
    val f = ((t - 17f) / 13f).coerceIn(0f, 1f)
    return lerpColor(Color(0xFF4FA3FF), Color(0xFFFF6B4A), f)
}

@Composable
private fun Big(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(64.dp).clip(CircleShape).background(Od.CardHi).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Od.Text, modifier = Modifier.size(30.dp)) }
}

/** A seat-heating style button: three small bars show the level. */
@Composable
private fun Level(icon: ImageVector, desc: String, level: Int, color: Color, max: Int = 3, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).background(if (level > 0) color.copy(alpha = .16f) else Od.CardHi)
            .clickable(onClick = onClick).semantics { contentDescription = desc }.padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (level > 0) color else Od.Dim, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(max) { i ->
                Box(Modifier.size(8.dp, 4.dp).clip(CircleShape).background(if (i < level) color else Od.Line))
            }
        }
    }
}

// ---------------------------------------------------------------- the cabin drawing

@Composable
private fun Cabin(c: ClimateState, modifier: Modifier) {
    val on = c.on == true
    val fan = (c.fanLevel ?: 0).coerceIn(0, 7)
    val flow = rememberInfiniteTransition(label = "flow")
    // one trip along each air path; quicker with more fan
    val speed = if (fan == 0) 4000 else 2600 - fan * 260
    val p by flow.animateFloat(0f, 1f, infiniteRepeatable(tween(speed, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val mode = c.windMode ?: 1
    val left by animateColorAsState(if (on) tempColor(c.driverTempC, true) else Od.Faint, label = "l")
    val right by animateColorAsState(if (on) tempColor(c.passengerTempC, true) else Od.Faint, label = "r")
    val body = Od.CardHi
    val line = Od.LineHi
    val seat = lerpColor(Od.CardHi, Od.Text, .10f)
    val tyre = lerpColor(Od.Bg0, Color.Black, .35f)
    val glass = Od.Accent
    Canvas(modifier) {
        // the car from above, nose up, sized to fit with room for wheels and mirrors
        val h = size.height
        val w = minOf(size.width * .80f, h * .56f)
        val x0 = (size.width - w) / 2f
        val r = w * .30f
        // wheels and mirrors first, so the body sits on top of them
        val ww = w * .11f; val wh = h * .15f
        for (wy in listOf(h * .15f, h * .70f)) {
            drawRoundRect(tyre, Offset(x0 - ww * .45f, wy), Size(ww, wh), CornerRadius(ww * .4f, ww * .4f))
            drawRoundRect(tyre, Offset(x0 + w - ww * .55f, wy), Size(ww, wh), CornerRadius(ww * .4f, ww * .4f))
        }
        for (mx in listOf(x0 - w * .10f, x0 + w * .99f)) {
            drawRoundRect(body, Offset(mx, h * .27f), Size(w * .11f, h * .035f), CornerRadius(20f, 20f))
            drawRoundRect(line, Offset(mx, h * .27f), Size(w * .11f, h * .035f), CornerRadius(20f, 20f), style = Stroke(1.dp.toPx()))
        }
        drawRoundRect(
            Brush.verticalGradient(listOf(lerpColor(body, Color.White, .06f), body, lerpColor(body, Color.Black, .10f))),
            Offset(x0, 0f), Size(w, h), CornerRadius(r, r),
        )
        drawRoundRect(line, Offset(x0, 0f), Size(w, h), CornerRadius(r, r), style = Stroke(2.dp.toPx()))
        // bonnet line, windscreen and roof glass outline
        drawLine(line, Offset(x0 + w * .30f, h * .03f), Offset(x0 + w * .30f, h * .10f), 1.5.dp.toPx())
        drawLine(line, Offset(x0 + w * .70f, h * .03f), Offset(x0 + w * .70f, h * .10f), 1.5.dp.toPx())
        val ws = Path().apply {
            moveTo(x0 + w * .12f, h * .23f); lineTo(x0 + w * .88f, h * .23f)
            lineTo(x0 + w * .77f, h * .11f); lineTo(x0 + w * .23f, h * .11f); close()
        }
        drawPath(ws, Brush.verticalGradient(listOf(glass.copy(alpha = .22f), glass.copy(alpha = .06f)), h * .11f, h * .23f))
        drawPath(ws, line, style = Stroke(1.5.dp.toPx()))
        // the dashboard with its four vents (lit in each side's colour when the climate is on)
        val dashY = h * .245f; val dashH = h * .05f
        drawRoundRect(seat, Offset(x0 + w * .08f, dashY), Size(w * .84f, dashH), CornerRadius(dashH / 2, dashH / 2))
        val vents = listOf(.17f, .36f, .64f, .83f).map { x0 + w * it }
        vents.forEachIndexed { i, vx ->
            val col = if (!on) line else if (i < 2) left else right
            drawRoundRect(col, Offset(vx - w * .045f, dashY + dashH * .35f), Size(w * .09f, dashH * .30f), CornerRadius(6f, 6f))
        }
        // front seats, centre console, rear bench
        val sw = w * .30f; val sh = h * .21f
        val lx = x0 + w * .12f; val rx = x0 + w * .58f; val sy = h * .38f
        for ((sx, col) in listOf(lx to left, rx to right)) {
            if (on) drawCircle(
                Brush.radialGradient(listOf(col.copy(alpha = .30f), Color.Transparent), Offset(sx + sw / 2, sy + sh / 2), sw),
                sw, Offset(sx + sw / 2, sy + sh / 2),
            )
            drawRoundRect(seat, Offset(sx, sy), Size(sw, sh * .80f), CornerRadius(sw * .22f, sw * .22f))
            drawRoundRect(lerpColor(seat, Color.Black, .12f), Offset(sx + sw * .04f, sy + sh * .78f), Size(sw * .92f, sh * .20f), CornerRadius(14f, 14f))
            drawRoundRect(lerpColor(seat, Color.White, .08f), Offset(sx + sw * .30f, sy + sh * .96f), Size(sw * .40f, sh * .09f), CornerRadius(10f, 10f))
        }
        drawRoundRect(lerpColor(seat, Color.Black, .08f), Offset(x0 + w * .45f, dashY + dashH), Size(w * .10f, h * .30f), CornerRadius(12f, 12f))
        drawRoundRect(seat, Offset(x0 + w * .10f, h * .72f), Size(w * .80f, h * .15f), CornerRadius(w * .08f, w * .08f))
        drawRoundRect(Brush.verticalGradient(listOf(glass.copy(alpha = .06f), glass.copy(alpha = .20f)), h * .90f, h * .955f),
            Offset(x0 + w * .22f, h * .90f), Size(w * .56f, h * .055f), CornerRadius(12f, 12f))

        if (!on) return@Canvas
        val face = mode == 1 || mode == 2
        val feet = mode in 2..4
        val screen = mode == 4 || mode == 5 || mode >= 6
        val out = dashY + dashH
        for (side in 0..1) {
            val col = if (side == 0) left else right
            val sx = if (side == 0) lx else rx
            val cx = sx + sw / 2
            val outer = vents[if (side == 0) 0 else 3]; val inner = vents[if (side == 0) 1 else 2]
            if (face) {
                // from both vents of this side to the person's chest and face
                airflow(Offset(outer, out), Offset(cx - sw * .12f, sy + sh * .45f), Offset(outer, sy - h * .02f), col, p, fan)
                airflow(Offset(inner, out), Offset(cx + sw * .12f, sy + sh * .45f), Offset(inner, sy - h * .02f), col, (p + .5f) % 1f, fan)
            }
            if (feet) {
                // under the dashboard, curling down to the footwell
                val fx = cx + (if (side == 0) -sw * .30f else sw * .30f)
                airflow(Offset(cx, out + h * .01f), Offset(fx, sy + sh * .10f), Offset(fx, out + h * .03f), col, (p + .3f) % 1f, fan)
                airflow(Offset(cx, out + h * .01f), Offset(cx, sy + sh * .05f), Offset(cx, out + h * .05f), col, (p + .8f) % 1f, fan)
            }
            if (screen) {
                // up and spreading across the windscreen
                for ((k, tx) in listOf(.18f, .34f).withIndex()) {
                    val x = if (side == 0) x0 + w * tx else x0 + w * (1 - tx)
                    airflow(Offset(cx, dashY), Offset(x, h * .125f), Offset(cx, h * .17f), col, (p + k * .5f) % 1f, fan)
                }
            }
        }
    }
}

/** A soft curved stream from [a] to [b] (bending through [c]) with dots moving along it. */
private fun DrawScope.airflow(a: Offset, b: Offset, c: Offset, color: Color, p: Float, fan: Int) {
    fun at(t: Float): Offset {
        val u = 1 - t
        return Offset(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
    }
    val path = Path().apply { moveTo(a.x, a.y); for (i in 1..20) at(i / 20f).let { lineTo(it.x, it.y) } }
    drawPath(path, color.copy(alpha = .20f), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
    drawPath(path, color.copy(alpha = .35f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    val dots = 2 + fan / 2
    val rad = (3 + fan * .35f).dp.toPx()
    for (i in 0 until dots) {
        val t = (p + i.toFloat() / dots) % 1f
        drawCircle(color.copy(alpha = 1f - t * .75f), radius = rad * (1f - t * .4f), center = at(t))
    }
}

/** Where the air goes: five choices beside the drawing. */
@Composable
private fun AirTo(c: ClimateState, a: Actions) {
    Column(
        Modifier.width(150.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Caption("Air to")
        MODES.forEach { (m, name) ->
            val active = c.windMode == m && c.on == true
            val bg by animateColorAsState(if (active) Od.Accent else Od.CardHi, label = "m")
            Box(
                Modifier.fillMaxWidth().height(40.dp).clip(CircleShape).background(bg)
                    .clickable { a.climate("mode_$m") }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) { T(name, 14.sp, if (active) Color.White else Od.Text, FontWeight.SemiBold) }
        }
    }
}

// ---------------------------------------------------------------- fan and the controls row

@Composable
private fun Fan(c: ClimateState, a: Actions) {
    val level = c.fanLevel ?: 0
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SmallRound(Icons.Rounded.Remove, "Fan down") { a.climate("fan-") }
        Icon(Icons.Outlined.Air, null, tint = Od.Dim, modifier = Modifier.size(22.dp))
        // tap a bar to set that fan level
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 1..c.fanMax) {
                Box(
                    Modifier.size(14.dp, (10 + i * 4).dp).clip(RoundedCornerShape(4.dp))
                        .background(if (i <= level && c.on == true) Od.Accent else Od.Line)
                        .clickable { a.climate("fan_$i") }.semantics { contentDescription = "Fan $i" },
                )
            }
        }
        SmallRound(Icons.Rounded.Add, "Fan up") { a.climate("fan+") }
    }
}

@Composable
private fun SmallRound(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Od.CardHi).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Od.Text, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun Controls(ui: Ui, a: Actions) {
    val c = ui.car.climate
    Panel(Modifier.fillMaxWidth(), pad = 14.dp) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Toggle(Icons.Outlined.PowerSettingsNew, "Power", c.on == true) { a.climate("power") }
            Toggle(null, "AUTO", ui.car[Ctl.AC_AUTO] == 1) { a.climate("auto") }
            Toggle(null, "A/C", c.compressorOn == true) { a.climate("ac") }
            Toggle(Icons.Outlined.Loop, "Recirculate", c.recirculation == true) { a.climate("recirc") }
            Toggle(Icons.Outlined.DeviceThermostat, "Front demist", ui.car[Ctl.DEFROST_FRONT] == 1) { a.climate("defrost_front") }
            Toggle(Icons.Outlined.DeviceThermostat, "Rear demist", ui.car[Ctl.DEFROST_REAR] == 1) { a.climate("defrost_rear") }
            Box(Modifier.size(1.dp, 36.dp).background(Od.Line))
            Toggle(Icons.Outlined.OpenInNew, "BYD climate", false) { a.climate("open") }
        }
    }
}

@Composable
private fun Toggle(icon: ImageVector?, label: String, active: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) Od.Accent else Od.CardHi, label = "t")
    val fg = if (active) Color.White else Od.Text
    Row(
        Modifier.height(52.dp).clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        T(label, 15.sp, fg, FontWeight.SemiBold)
    }
}
