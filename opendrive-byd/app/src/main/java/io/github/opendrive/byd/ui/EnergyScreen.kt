package io.github.opendrive.byd.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import io.github.opendrive.byd.vehicle.VehicleState
import kotlin.math.abs

/** What is moving the car right now. */
enum class Flow(val title: String, val text: String) {
    PARKED("Parked", "Nothing is driving the wheels"),
    CHARGING("Charging", "Power from the charger goes into the battery"),
    ELECTRIC("Electric drive", "The battery powers the electric motor, which drives the wheels"),
    RECOVER("Recovering energy", "Slowing down: the motor works as a generator and charges the battery"),
    SERIES("Engine charging", "The engine runs a generator: it charges the battery and powers the motor"),
    PARALLEL("Engine and motor", "At speed the engine drives the wheels too, with the motor helping"),
}

/** Acceleration in g, worked out from how fast the speed changes. */
@Composable
fun rememberAccel(speedKmh: Float?): State<Float> {
    val g = remember { mutableStateOf(0f) }
    var last by remember { mutableStateOf<Pair<Float, Long>?>(null) }
    LaunchedEffect(speedKmh) {
        val now = System.currentTimeMillis()
        val v = speedKmh ?: return@LaunchedEffect
        last?.let { (pv, pt) ->
            val dt = (now - pt) / 1000f
            if (dt in .2f..5f) g.value = g.value * .5f + (((v - pv) / 3.6f) / dt / 9.81f) * .5f
        }
        last = v to now
    }
    return g
}

/**
 * Works out what is powering the car. Uses the car's own power readings when it gives them,
 * else the speed, the engine's revs and whether the car is slowing down.
 */
fun flowOf(c: VehicleState, g: Float): Flow {
    val speed = c.speedKmh ?: 0f
    val engine = (c[Ctl.ENGINE_RPM] ?: 0) > 300 || (c[Ctl.ENGINE_POWER] ?: 0) > 0
    val motor = c[Ctl.MOTOR_POWER]
    return when {
        (c[Ctl.CHARGING] ?: 0) > 0 -> Flow.CHARGING
        speed < 1f -> if (engine) Flow.SERIES else Flow.PARKED
        (motor != null && motor < 0) || (motor == null && g < -.04f && !engine) -> Flow.RECOVER
        engine && speed >= 70f -> Flow.PARALLEL
        engine -> Flow.SERIES
        else -> Flow.ELECTRIC
    }
}

private val Charge = Color(0xFF34D399)
private val Fuel = Color(0xFFFFB547)

/** Energy: the power flow on the left, live charging and the battery on the right. */
@Composable
fun EnergyScreen(ui: Ui) {
    val c = ui.car
    val g by rememberAccel(c.speedKmh)
    val flow = flowOf(c, g)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        PowerFlow(c, flow, Modifier.weight(1.35f).fillMaxHeight())
        ChargingPanel(c, Modifier.weight(1f).fillMaxHeight())
    }
}

/**
 * The car seen from above, as a technical drawing: the battery in the floor, the engine and the
 * electric motor at the front axle, the charging port at the back. Energy runs along glowing lines:
 * blue from the battery, amber from the engine, green back into the battery.
 */
@Composable
fun PowerFlow(c: VehicleState, flow: Flow, modifier: Modifier, compact: Boolean = false) {
    val shape = RoundedCornerShape(Od.Radius)
    val phase by rememberInfiniteTransition(label = "flow").animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "phase")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(.55f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse")
    val accent = Od.Accent
    val moving = (c.speedKmh ?: 0f) >= 1f
    val engineOn = flow == Flow.SERIES || flow == Flow.PARALLEL
    val motorOn = flow == Flow.ELECTRIC || flow == Flow.RECOVER || flow == Flow.PARALLEL || (flow == Flow.SERIES && moving)
    val batCol = when (flow) { Flow.RECOVER, Flow.CHARGING, Flow.SERIES -> Charge; Flow.PARKED -> InkFaint; else -> accent }
    Box(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF101720), Color(0xFF06090D))))
            .border(1.dp, Color.White.copy(alpha = .08f), shape).padding(if (compact) 14.dp else 24.dp),
    ) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Caption("Power flow", color = InkDim)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(when (flow) { Flow.PARKED -> InkFaint; Flow.SERIES, Flow.PARALLEL -> Fuel; Flow.CHARGING, Flow.RECOVER -> Charge; else -> accent }.copy(alpha = pulse)))
                    Spacer(Modifier.weight(1f))
                    if (c.source != VehicleState.Source.BYD) T(if (c.source == VehicleState.Source.DEMO) "Demo values" else "No data from the car", 13.sp, Od.Amber)
                }
                T(flow.title, if (compact) 18.sp else 30.sp, Ink, FontWeight.Medium)
                if (!compact) T(flow.text, 15.sp, InkDim, lines = 2)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.padding(vertical = 6.dp).aspectRatio(2.15f)) {
                        val W = size.width; val H = size.height
                        fun P(x: Float, y: Float) = Offset(W * x, H * y)
                        val line = Color.White.copy(alpha = .16f)
                        // body, from above: front to the right
                        val body = androidx.compose.ui.graphics.Path().apply {
                            addRoundRect(androidx.compose.ui.geometry.RoundRect(W * .06f, H * .12f, W * .94f, H * .88f, CornerRadius(H * .3f, H * .3f)))
                        }
                        drawPath(body, Brush.verticalGradient(listOf(Color.White.copy(alpha = .05f), Color.White.copy(alpha = .015f))))
                        drawPath(body, Color.White.copy(alpha = .22f), style = Stroke(2.5f))
                        // windscreen, rear window and roof line
                        drawRoundRect(Color.White.copy(alpha = .06f), P(.60f, .22f), Size(W * .07f, H * .56f), CornerRadius(18f))
                        drawRoundRect(Color.White.copy(alpha = .05f), P(.25f, .25f), Size(W * .05f, H * .50f), CornerRadius(16f))
                        drawRoundRect(line, P(.30f, .22f), Size(W * .30f, H * .56f), CornerRadius(22f), style = Stroke(1.5f))
                        // wheels and axles
                        listOf(.22f, .80f).forEach { x ->
                            val front = x > .5f
                            val on = (front && (motorOn || flow == Flow.PARALLEL))
                            listOf(.04f, .86f).forEach { y ->
                                drawRoundRect(if (on) accent.copy(alpha = .35f * pulse + .25f) else Color.White.copy(alpha = .22f), P(x - .055f, y), Size(W * .11f, H * .10f), CornerRadius(10f))
                            }
                            drawLine(line, P(x, .14f), P(x, .86f), strokeWidth = 3f)
                        }
                        // battery in the floor, filled to its level
                        val bTL = P(.31f, .38f); val bSz = Size(W * .28f, H * .24f)
                        drawRoundRect(Color.White.copy(alpha = .06f), bTL, bSz, CornerRadius(14f))
                        val lvl = ((c.batteryPct ?: 0f) / 100f).coerceIn(0f, 1f)
                        drawRoundRect(Brush.horizontalGradient(listOf(batCol.copy(alpha = .35f), batCol.copy(alpha = .8f)), bTL.x, bTL.x + bSz.width * lvl),
                            bTL, Size(bSz.width * lvl, bSz.height), CornerRadius(14f))
                        for (k in 1..5) drawLine(Color.Black.copy(alpha = .35f), Offset(bTL.x + bSz.width * k / 6f, bTL.y + 4f), Offset(bTL.x + bSz.width * k / 6f, bTL.y + bSz.height - 4f), strokeWidth = 2f)
                        drawRoundRect(batCol.copy(alpha = .7f), bTL, bSz, CornerRadius(14f), style = Stroke(2f))
                        // engine block and the motor at the front axle
                        val eTL = P(.68f, .24f); val eSz = Size(W * .09f, H * .22f)
                        drawRoundRect(if (engineOn) Fuel.copy(alpha = .25f * pulse + .1f) else Color.White.copy(alpha = .05f), eTL, eSz, CornerRadius(10f))
                        drawRoundRect(if (engineOn) Fuel else Color.White.copy(alpha = .25f), eTL, eSz, CornerRadius(10f), style = Stroke(2f))
                        val m = P(.80f, .62f); val mr = H * .1f
                        drawCircle(if (motorOn) (if (flow == Flow.RECOVER) Charge else accent).copy(alpha = .22f * pulse + .08f) else Color.White.copy(alpha = .05f), mr, m)
                        drawCircle(if (motorOn) (if (flow == Flow.RECOVER) Charge else accent) else Color.White.copy(alpha = .25f), mr, m, style = Stroke(2f))
                        // charging port at the back
                        if (flow == Flow.CHARGING) {
                            drawCircle(Charge.copy(alpha = .25f * pulse), H * .07f, P(.04f, .5f)); drawCircle(Charge, H * .035f, P(.04f, .5f))
                        }
                        // energy lines: a faint track and a moving glowing dash
                        fun flowLine(pts: List<Offset>, col: Color, reverse: Boolean = false) {
                            val path = androidx.compose.ui.graphics.Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                            drawPath(path, col.copy(alpha = .22f), style = Stroke(10f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                            val ph = (if (reverse) phase else 1f - phase) * 60f
                            drawPath(path, col, style = Stroke(4f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(26f, 34f), ph)))
                        }
                        val batToMotor = listOf(P(.59f, .56f), P(.70f, .56f), P(.70f, .62f), Offset(m.x - mr, m.y))
                        val engToMotor = listOf(P(.725f, .46f), P(.725f, .52f), Offset(m.x - mr * .7f, m.y - mr * .7f))
                        val axleUp = listOf(Offset(m.x, m.y - mr), P(.80f, .14f))
                        val axleDown = listOf(Offset(m.x, m.y + mr), P(.80f, .86f))
                        val engToAxle = listOf(P(.77f, .30f), P(.80f, .30f), P(.80f, .14f))
                        when (flow) {
                            Flow.ELECTRIC -> { flowLine(batToMotor, accent); flowLine(axleUp, accent); flowLine(axleDown, accent) }
                            Flow.RECOVER -> { flowLine(batToMotor, Charge, reverse = true); flowLine(axleUp, Charge, reverse = true); flowLine(axleDown, Charge, reverse = true) }
                            Flow.SERIES -> {
                                flowLine(engToMotor, Fuel); flowLine(batToMotor, Charge, reverse = true)
                                if (moving) { flowLine(axleUp, accent); flowLine(axleDown, accent) }
                            }
                            Flow.PARALLEL -> { flowLine(engToAxle, Fuel); flowLine(batToMotor, accent); flowLine(axleUp, accent); flowLine(axleDown, accent) }
                            Flow.CHARGING -> flowLine(listOf(P(.06f, .5f), P(.31f, .5f)), Charge)
                            Flow.PARKED -> {}
                        }
                    }
                }
            }
            if (!compact) {
                Spacer(Modifier.width(20.dp))
                Column(Modifier.width(190.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                    val rpm = c[Ctl.ENGINE_RPM]
                    Readout("Battery", c.batteryPct?.let { "%.0f%%".format(it) } ?: "–", batCol.takeIf { flow != Flow.PARKED } ?: InkDim)
                    Readout("Electric motor", c[Ctl.MOTOR_POWER]?.let { "$it kW" } ?: if (motorOn) (if (flow == Flow.RECOVER) "Recovering" else "Driving") else "Idle",
                        if (motorOn) (if (flow == Flow.RECOVER) Charge else accent) else InkDim)
                    Readout("Engine", rpm?.let { if (it > 300) "%,d rpm".format(it) else "Off" } ?: if (engineOn) "Running" else "Off", if (engineOn) Fuel else InkDim)
                    Readout(if (flow == Flow.CHARGING) "Charger" else "Speed",
                        if (flow == Flow.CHARGING) (c[Ctl.CHARGE_POWER]?.let { "$it kW" } ?: "Connected") else c.speedKmh?.let { "%.0f km/h".format(it) } ?: "–", Ink)
                }
            }
        }
    }
}

@Composable
private fun Readout(label: String, value: String, col: Color) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .05f)).padding(horizontal = 14.dp, vertical = 10.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(8.dp))
        T(label, 13.sp, InkDim)
    }
    T(value, 20.sp, Ink, FontWeight.Medium)
}

/** Live charging: the battery filling up, the power, time left and the charge limit. */
@Composable
private fun ChargingPanel(c: VehicleState, modifier: Modifier) {
    val charging = (c[Ctl.CHARGING] ?: 0) > 0
    val pct = c.batteryPct
    val limit = c[Ctl.CHARGE_LIMIT]
    // the charging speed, measured: % gained over the time watched
    var first by remember { mutableStateOf<Pair<Float, Long>?>(null) }
    LaunchedEffect(charging, pct) {
        if (!charging) first = null else if (first == null && pct != null) first = pct to System.currentTimeMillis()
    }
    val ratePerHour = first?.let { (p0, t0) ->
        val hours = (System.currentTimeMillis() - t0) / 3_600_000f
        if (pct != null && hours > .01f && pct - p0 >= .5f) (pct - p0) / hours else null
    }
    val target = (limit ?: 100).toFloat()
    val minutesLeft = c[Ctl.CHARGE_MINUTES]?.takeIf { it > 0 }
        ?: if (ratePerHour != null && pct != null && pct < target) ((target - pct) / ratePerHour * 60).toInt() else null
    Panel(modifier, pad = 24.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (charging) Icons.Outlined.ElectricBolt else Icons.Outlined.BatteryStd, null, tint = if (charging) Charge else Od.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Caption(if (charging) "Charging now" else "Battery")
                Spacer(Modifier.weight(1f))
                if (charging) Box(Modifier.clip(CircleShape).background(Charge.copy(alpha = .15f)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                    T("Live", 13.sp, Charge, FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                T(pct?.let { "%.0f".format(it) } ?: "–", 84.sp, Od.Text, FontWeight.Thin, spacing = (-2).sp)
                T("%", 30.sp, Od.Dim, FontWeight.Light, modifier = Modifier.padding(bottom = 14.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 12.dp)) {
                    c.evRangeKm?.let { T("$it km", 24.sp, Od.Text, FontWeight.Medium) }
                    T("electric range", 13.sp, Od.Dim)
                }
            }
            Spacer(Modifier.height(10.dp))
            BatteryBar(pct ?: 0f, limit, charging)
            Spacer(Modifier.height(22.dp))
            if (charging) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("Power", c[Ctl.CHARGE_POWER]?.let { "$it kW" } ?: "–", Modifier.weight(1f))
                    Tile("Full in", minutesLeft?.let { if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min" } ?: "Working out…", Modifier.weight(1f))
                    Tile("Speed", ratePerHour?.let { "%.0f%% / h".format(it) } ?: "…", Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                T("Charging to ${limit ?: 100}%" + (first?.let { (p0, _) -> pct?.let { "  ·  +%.0f%% so far".format(it - p0) } } ?: ""), 15.sp, Od.Dim)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("Charges to", limit?.let { "$it%" } ?: "–", Modifier.weight(1f))
                    Tile("Fuel", c.fuelPct?.let { "%.0f%%".format(it) } ?: "–", Modifier.weight(1f))
                    Tile("Total range", c.totalRangeKm?.let { "$it km" } ?: "–", Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                T("Plug in and this shows the charging live: power, time until full and how fast it fills", 15.sp, Od.Dim, lines = 2)
            }
        }
    }
}

/** The battery as a long bar, with a light running along it while charging and the limit marked. */
@Composable
private fun BatteryBar(pct: Float, limit: Int?, charging: Boolean) {
    val shimmer by rememberInfiniteTransition(label = "charge").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "s")
    val fill = if (pct < 20f) Od.Red else if (charging) Charge else Od.Accent
    val track = Od.CardHi; val mark = Od.Text
    Canvas(Modifier.fillMaxWidth().height(54.dp)) {
        val r = CornerRadius(16f)
        drawRoundRect(track, cornerRadius = r)
        val fw = size.width * (pct / 100f).coerceIn(0f, 1f)
        if (fw > 0) {
            drawRoundRect(Brush.horizontalGradient(listOf(fill.copy(alpha = .7f), fill), 0f, fw), size = Size(fw, size.height), cornerRadius = r)
            if (charging) {
                val x = fw * shimmer
                drawRoundRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .45f), Color.Transparent), x - 80f, x + 80f),
                    topLeft = Offset(maxOf(0f, x - 80f), 0f), size = Size(minOf(160f, fw - maxOf(0f, x - 80f)).coerceAtLeast(0f), size.height), cornerRadius = r,
                )
            }
        }
        limit?.takeIf { it in 1..99 }?.let { l ->
            val x = size.width * l / 100f
            drawLine(mark.copy(alpha = .7f), Offset(x, -6f), Offset(x, size.height + 6f), strokeWidth = 4f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) = Column(
    modifier.clip(RoundedCornerShape(16.dp)).background(Od.CardHi).padding(14.dp),
) {
    T(value, 20.sp, Od.Text, FontWeight.Medium)
    T(label, 13.sp, Od.Dim)
}
