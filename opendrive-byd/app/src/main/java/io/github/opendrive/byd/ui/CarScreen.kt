package io.github.opendrive.byd.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
 * The car, in one place: a large speedometer with the gear and this trip on the left; on the right,
 * energy and range, tyres, climate, doors and windows, earlier trips and every value the car reports.
 * Only what this car actually reports is shown.
 */
@Composable
fun CarScreen(ui: Ui, a: Actions) {
    val c = ui.car
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Panel(Modifier.weight(1f).fillMaxHeight(), pad = 26.dp) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Caption("Speed", Modifier.weight(1f))
                    if (c.source != VehicleState.Source.BYD) T(if (c.source == VehicleState.Source.DEMO) "Demo values" else "No data", 13.sp, Od.Amber)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Speedometer(c) }
                c.trip?.let { t ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat("Trip", "%.1f km".format(t.km))
                        Stat("Time", "${t.minutes} min")
                        Stat("Average", "%.0f km/h".format(t.avgKmh))
                        Stat("Top", "%.0f km/h".format(t.maxKmh))
                    }
                }
            }
        }
        Column(Modifier.weight(1.25f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Energy(c)
            Tyres(c)
            Climate(c, ui)
            Body(c)
            Trips()
            AllData(c)
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun Speedometer(c: VehicleState) {
    val speed by animateFloatAsState(c.speedKmh ?: 0f, tween(600), label = "speed")
    val max = 200f
    val accent = Od.Accent; val track = Od.CardHi; val faint = Od.Faint
    Box(Modifier.fillMaxHeight().aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(12.dp)) {
            val stroke = size.minDimension * .055f
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 135f, 270f, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            val sweep = 270f * (speed / max).coerceIn(0f, 1f)
            if (sweep > 0.5f) drawArc(
                Brush.sweepGradient(listOf(accent.copy(alpha = .5f), accent), center), 135f, sweep, false,
                Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round),
            )
            // a tick every 20 km/h
            val r = size.minDimension / 2 - stroke * 1.9f
            for (i in 0..10) {
                val ang = Math.toRadians(135.0 + 27.0 * i)
                val o = Offset(center.x + (r * Math.cos(ang)).toFloat(), center.y + (r * Math.sin(ang)).toFloat())
                drawCircle(faint, if (i % 5 == 0) 5f else 3f, o)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("%.0f".format(speed), 110.sp, Od.Text, FontWeight.Thin, spacing = (-3).sp)
            T("km/h", 18.sp, Od.Dim)
            Spacer(Modifier.height(14.dp))
            val g = c.gear?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("P", "R", "N", "D").forEach { x ->
                    val on = g?.startsWith(x) == true
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Od.Accent else Od.CardHi),
                        contentAlignment = Alignment.Center,
                    ) { T(x, 18.sp, if (on) Od.OnAccent else Od.Faint, FontWeight.SemiBold) }
                }
            }
        }
    }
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
