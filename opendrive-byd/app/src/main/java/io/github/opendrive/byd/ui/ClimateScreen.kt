package io.github.opendrive.byd.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Air direction, BYD numbering (see ClimateState.windMode). */
private val MODES = listOf(1 to "Face", 2 to "Face and feet", 3 to "Feet", 4 to "Feet and windscreen", 5 to "Windscreen")

/** The car's temperature range, for the dials. */
private const val T_MIN = 17f
private const val T_MAX = 33f

/** Cold blue through pale to warm amber and hot red. */
private fun heat(f: Float): Color = when {
    f < .40f -> lerpColor(Color(0xFF3D8BFF), Color(0xFF8FD3FF), f / .40f)
    f < .55f -> lerpColor(Color(0xFF8FD3FF), Color(0xFFFFC978), (f - .40f) / .15f)
    else -> lerpColor(Color(0xFFFFC978), Color(0xFFFF5A4A), ((f - .55f) / .45f).coerceAtMost(1f))
}

private fun frac(t: Float?) = t?.let { ((it - T_MIN) / (T_MAX - T_MIN)).coerceIn(0f, 1f) } ?: 0f

private fun tempColor(t: Float?, on: Boolean): Color = if (!on || t == null) Od.Faint else heat(frac(t))

/**
 * The full climate screen: one dark stage, a round dial for each side (its arc and the glow behind
 * it coloured by the temperature), and in the middle a drawing of the car from above with the
 * cabin shown through the glass and the air flowing where it is set to go. Only the controls this
 * car reports are shown.
 */
@Composable
fun ClimateScreen(ui: Ui, a: Actions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val c = ui.car.climate
    val on = c.on == true
    val left by animateColorAsState(tempColor(c.driverTempC, on), tween(700), label = "l")
    val right by animateColorAsState(tempColor(c.passengerTempC, on), tween(700), label = "r")
    val glow by animateFloatAsState(if (on) 1f else 0f, tween(700), label = "g")
    val tall = maxHeight >= 440.dp
    val shape = RoundedCornerShape(Od.Radius)
    val base = Od.Bg0
    val top = lerpColor(Od.Card, Od.Bg0, .15f)
    Column(
        Modifier.fillMaxSize().clip(shape)
            .background(Brush.verticalGradient(listOf(top, base)))
            .drawBehind {
                // each side's colour glowing softly behind its dial
                for ((col, x) in listOf(left to .17f, right to .83f)) {
                    val ctr = Offset(size.width * x, size.height * .42f)
                    val rad = size.width * .30f
                    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .26f * glow), Color.Transparent), ctr, rad), rad, ctr)
                }
            }
            .border(1.dp, Od.Line, shape)
            .then(if (tall) Modifier else Modifier.verticalScroll(rememberScrollState()))
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().then(if (tall) Modifier.weight(1f) else Modifier.height(400.dp)),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Zone(ui, a, driver = true, left, Modifier.weight(.29f).fillMaxHeight())
            Centre(ui, a, left, right, Modifier.weight(.42f).fillMaxHeight())
            Zone(ui, a, driver = false, right, Modifier.weight(.29f).fillMaxHeight())
        }
        Controls(ui, a)
    }
}

// ---------------------------------------------------------------- each side: dial and seat buttons

@Composable
private fun Zone(ui: Ui, a: Actions, driver: Boolean, color: Color, modifier: Modifier) {
    val c = ui.car.climate
    val t = if (driver) c.driverTempC else c.passengerTempC
    val key = if (driver) "d" else "p"
    val heat = if (driver) Ctl.SEAT_HEAT_DRIVER else Ctl.SEAT_HEAT_PASS
    val vent = if (driver) Ctl.SEAT_VENT_DRIVER else Ctl.SEAT_VENT_PASS
    val hasHeat = ui.car.has(heat)
    val hasVent = ui.car.has(vent)
    val hasWheel = driver && ui.car.has(Ctl.WHEEL_HEAT)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Caption(if (driver) "Driver" else "Passenger")
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Dial(t, c.on == true, color, if (driver) "Driver" else "Passenger", key, a, minOf(maxWidth, maxHeight))
        }
        // only what this car has: seat heating and ventilation appear when the car reports them
        if (hasHeat || hasVent || hasWheel) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasHeat) Level(Icons.Outlined.LocalFireDepartment, "Seat heating", ui.car[heat] ?: 0, Od.Amber) { a.climate("seat_heat_$key") }
            if (hasVent) Level(Icons.Outlined.Air, "Seat ventilation", ui.car[vent] ?: 0, Color(0xFF38D5FF)) { a.climate("seat_vent_$key") }
            if (hasWheel) Level(Icons.Outlined.TripOrigin, "Steering wheel heating", ui.car[Ctl.WHEEL_HEAT] ?: 0, Od.Amber, max = 1) { a.climate("wheel_heat") }
        }
    }
}

/** A round dial: a 270° arc filled up to the set temperature, ticks around it, − and + in the gap. */
@Composable
private fun Dial(t: Float?, on: Boolean, color: Color, who: String, key: String, a: Actions, d: Dp) {
    val f by animateFloatAsState(frac(t), tween(500), label = "f")
    val track = Od.Line
    val tick = Od.LineHi
    Box(Modifier.size(d), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * .055f
            val cx = size.width / 2
            val cy = size.height / 2
            val r = size.minDimension / 2 - stroke * 2.1f
            val tl = Offset(cx - r, cy - r)
            val box = Size(r * 2, r * 2)
            val start = 135f
            val sweep = 270f
            // ticks every 0.5 °C, longer every 2 °C
            val n = ((T_MAX - T_MIN) * 2).toInt()
            for (i in 0..n) {
                val ang = Math.toRadians((start + sweep * i / n).toDouble())
                val major = i % 4 == 0
                val r1 = size.minDimension / 2 - stroke * .2f
                val r0 = r1 - stroke * (if (major) 1.15f else .7f)
                val lit = on && t != null && i.toFloat() / n <= f + .001f
                drawLine(
                    if (lit) heat(i.toFloat() / n).copy(alpha = .9f) else tick,
                    Offset(cx + cos(ang).toFloat() * r0, cy + sin(ang).toFloat() * r0),
                    Offset(cx + cos(ang).toFloat() * r1, cy + sin(ang).toFloat() * r1),
                    strokeWidth = (if (major) 2.dp else 1.dp).toPx(), cap = StrokeCap.Round,
                )
            }
            drawArc(track, start, sweep, false, tl, box, style = Stroke(stroke, cap = StrokeCap.Round))
            if (!on || t == null) return@Canvas
            // a wide faint glow, then the arc itself shading from blue up to the set colour
            drawArc(color.copy(alpha = .18f), start, sweep * f, false, tl, box, style = Stroke(stroke * 2.4f, cap = StrokeCap.Round))
            val steps = (72 * f).toInt().coerceAtLeast(1)
            for (i in 0 until steps) {
                val a0 = start + sweep * f * i / steps
                drawArc(heat(f * i / steps), a0, sweep * f / steps + .8f, false, tl, box, style = Stroke(stroke, cap = StrokeCap.Butt))
            }
            fun at(deg: Float): Offset {
                val rad = Math.toRadians(deg.toDouble())
                return Offset(cx + cos(rad).toFloat() * r, cy + sin(rad).toFloat() * r)
            }
            drawCircle(heat(0f), stroke / 2, at(start))
            val end = at(start + sweep * f)
            drawCircle(color.copy(alpha = .35f), stroke * 1.35f, end)
            drawCircle(Color.White, stroke * .62f, end)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Top) {
                T(t?.let { "%.1f".format(it) } ?: "--", (d.value * .21f).sp, if (on) Od.Text else Od.Dim, FontWeight.ExtraLight, spacing = (-1).sp)
                T("°", (d.value * .09f).sp, Od.Dim, modifier = Modifier.padding(top = (d.value * .03f).dp))
            }
            T(if (on) "°C" else "Off", (d.value * .055f).coerceIn(11f, 16f).sp, if (on) color else Od.Faint, FontWeight.SemiBold, spacing = 1.sp)
        }
        // − and + sit in the open bottom of the ring
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = d * .02f),
            horizontalArrangement = Arrangement.spacedBy(d * .12f),
        ) {
            Round(Icons.Rounded.Remove, "$who colder", d * .2f) { a.climate("temp_$key-") }
            Round(Icons.Rounded.Add, "$who warmer", d * .2f) { a.climate("temp_$key+") }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, desc: String, size: Dp, onClick: () -> Unit) {
    val s = size.coerceIn(40.dp, 68.dp)
    Box(
        Modifier.size(s).clip(CircleShape).background(Od.CardHi).border(1.dp, Od.Line, CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Od.Text, modifier = Modifier.size(s * .46f)) }
}

/** A seat-heating style button: small bars show the level. */
@Composable
private fun Level(icon: ImageVector, desc: String, level: Int, color: Color, max: Int = 3, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.clip(shape).background(if (level > 0) color.copy(alpha = .16f) else Od.CardHi)
            .border(1.dp, if (level > 0) color.copy(alpha = .5f) else Od.Line, shape)
            .clickable(onClick = onClick).semantics { contentDescription = desc }.padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (level > 0) color else Od.Dim, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(max) { i -> Box(Modifier.size(9.dp, 4.dp).clip(CircleShape).background(if (i < level) color else Od.Line)) }
        }
    }
}

// ---------------------------------------------------------------- the middle: car, fan, air direction

@Composable
private fun Centre(ui: Ui, a: Actions, left: Color, right: Color, modifier: Modifier) {
    val c = ui.car.climate
    val on = c.on == true
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // one tap scenes: several settings at once
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val icons = maxWidth >= 420.dp
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Scene(Icons.Outlined.AcUnit, "Cool down", Color(0xFF3D8BFF), icons, Modifier.weight(1f)) { a.climate("scene_cool") }
                Scene(Icons.Outlined.WbSunny, "Warm up", Color(0xFFFF8A4A), icons, Modifier.weight(1f)) { a.climate("scene_warm") }
                Scene(Icons.Outlined.Visibility, "Clear view", Color(0xFF2DD4BF), icons, Modifier.weight(1f)) { a.climate("scene_clear") }
            }
        }
        c.insideTempC?.let { T("Inside ${"%.0f".format(it)}°" + (ui.car.outsideTempC?.let { o -> "  ·  Outside ${"%.0f".format(o)}°" } ?: ""), 13.sp, Od.Dim, modifier = Modifier.padding(top = 8.dp)) }
        val seats = listOf(Ctl.SEAT_HEAT_DRIVER, Ctl.SEAT_HEAT_PASS, Ctl.SEAT_VENT_DRIVER, Ctl.SEAT_VENT_PASS).map { ui.car[it] ?: 0 }
        Car(c, left, right, seats, Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp))
        Fan(c, a)
        Spacer(Modifier.height(12.dp))
        AirModes(c, a)
    }
}

/**
 * A white sedan from above, nose up, with the cabin seen through the glass: lit dashboard vents,
 * seats glowing with each side's colour (and with seat heating or ventilation), and the air
 * streaming where it is set to go, faster with more fan.
 */
@Composable
private fun Car(c: ClimateState, left: Color, right: Color, seats: List<Int>, modifier: Modifier) {
    val on = c.on == true
    val fan = (c.fanLevel ?: 0).coerceIn(0, 7)
    val flow = rememberInfiniteTransition(label = "flow")
    val speed = if (fan == 0) 4000 else 2600 - fan * 260
    val p by flow.animateFloat(0f, 1f, infiniteRepeatable(tween(speed, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val mode = c.windMode ?: 1
    val accent = Od.Accent
    val outline = Od.LineHi
    Canvas(modifier) {
        val h = size.height
        val w = minOf(size.width * .62f, h * .43f)
        val x0 = (size.width - w) / 2f
        fun o(x: Float, y: Float) = Offset(x0 + x * w, y * h)
        fun Path.mv(x: Float, y: Float) = o(x, y).let { moveTo(it.x, it.y) }
        fun Path.ln(x: Float, y: Float) = o(x, y).let { lineTo(it.x, it.y) }
        fun Path.cu(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            val a1 = o(x1, y1); val a2 = o(x2, y2); val a3 = o(x3, y3)
            cubicTo(a1.x, a1.y, a2.x, a2.y, a3.x, a3.y)
        }

        // a soft light under the car
        val mid = o(.5f, .5f)
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .14f), Color.Transparent), mid, h * .55f), h * .55f, mid)

        // wheels just showing at the sides, and the mirrors
        val tyre = Color(0xFF0B0D11)
        for (y in listOf(.16f, .69f)) for (x in listOf(-.035f, .925f)) {
            drawRoundRect(tyre, o(x, y), Size(w * .11f, h * .14f), CornerRadius(w * .04f, w * .04f))
        }
        val paint = Color(0xFFF4F6F9)
        val shade = Color(0xFFC3CBD6)
        for (side in listOf(-1f, 1f)) {
            val bx = if (side < 0) .08f else .92f
            val m = Path().apply {
                mv(bx, .285f); ln(bx + side * .13f, .300f); ln(bx + side * .12f, .330f); ln(bx, .335f); close()
            }
            drawPath(m, shade)
        }

        // the body: one smooth outline, pearl white with darker flanks
        val body = Path().apply {
            mv(.5f, 0f)
            cu(.76f, 0f, .93f, .015f, .965f, .11f)
            cu(.995f, .22f, 1f, .38f, 1f, .5f)
            cu(1f, .70f, .99f, .86f, .955f, .935f)
            cu(.92f, .99f, .72f, 1f, .5f, 1f)
            cu(.28f, 1f, .08f, .99f, .045f, .935f)
            cu(.01f, .86f, 0f, .70f, 0f, .5f)
            cu(0f, .38f, .005f, .22f, .035f, .11f)
            cu(.07f, .015f, .24f, 0f, .5f, 0f)
            close()
        }
        drawPath(body, Brush.horizontalGradient(listOf(shade, paint, Color.White, paint, shade), x0, x0 + w))
        drawPath(body, outline, style = Stroke(1.dp.toPx()))
        // bonnet creases
        drawLine(shade, o(.27f, .04f), o(.30f, .19f), 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(shade, o(.73f, .04f), o(.70f, .19f), 1.5.dp.toPx(), cap = StrokeCap.Round)

        // lights: thin daytime strips at the front, a full-width bar at the back
        val led = Color(0xFFBFE6FF)
        drawLine(led, o(.07f, .085f), o(.30f, .025f), 3.dp.toPx(), cap = StrokeCap.Round)
        drawLine(led, o(.93f, .085f), o(.70f, .025f), 3.dp.toPx(), cap = StrokeCap.Round)
        val tail = Color(0xFFFF3B4A)
        drawLine(tail.copy(alpha = .35f), o(.12f, .972f), o(.88f, .972f), 8.dp.toPx(), cap = StrokeCap.Round)
        drawLine(tail, o(.12f, .972f), o(.88f, .972f), 2.5.dp.toPx(), cap = StrokeCap.Round)

        // the cabin, seen through the glass
        val cabin = Path().apply {
            mv(.5f, .215f)
            cu(.78f, .215f, .89f, .245f, .90f, .33f)
            ln(.91f, .80f)
            cu(.91f, .865f, .78f, .885f, .5f, .885f)
            cu(.22f, .885f, .09f, .865f, .09f, .80f)
            ln(.10f, .33f)
            cu(.11f, .245f, .22f, .215f, .5f, .215f)
            close()
        }
        drawPath(cabin, Color(0xFF0D1117))
        drawPath(cabin, Color(0xFF2A3240), style = Stroke(1.5.dp.toPx()))
        // windscreen and rear glass tint
        clipPath(cabin) {
            drawRect(Brush.verticalGradient(listOf(accent.copy(alpha = .30f), Color.Transparent), o(0f, .215f).y, o(0f, .33f).y), o(.08f, .215f), Size(w * .84f, h * .115f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = .22f)), o(0f, .80f).y, o(0f, .885f).y), o(.08f, .80f), Size(w * .84f, h * .085f))
        }

        // dashboard with four vents, lit in each side's colour
        val dashY = .33f
        val dashB = .365f
        drawRoundRect(Color(0xFF1B212B), o(.13f, dashY), Size(w * .74f, h * (dashB - dashY)), CornerRadius(w * .04f, w * .04f))
        val vents = listOf(.22f, .38f, .62f, .78f)
        vents.forEachIndexed { i, vx ->
            val col = if (!on) Color(0xFF3A4352) else if (i < 2) left else right
            drawRoundRect(col, o(vx - .055f, dashY + .012f), Size(w * .11f, h * .011f), CornerRadius(8f, 8f))
        }
        // centre console
        drawRoundRect(Color(0xFF151A22), o(.46f, dashB), Size(w * .08f, h * .26f), CornerRadius(10f, 10f))

        // seats: glowing with the side's colour; amber with seat heating, cyan with ventilation
        val seatC = Color(0xFF2B323E)
        val backC = Color(0xFF222832)
        val seatX = listOf(.17f, .55f)
        val sw = .28f
        for ((i, sx) in seatX.withIndex()) {
            val col = if (i == 0) left else right
            val ctr = o(sx + sw / 2, .51f)
            if (on) drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .35f), Color.Transparent), ctr, w * .26f), w * .26f, ctr)
            val heatLvl = seats[i]
            val ventLvl = seats[2 + i]
            if (heatLvl > 0) drawCircle(Brush.radialGradient(listOf(Od.Amber.copy(alpha = (.20f + heatLvl * .12f).coerceAtMost(.6f)), Color.Transparent), ctr, w * .2f), w * .2f, ctr)
            if (ventLvl > 0) drawCircle(Brush.radialGradient(listOf(Color(0xFF38D5FF).copy(alpha = (.20f + ventLvl * .12f).coerceAtMost(.6f)), Color.Transparent), ctr, w * .2f), w * .2f, ctr)
            drawRoundRect(seatC, o(sx, .435f), Size(w * sw, h * .125f), CornerRadius(w * .07f, w * .07f))
            drawRoundRect(backC, o(sx + .01f, .555f), Size(w * (sw - .02f), h * .045f), CornerRadius(w * .04f, w * .04f))
            drawRoundRect(Color(0xFF353D4A), o(sx + sw * .28f, .595f), Size(w * sw * .44f, h * .022f), CornerRadius(8f, 8f))
        }
        drawRoundRect(seatC, o(.15f, .665f), Size(w * .70f, h * .09f), CornerRadius(w * .06f, w * .06f))
        drawRoundRect(backC, o(.16f, .748f), Size(w * .68f, h * .04f), CornerRadius(w * .04f, w * .04f))

        if (!on) return@Canvas
        val face = mode == 1 || mode == 2
        val feet = mode in 2..4
        val screen = mode >= 4
        for (side in 0..1) {
            val col = if (side == 0) left else right
            val cx = seatX[side] + sw / 2
            val outerV = vents[if (side == 0) 0 else 3]
            val innerV = vents[if (side == 0) 1 else 2]
            val out = if (side == 0) -1f else 1f
            if (face) {
                airflow(o(outerV, dashB), o(cx + .05f * out, .50f), o(outerV, .43f), col, p, fan)
                airflow(o(innerV, dashB), o(cx - .05f * out, .50f), o(innerV, .43f), col, (p + .5f) % 1f, fan)
            }
            if (feet) {
                airflow(o(cx, dashB + .005f), o(cx + out * .11f, .44f), o(cx + out * .02f, .425f), col, (p + .3f) % 1f, fan)
                airflow(o(cx, dashB + .005f), o(cx - out * .03f, .435f), o(cx, .42f), col, (p + .8f) % 1f, fan)
            }
            if (screen) for ((k, tx) in listOf(.18f, .36f).withIndex()) {
                val x = if (side == 0) tx else 1 - tx
                airflow(o(cx, dashY), o(x, .235f), o(cx, .27f), col, (p + k * .5f) % 1f, fan)
            }
        }
    }
}

/** A soft curved stream from [a] to [b] (bending towards [c]) with dots moving along it. */
private fun DrawScope.airflow(a: Offset, b: Offset, c: Offset, color: Color, p: Float, fan: Int) {
    fun at(t: Float): Offset {
        val u = 1 - t
        return Offset(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
    }
    val path = Path().apply { moveTo(a.x, a.y); for (i in 1..20) at(i / 20f).let { lineTo(it.x, it.y) } }
    drawPath(path, color.copy(alpha = .18f), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
    drawPath(path, color.copy(alpha = .45f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    val dots = 2 + fan / 2
    val rad = (2.5f + fan * .3f).dp.toPx()
    for (i in 0 until dots) {
        val t = (p + i.toFloat() / dots) % 1f
        drawCircle(color.copy(alpha = 1f - t * .75f), radius = rad * (1f - t * .4f), center = at(t))
    }
}

@Composable
private fun Fan(c: ClimateState, a: Actions) {
    val level = c.fanLevel ?: 0
    val on = c.on == true
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Round(Icons.Rounded.Remove, "Fan down", 44.dp) { a.climate("fan-") }
        Icon(Icons.Outlined.Air, null, tint = if (on) Od.Accent else Od.Dim, modifier = Modifier.size(22.dp))
        // tap a bar to set that fan level
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 1..c.fanMax) {
                val lit = on && i <= level
                Box(
                    Modifier.size(15.dp, (12 + i * 4).dp).clip(RoundedCornerShape(5.dp))
                        .background(if (lit) Od.Accent else Od.Line)
                        .clickable { a.climate("fan_$i") }.semantics { contentDescription = "Fan $i" },
                )
            }
        }
        T(if (on) "$level" else "–", 18.sp, if (on) Od.Text else Od.Dim, FontWeight.Medium, Modifier.width(22.dp))
        Round(Icons.Rounded.Add, "Fan up", 44.dp) { a.climate("fan+") }
    }
}

/** Where the air goes: five buttons, each a small seated person with arrows. */
@Composable
private fun AirModes(c: ClimateState, a: Actions) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MODES.forEach { (m, name) ->
            val active = c.windMode == m && c.on == true
            val bg by animateColorAsState(if (active) Od.Accent else Od.CardHi, label = "m")
            val fg = if (active) Color.White else Od.Text
            val shape = RoundedCornerShape(16.dp)
            Box(
                Modifier.size(62.dp, 52.dp).clip(shape).background(bg)
                    .border(1.dp, if (active) Color.Transparent else Od.Line, shape)
                    .clickable { a.climate("mode_$m") }.semantics { contentDescription = "Air to $name" },
                contentAlignment = Alignment.Center,
            ) { AirGlyph(m, fg, Modifier.size(32.dp)) }
        }
    }
}

@Composable
private fun AirGlyph(mode: Int, color: Color, modifier: Modifier) = Canvas(modifier) {
    val u = size.minDimension / 24f
    fun q(x: Float, y: Float) = Offset(x * u, y * u)
    val sw = 2f * u
    // a seated person facing left (towards the windscreen)
    drawCircle(color, 2.4f * u, q(16f, 5.5f))
    val person = Path().apply {
        q(15.6f, 9.2f).let { moveTo(it.x, it.y) }
        q(14.4f, 15.6f).let { lineTo(it.x, it.y) }
        q(8.6f, 16.2f).let { lineTo(it.x, it.y) }
        q(8.2f, 21.5f).let { lineTo(it.x, it.y) }
    }
    drawPath(person, color, style = Stroke(sw, cap = StrokeCap.Round))
    fun arrow(from: Offset, to: Offset) {
        drawLine(color, from, to, sw * .85f, cap = StrokeCap.Round)
        val dx = to.x - from.x
        val dy = to.y - from.y
        val len = sqrt(dx * dx + dy * dy)
        val ux = dx / len
        val uy = dy / len
        val hs = 2.6f * u
        drawLine(color, to, Offset(to.x - ux * hs - uy * hs * .8f, to.y - uy * hs + ux * hs * .8f), sw * .85f, cap = StrokeCap.Round)
        drawLine(color, to, Offset(to.x - ux * hs + uy * hs * .8f, to.y - uy * hs - ux * hs * .8f), sw * .85f, cap = StrokeCap.Round)
    }
    if (mode == 1 || mode == 2) arrow(q(2f, 8f), q(11.2f, 8f))
    if (mode in 2..4) arrow(q(1.5f, 21f), q(5.4f, 21f))
    if (mode >= 4) {
        drawLine(color, q(1.5f, 12.5f), q(5f, 2f), sw, cap = StrokeCap.Round)
        arrow(q(10f, 12f), q(6.2f, 8f))
    }
}

@Composable
private fun Scene(icon: ImageVector, label: String, color: Color, showIcon: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.height(44.dp).clip(shape)
            .background(Brush.horizontalGradient(listOf(color.copy(alpha = .28f), color.copy(alpha = .10f))))
            .border(1.dp, color.copy(alpha = .45f), shape)
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (showIcon) { Icon(icon, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        T(label, 14.sp, Od.Text, FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- the row at the bottom

@Composable
private fun Controls(ui: Ui, a: Actions) {
    val c = ui.car.climate
    val on = c.on == true
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // the power button glows when the climate is on
        val ring by animateColorAsState(if (on) Od.Accent.copy(alpha = .35f) else Color.Transparent, label = "ring")
        Box(
            Modifier.size(64.dp).drawBehind { drawCircle(ring, size.minDimension / 2) }.padding(5.dp).clip(CircleShape)
                .background(if (on) Od.Accent else Od.CardHi).border(1.dp, Od.Line, CircleShape)
                .clickable { a.climate("power") }.semantics { contentDescription = if (on) "Turn climate off" else "Turn climate on" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.PowerSettingsNew, null, tint = if (on) Color.White else Od.Text, modifier = Modifier.size(26.dp)) }
        Toggle(null, "AUTO", ui.car[Ctl.AC_AUTO] == 1) { a.climate("auto") }
        Toggle(Icons.Outlined.AcUnit, "A/C", c.compressorOn == true) { a.climate("ac") }
        Toggle(Icons.Outlined.Loop, "Recirculate", c.recirculation == true) { a.climate("recirc") }
        Toggle(Icons.Outlined.Waves, "Front demist", ui.car[Ctl.DEFROST_FRONT] == 1) { a.climate("defrost_front") }
        Toggle(Icons.Outlined.Waves, "Rear demist", ui.car[Ctl.DEFROST_REAR] == 1) { a.climate("defrost_rear") }
        Box(Modifier.size(1.dp, 36.dp).background(Od.Line))
        Toggle(Icons.Outlined.OpenInNew, "BYD climate", false) { a.climate("open") }
    }
}

@Composable
private fun Toggle(icon: ImageVector?, label: String, active: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) Od.Accent else Od.CardHi, label = "t")
    val fg = if (active) Color.White else Od.Text
    Row(
        Modifier.height(52.dp).clip(CircleShape).background(bg)
            .border(1.dp, if (active) Color.Transparent else Od.Line, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        T(label, 15.sp, fg, FontWeight.SemiBold)
    }
}
