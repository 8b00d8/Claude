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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.vehicle.ClimateState
import io.github.opendrive.byd.vehicle.Ctl
import kotlin.math.sin
import kotlin.math.sqrt

/** The car's temperature range, for the scale under each temperature. */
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

// air directions, BYD numbering: 1 face, 2 face+feet, 3 feet, 4 feet+windscreen, 5 windscreen
private const val FACE = 'f'
private const val FEET = 'l'
private const val SCREEN = 's'
private fun dirs(mode: Int?): Set<Char> = when (mode) {
    1 -> setOf(FACE); 2 -> setOf(FACE, FEET); 3 -> setOf(FEET); 4 -> setOf(FEET, SCREEN); 5 -> setOf(SCREEN); else -> emptySet()
}
private fun modeOf(d: Set<Char>): Int? = when (d) {
    setOf(FACE) -> 1; setOf(FACE, FEET) -> 2; setOf(FEET) -> 3; setOf(FEET, SCREEN) -> 4; setOf(SCREEN) -> 5; else -> null
}
/** Switching one direction on or off; a mix the car has no setting for becomes that direction alone. */
private fun toggled(mode: Int?, d: Char): Int = modeOf(dirs(mode).let { if (d in it) it - d else it + d }) ?: modeOf(setOf(d))!!

/**
 * The climate screen, laid out the way car makers lay theirs out: driver temperature at the left
 * edge and passenger at the right (tap the arrows or swipe the number up and down), the seat with
 * the air directions and the fan in the middle, and a row of function keys along the bottom:
 * power, AUTO, A/C, MAX cooling, recirculation, front and rear defrost, sync. Only the seat and
 * steering-wheel heating this car reports are shown.
 */
@Composable
fun ClimateScreen(ui: Ui, a: Actions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val c = ui.car.climate
    val on = c.on == true
    val left by animateColorAsState(tempColor(c.driverTempC, on), tween(600), label = "l")
    val right by animateColorAsState(tempColor(c.passengerTempC, on), tween(600), label = "r")
    val tall = maxHeight >= 440.dp
    val shape = RoundedCornerShape(Od.Radius)
    Column(
        Modifier.fillMaxSize().clip(shape)
            .background(Brush.verticalGradient(listOf(Od.Card, lerpColor(Od.Card, Od.Bg0, .55f))))
            .border(1.dp, Od.Line, shape)
            .then(if (tall) Modifier else Modifier.verticalScroll(rememberScrollState()))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().then(if (tall) Modifier.weight(1f) else Modifier.height(380.dp))) {
            TempColumn(ui, a, driver = true, left, Modifier.weight(.25f))
            Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 20.dp).background(Od.Line))
            Centre(ui, a, left, Modifier.weight(.5f).fillMaxHeight().padding(horizontal = 18.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 20.dp).background(Od.Line))
            TempColumn(ui, a, driver = false, right, Modifier.weight(.25f))
        }
        Keys(ui, a)
    }
}

// ---------------------------------------------------------------- left and right edges

@Composable
private fun TempColumn(ui: Ui, a: Actions, driver: Boolean, color: Color, modifier: Modifier) {
    val c = ui.car.climate
    val on = c.on == true
    val t = if (driver) c.driverTempC else c.passengerTempC
    val key = if (driver) "d" else "p"
    val who = if (driver) "Driver" else "Passenger"
    val acc = remember { floatArrayOf(0f) }
    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Caption(who)
        Spacer(Modifier.weight(1f))
        Chevron(Icons.Rounded.KeyboardArrowUp, "$who warmer") { a.climate("temp_$key+") }
        // swipe the number up for warmer, down for colder, like the car's own screen
        Box(
            Modifier.pointerInput(key) {
                val step = 26.dp.toPx()
                detectVerticalDragGestures(onDragEnd = { acc[0] = 0f }, onDragCancel = { acc[0] = 0f }) { change, dy ->
                    change.consume()
                    acc[0] += dy
                    while (acc[0] <= -step) { acc[0] += step; a.climate("temp_$key+") }
                    while (acc[0] >= step) { acc[0] -= step; a.climate("temp_$key-") }
                }
            }.padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.Top) {
                T(t?.let { "%.1f".format(it) } ?: "--", 72.sp, if (on) Od.Text else Od.Dim, FontWeight.ExtraLight, spacing = (-2).sp)
                T("°C", 18.sp, Od.Dim, modifier = Modifier.padding(top = 14.dp, start = 2.dp))
            }
        }
        Chevron(Icons.Rounded.KeyboardArrowDown, "$who colder") { a.climate("temp_$key-") }
        Spacer(Modifier.height(14.dp))
        Scale(frac(t), on && t != null, color)
        Spacer(Modifier.weight(1f))
        val heat = if (driver) Ctl.SEAT_HEAT_DRIVER else Ctl.SEAT_HEAT_PASS
        val vent = if (driver) Ctl.SEAT_VENT_DRIVER else Ctl.SEAT_VENT_PASS
        val hasHeat = ui.car.has(heat)
        val hasVent = ui.car.has(vent)
        val hasWheel = driver && ui.car.has(Ctl.WHEEL_HEAT)
        if (hasHeat || hasVent || hasWheel) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasHeat) Level(Icons.Outlined.LocalFireDepartment, "Seat heating", ui.car[heat] ?: 0, Od.Amber) { a.climate("seat_heat_$key") }
            if (hasVent) Level(Icons.Outlined.Air, "Seat ventilation", ui.car[vent] ?: 0, Color(0xFF38D5FF)) { a.climate("seat_vent_$key") }
            if (hasWheel) Level(Icons.Outlined.TripOrigin, "Steering wheel heating", ui.car[Ctl.WHEEL_HEAT] ?: 0, Od.Amber, max = 1) { a.climate("wheel_heat") }
        }
    }
}

@Composable
private fun Chevron(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(64.dp, 48.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Od.Dim, modifier = Modifier.size(40.dp)) }
}

/** A thin blue-to-red bar with a marker at the set temperature. */
@Composable
private fun Scale(f: Float, lit: Boolean, color: Color) {
    val p by animateFloatAsState(f, tween(500), label = "p")
    val track = Od.Line
    Canvas(Modifier.width(150.dp).height(14.dp)) {
        val y = size.height / 2
        val h = 5.dp.toPx()
        val cols = (0..10).map { heat(it / 10f).copy(alpha = if (lit) .9f else .25f) }
        drawLine(track, Offset(0f, y), Offset(size.width, y), h, cap = StrokeCap.Round)
        drawLine(Brush.horizontalGradient(cols), Offset(0f, y), Offset(size.width, y), h, cap = StrokeCap.Round)
        if (lit) {
            val x = p * size.width
            drawCircle(color.copy(alpha = .35f), size.height * .65f, Offset(x, y))
            drawCircle(Color.White, size.height * .38f, Offset(x, y))
        }
    }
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

// ---------------------------------------------------------------- middle: seat, air directions, fan

@Composable
private fun Centre(ui: Ui, a: Actions, color: Color, modifier: Modifier) {
    val c = ui.car.climate
    val on = c.on == true
    val d = if (on) dirs(c.windMode) else emptySet()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Caption(if (on) (if (ui.car[Ctl.AC_AUTO] == 1) "Auto" else "Climate on") else "Climate off", Modifier.weight(1f), if (on) Od.Accent else Od.Dim)
            val inside = c.insideTempC?.let { "Inside ${"%.0f".format(it)}°" }
            val outside = ui.car.outsideTempC?.let { "Outside ${"%.0f".format(it)}°" }
            listOfNotNull(inside, outside).takeIf { it.isNotEmpty() }?.let { T(it.joinToString("  ·  "), 13.sp, Od.Dim) }
        }
        Seat(d, color, c.fanLevel ?: 0, Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Direction("Face", FACE in d) { a.climate("mode_${toggled(c.windMode, FACE)}") }
            Direction("Feet", FEET in d) { a.climate("mode_${toggled(c.windMode, FEET)}") }
            Direction("Windscreen", SCREEN in d) { a.climate("mode_${toggled(c.windMode, SCREEN)}") }
        }
        Spacer(Modifier.height(14.dp))
        Fan(c, a)
    }
}

@Composable
private fun Direction(label: String, active: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) Od.Accent else Od.CardHi, label = "d")
    Box(
        Modifier.height(42.dp).clip(CircleShape).background(bg)
            .border(1.dp, if (active) Color.Transparent else Od.Line, CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = "Air to $label" }.padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { T(label, 14.sp, if (active) Od.OnAccent else Od.Text, FontWeight.SemiBold) }
}

/**
 * The driver from the side in the seat, facing the windscreen on the left, with the three air
 * paths: to the face, to the feet, up the windscreen. The ones in use flow in the set colour.
 */
@Composable
private fun Seat(d: Set<Char>, color: Color, fan: Int, modifier: Modifier) {
    val flow = rememberInfiniteTransition(label = "flow")
    val speed = if (fan <= 0) 4000 else 2600 - fan.coerceAtMost(7) * 260
    val p by flow.animateFloat(0f, 1f, infiniteRepeatable(tween(speed, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val person = Od.Text.copy(alpha = .55f)
    val seat = lerpColor(Od.CardHi, Od.Text, .16f)
    val faint = Od.Text.copy(alpha = .14f)
    val glass = Od.Accent
    Canvas(modifier) {
        // a 130 x 100 drawing, as large as fits, centred
        val s = minOf(size.width / 130f, size.height / 100f)
        val ox = (size.width - 130f * s) / 2f
        val oy = (size.height - 100f * s) / 2f
        fun q(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)
        fun limb(a: Offset, b: Offset, w: Float, col: Color) = drawLine(col, a, b, w * s, cap = StrokeCap.Round)

        // windscreen, dashboard, steering wheel
        limb(q(40f, 4f), q(14f, 52f), 3f, glass.copy(alpha = .45f))
        val dash = Path().apply {
            q(12f, 52f).let { moveTo(it.x, it.y) }; q(46f, 50f).let { lineTo(it.x, it.y) }
            q(50f, 58f).let { lineTo(it.x, it.y) }; q(16f, 64f).let { lineTo(it.x, it.y) }; close()
        }
        drawPath(dash, seat)
        limb(q(52f, 32f), q(58f, 54f), 3.2f, seat)
        // the seat
        limb(q(100f, 20f), q(106f, 74f), 9f, seat)
        limb(q(106f, 75f), q(72f, 77f), 9f, seat)
        limb(q(98f, 8f), q(99f, 14f), 8f, seat)
        limb(q(94f, 82f), q(90f, 94f), 3f, seat)
        // the driver
        drawCircle(person, 7f * s, q(89f, 20f))
        limb(q(91f, 31f), q(95f, 64f), 7f, person)
        limb(q(95f, 65f), q(68f, 67f), 7f, person)
        limb(q(67f, 68f), q(60f, 91f), 6f, person)
        limb(q(60f, 92f), q(51f, 92f), 5f, person)
        limb(q(90f, 37f), q(77f, 50f), 5f, person)
        limb(q(77f, 50f), q(58f, 44f), 5f, person)

        // the three air paths: dashed when off, flowing when on
        val paths = listOf(
            FACE to Triple(q(46f, 46f), q(62f, 26f), q(80f, 21f)),
            FEET to Triple(q(30f, 62f), q(34f, 82f), q(50f, 86f)),
            SCREEN to Triple(q(28f, 49f), q(21f, 32f), q(35f, 12f)),
        )
        for ((k, pts) in paths) {
            val (a0, c0, b0) = pts
            if (k in d) flowPath(a0, c0, b0, color, p, fan, s)
            else drawPath(curve(a0, c0, b0), faint, style = Stroke(1.6f * s, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * s, 4f * s))))
        }
    }
}

private fun curve(a: Offset, c: Offset, b: Offset) = Path().apply {
    moveTo(a.x, a.y)
    for (i in 1..24) {
        val t = i / 24f; val u = 1 - t
        lineTo(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
    }
}

/** A stream with moving dots and an arrowhead, from [a] to [b] bending towards [c]. */
private fun DrawScope.flowPath(a: Offset, c: Offset, b: Offset, color: Color, p: Float, fan: Int, s: Float) {
    fun at(t: Float): Offset {
        val u = 1 - t
        return Offset(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
    }
    val path = curve(a, c, b)
    drawPath(path, color.copy(alpha = .20f), style = Stroke(6f * s, cap = StrokeCap.Round))
    drawPath(path, color.copy(alpha = .75f), style = Stroke(1.6f * s, cap = StrokeCap.Round))
    val dots = 2 + fan / 2
    for (i in 0 until dots) {
        val t = (p + i.toFloat() / dots) % 1f
        drawCircle(color.copy(alpha = 1f - t * .6f), (1.6f + fan * .15f) * s, at(t))
    }
    // arrowhead at the end
    val e = at(1f); val f = at(.9f)
    val dx = e.x - f.x; val dy = e.y - f.y
    val len = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f)
    val ux = dx / len; val uy = dy / len
    val hs = 4.5f * s
    drawLine(color, e, Offset(e.x - ux * hs - uy * hs * .7f, e.y - uy * hs + ux * hs * .7f), 1.8f * s, cap = StrokeCap.Round)
    drawLine(color, e, Offset(e.x - ux * hs + uy * hs * .7f, e.y - uy * hs - ux * hs * .7f), 1.8f * s, cap = StrokeCap.Round)
}

@Composable
private fun Fan(c: ClimateState, a: Actions) {
    val level = c.fanLevel ?: 0
    val on = c.on == true
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Round(Icons.Rounded.Remove, "Fan down") { a.climate("fan-") }
        Icon(Icons.Outlined.Air, null, tint = if (on) Od.Accent else Od.Dim, modifier = Modifier.size(22.dp))
        // tap a bar to set that fan level
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 1..c.fanMax) {
                Box(
                    Modifier.size(16.dp, (10 + i * 4).dp).clip(RoundedCornerShape(4.dp))
                        .background(if (on && i <= level) Od.Accent else Od.Line)
                        .clickable { a.climate("fan_$i") }.semantics { contentDescription = "Fan $i" },
                )
            }
        }
        T(if (on) "$level" else "–", 18.sp, if (on) Od.Text else Od.Dim, FontWeight.Medium, Modifier.width(22.dp))
        Round(Icons.Rounded.Add, "Fan up") { a.climate("fan+") }
    }
}

@Composable
private fun Round(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Od.CardHi).border(1.dp, Od.Line, CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Od.Text, modifier = Modifier.size(22.dp)) }
}

// ---------------------------------------------------------------- the key row along the bottom

private enum class Glyph { FRONT_DEFROST, REAR_DEFROST }

@Composable
private fun Keys(ui: Ui, a: Actions) {
    val c = ui.car.climate
    val on = c.on == true
    val max = on && c.compressorOn == true && c.driverTempC == T_MIN && c.fanLevel == c.fanMax
    val synced = on && c.driverTempC != null && c.driverTempC == c.passengerTempC
    Row(Modifier.fillMaxWidth().height(78.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Key(Modifier.weight(1f), "Power", on, Icons.Outlined.PowerSettingsNew) { a.climate("power") }
        Key(Modifier.weight(1f), "AUTO", ui.car[Ctl.AC_AUTO] == 1, text = "AUTO") { a.climate("auto") }
        Key(Modifier.weight(1f), "A/C", c.compressorOn == true, text = "A/C") { a.climate("ac") }
        Key(Modifier.weight(1f), "Max cool", max, text = "MAX") { a.climate("scene_cool") }
        Key(Modifier.weight(1f), "Recirculate", c.recirculation == true, Icons.Outlined.Loop) { a.climate("recirc") }
        Key(Modifier.weight(1f), "Front", ui.car[Ctl.DEFROST_FRONT] == 1, glyph = Glyph.FRONT_DEFROST) { a.climate("defrost_front") }
        Key(Modifier.weight(1f), "Rear", ui.car[Ctl.DEFROST_REAR] == 1, glyph = Glyph.REAR_DEFROST) { a.climate("defrost_rear") }
        Key(Modifier.weight(1f), "Sync", synced, Icons.Outlined.Sync) { a.climate("sync") }
        Key(Modifier.weight(1f), "BYD", false, Icons.Outlined.OpenInNew) { a.climate("open") }
    }
}

/** A function key: a symbol (icon, short text or drawn glyph) over its name, lit when on. */
@Composable
private fun Key(
    modifier: Modifier, label: String, active: Boolean, icon: ImageVector? = null,
    text: String? = null, glyph: Glyph? = null, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val bg by animateColorAsState(if (active) Od.Accent.copy(alpha = .18f) else Od.CardHi, label = "k")
    val fg = if (active) Od.Accent else Od.Text
    Column(
        modifier.fillMaxHeight().clip(shape).background(bg)
            .border(1.dp, if (active) Od.Accent.copy(alpha = .7f) else Od.Line, shape)
            .clickable(onClick = onClick).semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
            when {
                text != null -> T(text, 17.sp, fg, FontWeight.Bold)
                glyph != null -> DefrostGlyph(glyph, fg)
                icon != null -> Icon(icon, null, tint = fg, modifier = Modifier.size(24.dp))
            }
        }
        if (text == null) T(label, 12.sp, if (active) Od.Accent else Od.Dim, FontWeight.Medium)
        // a small light under the symbol, like the lamp on a real key
        else Box(Modifier.padding(top = 4.dp).size(18.dp, 3.dp).clip(CircleShape).background(if (active) Od.Accent else Od.Line))
    }
}

/** Front demist: a windscreen with rising waves. Rear demist: a rear window with waves. */
@Composable
private fun DefrostGlyph(g: Glyph, color: Color) = Canvas(Modifier.size(26.dp)) {
    val u = size.minDimension / 24f
    fun q(x: Float, y: Float) = Offset(x * u, y * u)
    val st = Stroke(1.8f * u, cap = StrokeCap.Round)
    if (g == Glyph.FRONT_DEFROST) {
        val w = Path().apply {
            q(2f, 20f).let { moveTo(it.x, it.y) }; q(5.5f, 5f).let { lineTo(it.x, it.y) }
            q(18.5f, 5f).let { lineTo(it.x, it.y) }; q(22f, 20f).let { lineTo(it.x, it.y) }
        }
        drawPath(w, color, style = st)
    } else {
        val r = Path().apply {
            q(3f, 6f).let { moveTo(it.x, it.y) }; q(21f, 6f).let { lineTo(it.x, it.y) }
            q(21f, 19f).let { lineTo(it.x, it.y) }; q(3f, 19f).let { lineTo(it.x, it.y) }; close()
        }
        drawPath(r, color, style = st)
    }
    // three wavy lines going up
    for (x in listOf(8f, 12f, 16f)) {
        val wave = Path().apply {
            q(x, 17f).let { moveTo(it.x, it.y) }
            for (i in 1..12) {
                val y = 17f - i * (9f / 12f)
                q(x + sin(i / 12f * 2f * Math.PI.toFloat()) * 1.3f, y).let { lineTo(it.x, it.y) }
            }
        }
        drawPath(wave, color, style = Stroke(1.5f * u, cap = StrokeCap.Round))
    }
}
