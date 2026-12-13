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
                    Cabin(c, Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp))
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
    val body = Od.Card
    val line = Od.LineHi
    val seat = Od.CardHi
    val glass = Od.Accent.copy(alpha = .10f)
    Canvas(modifier) {
        // the car from above, nose up, sized to fit
        val h = size.height
        val w = minOf(size.width, h * .62f)
        val x0 = (size.width - w) / 2f
        val r = w * .28f
        drawRoundRect(body, Offset(x0, 0f), Size(w, h), CornerRadius(r, r))
        drawRoundRect(line, Offset(x0, 0f), Size(w, h), CornerRadius(r, r), style = Stroke(2.dp.toPx()))
        // windscreen
        val ws = Path().apply {
            moveTo(x0 + w * .14f, h * .22f); lineTo(x0 + w * .86f, h * .22f)
            lineTo(x0 + w * .76f, h * .10f); lineTo(x0 + w * .24f, h * .10f); close()
        }
        drawPath(ws, glass); drawPath(ws, line, style = Stroke(1.5.dp.toPx()))
        // dashboard with its vents
        drawRoundRect(seat, Offset(x0 + w * .10f, h * .24f), Size(w * .80f, h * .045f), CornerRadius(8f, 8f))
        // front seats and rear bench
        val sw = w * .30f; val sh = h * .20f
        val lx = x0 + w * .12f; val rx = x0 + w * .58f; val sy = h * .40f
        for (sx in listOf(lx, rx)) {
            drawRoundRect(seat, Offset(sx, sy), Size(sw, sh), CornerRadius(sw * .25f, sw * .25f))
            drawRoundRect(seat, Offset(sx + sw * .15f, sy + sh * .88f), Size(sw * .70f, sh * .16f), CornerRadius(10f, 10f))
        }
        drawRoundRect(seat, Offset(x0 + w * .12f, h * .70f), Size(w * .76f, h * .16f), CornerRadius(w * .08f, w * .08f))
        // rear window
        drawRoundRect(glass, Offset(x0 + w * .22f, h * .90f), Size(w * .56f, h * .05f), CornerRadius(12f, 12f))

        if (!on) return@Canvas
        val face = mode == 1 || mode == 2
        val feet = mode in 2..4
        val screen = mode == 4 || mode == 5 || mode >= 6
        val ventY = h * .265f
        for ((side, col) in listOf(0 to left, 1 to right)) {
            val cx = if (side == 0) lx + sw / 2 else rx + sw / 2
            if (face) airflow(Offset(cx, ventY), Offset(cx, sy + sh * .12f), col, p, fan)
            if (feet) airflow(Offset(cx + (if (side == 0) -sw * .3f else sw * .3f), ventY + h * .01f), Offset(cx + (if (side == 0) -sw * .32f else sw * .32f), sy - h * .02f), col, (p + .5f) % 1f, fan)
            if (screen) airflow(Offset(cx, ventY - h * .01f), Offset(cx, h * .13f), col, (p + .25f) % 1f, fan)
        }
    }
}

/** A soft stream with moving dots from [a] to [b]. */
private fun DrawScope.airflow(a: Offset, b: Offset, color: Color, p: Float, fan: Int) {
    drawLine(color.copy(alpha = .22f), a, b, strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
    val dots = 2 + fan / 2
    for (i in 0 until dots) {
        val t = (p + i.toFloat() / dots) % 1f
        val pt = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        drawCircle(color.copy(alpha = 1f - t * .7f), radius = 4.dp.toPx(), center = pt)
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
            MODES.forEach { (m, name) -> Toggle(null, name, c.windMode == m) { a.climate("mode_$m") } }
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
