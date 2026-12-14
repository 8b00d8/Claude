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

/** The car's drivetrain as a live diagram: energy flows as moving light between the parts. */
@Composable
fun PowerFlow(c: VehicleState, flow: Flow, modifier: Modifier, compact: Boolean = false) {
    val shape = RoundedCornerShape(Od.Radius)
    val phase by rememberInfiniteTransition(label = "flow").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "phase")
    val accent = Od.Accent
    Box(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF111821), Color(0xFF070A0E))))
            .border(1.dp, Color.White.copy(alpha = .08f), shape).padding(if (compact) 14.dp else 24.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("Power flow", color = InkDim)
                Spacer(Modifier.weight(1f))
                if (c.source != VehicleState.Source.BYD) T(if (c.source == VehicleState.Source.DEMO) "Demo values" else "No data from the car", 13.sp, Od.Amber)
            }
            if (!compact) {
                Spacer(Modifier.height(10.dp))
                T(flow.title, 30.sp, Ink, FontWeight.Medium)
                T(flow.text, 15.sp, InkDim, lines = 2)
            } else T(flow.title, 18.sp, Ink, FontWeight.Medium)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val w = maxWidth; val h = maxHeight
                // where each part sits, as a share of the space
                val engine = .16f to .24f; val battery = .16f to .78f; val motor = .52f to .51f; val wheels = .86f to .51f; val grid = .52f to .9f
                val active = buildSet {
                    when (flow) {
                        Flow.CHARGING -> add("grid")
                        Flow.ELECTRIC -> { add("bat"); add("mot") }
                        Flow.RECOVER -> { add("bat-r"); add("mot-r") }
                        Flow.SERIES -> { add("eng"); add("bat-r"); if ((c.speedKmh ?: 0f) >= 1f) add("mot") }
                        Flow.PARALLEL -> { add("eng-w"); add("bat"); add("mot") }
                        Flow.PARKED -> {}
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    fun p(x: Pair<Float, Float>) = Offset(size.width * x.first, size.height * x.second)
                    fun link(a: Offset, b: Offset, on: Boolean, reverse: Boolean, col: Color, bend: Float = 0f) {
                        val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2 + bend)
                        fun at(t: Float): Offset { // a gentle curve through mid
                            val u = 1 - t
                            return Offset(u * u * a.x + 2 * u * t * mid.x + t * t * b.x, u * u * a.y + 2 * u * t * mid.y + t * t * b.y)
                        }
                        var prev = at(0f)
                        for (i in 1..24) { val q = at(i / 24f); drawLine(if (on) col.copy(alpha = .35f) else Color.White.copy(alpha = .07f), prev, q, strokeWidth = 6f, cap = StrokeCap.Round); prev = q }
                        if (on) for (k in 0 until 5) {
                            val t0 = ((phase + k / 5f) % 1f).let { if (reverse) 1 - it else it }
                            val q = at(t0)
                            drawCircle(col.copy(alpha = .25f), 14f, q); drawCircle(col, 6f, q)
                        }
                    }
                    val drive = accent
                    link(p(battery), p(motor), "bat" in active || "bat-r" in active, "bat-r" in active, if ("bat-r" in active) Charge else drive)
                    link(p(engine), p(motor), "eng" in active, false, Fuel)
                    link(p(motor), p(wheels), "mot" in active || "mot-r" in active, "mot-r" in active, if ("mot-r" in active) Charge else drive)
                    link(p(engine), p(wheels), "eng-w" in active, false, Fuel, bend = -size.height * .32f)
                    if (flow == Flow.CHARGING) link(p(grid), p(battery), true, false, Charge)
                }
                @Composable
                fun node(at: Pair<Float, Float>, icon: ImageVector, label: String, value: String?, on: Boolean, col: Color) {
                    val d = if (compact) 54.dp else 76.dp
                    Column(
                        Modifier.offset(w * at.first - d / 2 - 20.dp, h * at.second - d / 2).width(d + 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(d).clip(CircleShape).background(if (on) col.copy(alpha = .18f) else Color.White.copy(alpha = .05f))
                                .border(2.dp, if (on) col else Color.White.copy(alpha = .12f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icon, null, tint = if (on) col else InkDim, modifier = Modifier.size(d * .48f)) }
                        if (!compact) {
                            Spacer(Modifier.height(6.dp))
                            T(label, 13.sp, InkDim)
                            value?.let { T(it, 15.sp, Ink, FontWeight.Medium) }
                        }
                    }
                }
                val rpm = c[Ctl.ENGINE_RPM]
                node(engine, Icons.Outlined.LocalGasStation, "Engine", rpm?.let { if (it > 300) "%,d rpm".format(it) else "Off" },
                    flow == Flow.SERIES || flow == Flow.PARALLEL, Fuel)
                node(battery, Icons.Outlined.BatteryChargingFull, "Battery", c.batteryPct?.let { "%.0f%%".format(it) },
                    flow != Flow.PARKED, if (flow == Flow.RECOVER || flow == Flow.CHARGING || flow == Flow.SERIES) Charge else accent)
                node(motor, Icons.Outlined.ElectricBolt, "Electric motor", c[Ctl.MOTOR_POWER]?.let { "$it kW" },
                    flow == Flow.ELECTRIC || flow == Flow.RECOVER || flow == Flow.PARALLEL || (flow == Flow.SERIES && (c.speedKmh ?: 0f) >= 1f),
                    if (flow == Flow.RECOVER) Charge else accent)
                node(wheels, Icons.Outlined.DirectionsCar, "Wheels", c.speedKmh?.let { "%.0f km/h".format(it) }, flow != Flow.PARKED && flow != Flow.CHARGING, accent)
                if (flow == Flow.CHARGING) node(grid, Icons.Outlined.Power, "Charger", c[Ctl.CHARGE_POWER]?.let { "$it kW" }, true, Charge)
            }
        }
    }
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
