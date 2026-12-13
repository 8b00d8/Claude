package io.github.opendrive.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.vehicle.Ctl
import io.github.opendrive.launcher.vehicle.VehicleState

/** A slider that sends the value to the car once the finger lifts (not on every pixel). */
@Composable
private fun CarSlider(car: VehicleState, a: Actions, ctl: Ctl, range: IntRange, enabled: Boolean = car.has(ctl), label: (Int) -> String) {
    var v by remember(car[ctl]) { mutableFloatStateOf((car[ctl] ?: range.last).toFloat()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Slider(
                v, { v = it }, enabled = enabled, valueRange = range.first.toFloat()..range.last.toFloat(),
                onValueChangeFinished = { a.set(ctl, v.toInt()) },
                colors = SliderDefaults.colors(thumbColor = C.Accent, activeTrackColor = C.Accent, inactiveTrackColor = C.Button),
            )
        }
        Text(label(v.toInt()), Modifier.widthIn(min = 56.dp), style = MaterialTheme.typography.titleMedium, color = C.Text)
    }
}

/** Battery, fuel and charging: the car's energy screen. */
@Composable
fun EnergyScreen(ui: Ui, a: Actions) {
    val car = ui.car
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader(stringResource(R.string.energy), onBack = { a.go(Page.CAR) })
        TwoColumns(
            left = {
                Panel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            BigNumber(car.batteryPct?.let { "${it.toInt()}%" } ?: "—", 72, Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Label(stringResource(R.string.ev_range))
                                Text(car.evRangeKm?.let { "$it km" } ?: "—", style = MaterialTheme.typography.headlineSmall, color = C.Text)
                            }
                        }
                        Meter((car.batteryPct ?: 0f) / 100f, C.Ok)
                        Row {
                            Column(Modifier.weight(1f)) {
                                Label(stringResource(R.string.fuel))
                                Text(car.fuelPct?.let { "${it.toInt()}% · ${car.fuelRangeKm ?: "—"} km" } ?: "—", style = MaterialTheme.typography.titleMedium, color = C.Text)
                            }
                            Column(Modifier.weight(1f)) {
                                Label(stringResource(R.string.total_range))
                                Text(car.totalRangeKm?.let { "$it km" } ?: "—", style = MaterialTheme.typography.titleMedium, color = C.Text)
                            }
                        }
                        Row {
                            Column(Modifier.weight(1f)) {
                                Label(stringResource(R.string.consumption))
                                Text(car[Ctl.CONSUMPTION]?.let { "%.1f kWh/100 km".format(it / 10f) } ?: "—", style = MaterialTheme.typography.titleMedium, color = C.Text)
                            }
                            Column(Modifier.weight(1f)) {
                                Label(stringResource(R.string.battery_12v))
                                Text(car[Ctl.VOLTAGE_12V]?.let { "$it V" } ?: "—", style = MaterialTheme.typography.titleMedium, color = C.Text)
                            }
                        }
                    }
                }
            },
            right = {
                Panel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle(stringResource(R.string.charging))
                        val charging = car[Ctl.CHARGING] == 1
                        Text(
                            if (charging) stringResource(R.string.charging_now, car[Ctl.CHARGE_POWER] ?: 0) else stringResource(R.string.not_charging),
                            style = MaterialTheme.typography.titleMedium, color = if (charging) C.Ok else C.Dim,
                        )
                        Label(stringResource(R.string.charge_limit))
                        CarSlider(car, a, Ctl.CHARGE_LIMIT, 50..100) { "$it%" }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ToggleTile(car, a, Ctl.CHARGE_PORT, Ic.Bolt, R.string.charge_port, Modifier.weight(1f))
                            ToggleTile(car, a, Ctl.DISCHARGE, Ic.Power, R.string.discharge, Modifier.weight(1f))
                        }
                        Text(stringResource(R.string.discharge_desc), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
                    }
                }
            },
        )
        Spacer(Modifier.height(20.dp))
    }
}

private val AMBIENT = listOf(
    Color(0xFFFFFFFF), Color(0xFF0A84FF), Color(0xFF64D2FF), Color(0xFF30D158),
    Color(0xFFFFD60A), Color(0xFFFF9F0A), Color(0xFFFF375F), Color(0xFFBF5AF2),
)

/** Ambient lights and the convenience settings the car's own settings app has. */
@Composable
fun LightsPanel(car: VehicleState, a: Actions) {
    Panel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(stringResource(R.string.lights_convenience))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleTile(car, a, Ctl.AMBIENT, Ic.Light, R.string.ambient, Modifier.weight(1f))
                ToggleTile(car, a, Ctl.FOLLOW_HOME, Ic.Light, R.string.follow_home, Modifier.weight(1f))
            }
            if (car[Ctl.AMBIENT] == 1) {
                Label(stringResource(R.string.ambient_brightness))
                CarSlider(car, a, Ctl.AMBIENT_LEVEL, 1..10) { "$it" }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AMBIENT.forEachIndexed { i, c ->
                        val sel = car[Ctl.AMBIENT_COLOR] == i
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(c)
                                .then(if (sel) Modifier.border(3.dp, C.Text, CircleShape) else Modifier)
                                .clickable(enabled = car.has(Ctl.AMBIENT_COLOR)) { a.set(Ctl.AMBIENT_COLOR, i) }
                                .semantics { contentDescription = "Colour ${i + 1}" },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleTile(car, a, Ctl.MIRROR_AUTO_FOLD, Ic.Mirror, R.string.mirror_auto_fold, Modifier.weight(1f))
                ToggleTile(car, a, Ctl.AUTO_LOCK, Ic.Lock, R.string.auto_lock, Modifier.weight(1f))
            }
        }
    }
}
