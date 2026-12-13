package io.github.opendrive.launcher.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.vehicle.Ctl
import io.github.opendrive.launcher.vehicle.VehicleState

/** Two columns on a wide screen, one on a narrow one. */
@Composable
fun TwoColumns(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 820.dp) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), content = left)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), content = right)
        } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { left(); right() }
    }
}

@Composable
fun CarScreen(ui: Ui, a: Actions) {
    val car = ui.car
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(stringResource(R.string.car)) {
            Pill(stringResource(if (car.source == VehicleState.Source.BYD) R.string.source_byd else R.string.source_demo))
        }
        TwoColumns(
            left = {
                WindowsPanel(car, a)
                DrivingPanel(car, a)
                Panel(Modifier.fillMaxWidth(), onClick = { a.go(Page.ENERGY) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Battery, null, tint = C.Accent)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.energy), style = MaterialTheme.typography.titleMedium, color = C.Text)
                            Label(stringResource(R.string.energy_sub))
                        }
                        Icon(Ic.Chevron, null, tint = C.Dim)
                    }
                }
            },
            right = {
                DoorsPanel(car, a)
                ComfortPanel(car, a)
                LightsPanel(car, a)
                StatusPanel(car, a)
            },
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun WindowsPanel(car: VehicleState, a: Actions) {
    val names = listOf(R.string.front_left, R.string.front_right, R.string.rear_left, R.string.rear_right)
    val ok = car.has(Ctl.WINDOW_FL)
    Panel(Modifier.fillMaxWidth()) {
        Column {
            SectionTitle(stringResource(R.string.windows))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CarTopView(
                    Modifier.width(130.dp).height(250.dp),
                    windows = Ctl.windows.map { car[it] }, doors = Ctl.doors.map { car[it] },
                    trunkOpen = car[Ctl.TRUNK] == 1,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ctl.windows.forEachIndexed { i, w ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(names[i]), style = MaterialTheme.typography.labelLarge, color = C.Text, maxLines = 1)
                                Label(car[w]?.let { if (it == 0) stringResource(R.string.closed) else "$it%" } ?: "--")
                            }
                            RoundButton(Ic.Up, stringResource(R.string.window_up), { a.set(w, 0) }, size = 44.dp, enabled = car.has(w))
                            Spacer(Modifier.width(8.dp))
                            RoundButton(Ic.Down, stringResource(R.string.window_down), { a.set(w, 100) }, size = 44.dp, enabled = car.has(w))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Segmented(
                listOf(stringResource(R.string.close_all), stringResource(R.string.vent), stringResource(R.string.open_all)),
                selected = when {
                    Ctl.windows.all { (car[it] ?: -1) == 0 } -> 0
                    Ctl.windows.all { (car[it] ?: -1) in 1..30 } -> 1
                    Ctl.windows.all { (car[it] ?: -1) == 100 } -> 2
                    else -> null
                },
                enabled = ok,
            ) { i -> Ctl.windows.forEach { w -> a.set(w, listOf(0, 20, 100)[i]) } }
            if (car.has(Ctl.SUNROOF) || car.has(Ctl.SUNSHADE)) {
                Spacer(Modifier.height(14.dp))
                if (car.has(Ctl.SUNROOF)) OpenRow(stringResource(R.string.sunroof), car[Ctl.SUNROOF]) { a.set(Ctl.SUNROOF, it) }
                if (car.has(Ctl.SUNSHADE)) OpenRow(stringResource(R.string.sunshade), car[Ctl.SUNSHADE]) { a.set(Ctl.SUNSHADE, it) }
            }
        }
    }
}

@Composable
private fun OpenRow(label: String, value: Int?, set: (Int) -> Unit) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(110.dp), style = MaterialTheme.typography.labelLarge, color = C.Text)
        Segmented(
            listOf(stringResource(R.string.closed), "50%", stringResource(R.string.open)),
            selected = when (value) { 0 -> 0; 100 -> 2; null -> null; else -> 1 },
            modifier = Modifier.weight(1f),
        ) { set(listOf(0, 50, 100)[it]) }
    }
}

@Composable
private fun DoorsPanel(car: VehicleState, a: Actions) {
    val locked = car[Ctl.LOCK] == 1
    val open = Ctl.doors.filter { car[it] == 1 }.size + (if (car[Ctl.TRUNK] == 1) 1 else 0) + (if (car[Ctl.HOOD] == 1) 1 else 0)
    Panel(Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(stringResource(R.string.doors_locks), Modifier.weight(1f))
                Label(if (open == 0) stringResource(R.string.all_closed) else stringResource(R.string.n_open, open), Modifier.padding(bottom = 12.dp), color = if (open == 0) C.Dim else C.Warm)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(if (locked) Ic.Lock else Ic.Unlock, stringResource(if (locked) R.string.locked else R.string.unlocked), Modifier.weight(1f), active = locked, enabled = car.has(Ctl.LOCK)) { a.set(Ctl.LOCK, if (locked) 0 else 1) }
                Tile(Ic.Trunk, stringResource(R.string.trunk), Modifier.weight(1f), value = stringResource(if (car[Ctl.TRUNK] == 1) R.string.open else R.string.closed), active = car[Ctl.TRUNK] == 1, enabled = car.has(Ctl.TRUNK)) { a.set(Ctl.TRUNK, if (car[Ctl.TRUNK] == 1) 0 else 1) }
                Tile(Ic.Mirror, stringResource(R.string.mirrors), Modifier.weight(1f), value = stringResource(if (car[Ctl.MIRROR_FOLD] == 1) R.string.folded else R.string.unfolded), active = car[Ctl.MIRROR_FOLD] == 1, enabled = car.has(Ctl.MIRROR_FOLD)) { a.set(Ctl.MIRROR_FOLD, if (car[Ctl.MIRROR_FOLD] == 1) 0 else 1) }
            }
        }
    }
}

@Composable
private fun ComfortPanel(car: VehicleState, a: Actions) {
    Panel(Modifier.fillMaxWidth()) {
        Column {
            SectionTitle(stringResource(R.string.comfort))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LevelTile(Ic.Heat, stringResource(R.string.seat_heat_driver), car[Ctl.SEAT_HEAT_DRIVER], 3, Modifier.weight(1f), car.has(Ctl.SEAT_HEAT_DRIVER)) { a.set(Ctl.SEAT_HEAT_DRIVER, it) }
                LevelTile(Ic.Heat, stringResource(R.string.seat_heat_pass), car[Ctl.SEAT_HEAT_PASS], 3, Modifier.weight(1f), car.has(Ctl.SEAT_HEAT_PASS)) { a.set(Ctl.SEAT_HEAT_PASS, it) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LevelTile(Ic.Fan, stringResource(R.string.seat_vent_driver), car[Ctl.SEAT_VENT_DRIVER], 3, Modifier.weight(1f), car.has(Ctl.SEAT_VENT_DRIVER)) { a.set(Ctl.SEAT_VENT_DRIVER, it) }
                LevelTile(Ic.Fan, stringResource(R.string.seat_vent_pass), car[Ctl.SEAT_VENT_PASS], 3, Modifier.weight(1f), car.has(Ctl.SEAT_VENT_PASS)) { a.set(Ctl.SEAT_VENT_PASS, it) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleTile(car, a, Ctl.WHEEL_HEAT, Ic.Wheel, R.string.wheel_heat, Modifier.weight(1f))
                ToggleTile(car, a, Ctl.DEFROST_FRONT, Ic.Defrost, R.string.defrost_front, Modifier.weight(1f))
                ToggleTile(car, a, Ctl.DEFROST_REAR, Ic.Defrost, R.string.defrost_rear, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ToggleTile(car: VehicleState, a: Actions, ctl: Ctl, icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, modifier: Modifier) {
    val on = car[ctl] == 1
    Tile(icon, stringResource(label), modifier, active = on, enabled = car.has(ctl)) { a.set(ctl, if (on) 0 else 1) }
}

@Composable
private fun DrivingPanel(car: VehicleState, a: Actions) {
    Panel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(stringResource(R.string.driving), Modifier.padding(bottom = 0.dp))
            Label(stringResource(R.string.power_source))
            Segmented(listOf("EV", "HEV"), car[Ctl.ENERGY_MODE], enabled = car.has(Ctl.ENERGY_MODE)) { a.set(Ctl.ENERGY_MODE, it) }
            Label(stringResource(R.string.drive_mode))
            Segmented(listOf(stringResource(R.string.eco), stringResource(R.string.normal), stringResource(R.string.sport)), car[Ctl.DRIVE_MODE], enabled = car.has(Ctl.DRIVE_MODE)) { a.set(Ctl.DRIVE_MODE, it) }
            Label(stringResource(R.string.regen))
            Segmented(listOf(stringResource(R.string.standard), stringResource(R.string.high)), car[Ctl.REGEN], enabled = car.has(Ctl.REGEN)) { a.set(Ctl.REGEN, it) }
        }
    }
}

@Composable
private fun StatusPanel(car: VehicleState, a: Actions) {
    val rows = buildList {
        add(stringResource(R.string.odometer) to (car.odometerKm?.let { "%,d km".format(it) } ?: "--"))
        add(stringResource(R.string.total_range) to (car.totalRangeKm?.let { "$it km" } ?: "--"))
        car[Ctl.INSIDE_TEMP]?.let { add(stringResource(R.string.inside) to "$it°") }
        car.outsideTempC?.let { add(stringResource(R.string.outside) to "%.0f°".format(it)) }
        car[Ctl.VOLTAGE_12V]?.let { add(stringResource(R.string.battery_12v) to (if (it > 30) "%.1f V".format(it / 10f) else "$it V")) }
        car[Ctl.CONSUMPTION]?.let { add(stringResource(R.string.consumption) to (if (it > 40) "%.1f kWh/100km".format(it / 10f) else "$it kWh/100km")) }
        car[Ctl.CHARGING]?.let { add(stringResource(R.string.charging) to (if (it == 1) "${car[Ctl.CHARGE_POWER] ?: "-"} kW" else stringResource(R.string.no))) }
        car[Ctl.ENGINE_RPM]?.let { add(stringResource(R.string.engine) to (if (it > 0) "$it rpm" else stringResource(R.string.off))) }
        car[Ctl.HEADLIGHTS]?.let { add(stringResource(R.string.headlights) to stringResource(if (it == 1) R.string.on else R.string.off)) }
    }
    Panel(Modifier.fillMaxWidth()) {
        Column {
            SectionTitle(stringResource(R.string.status))
            rows.chunked(2).forEach { pair ->
                Row(Modifier.padding(bottom = 10.dp)) {
                    pair.forEach { (k, v) ->
                        Column(Modifier.weight(1f)) {
                            Label(k)
                            Text(v, style = MaterialTheme.typography.titleMedium, color = C.Text, fontWeight = FontWeight.Medium)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (car.tyresKpa.isNotEmpty()) {
                Label(stringResource(R.string.tyres) + " (kPa)")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(R.string.front_left, R.string.front_right, R.string.rear_left, R.string.rear_right).forEachIndexed { i, n ->
                        Column(Modifier.weight(1f).chip(C.Small).padding(10.dp)) {
                            Label(stringResource(n))
                            Text(car.tyresKpa.getOrNull(i)?.let { "%.0f".format(it) } ?: "--", style = MaterialTheme.typography.titleMedium, color = C.Text)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Tile(Ic.Build, stringResource(R.string.all_car_values), Modifier.fillMaxWidth()) { a.go(Page.DIAG) }
        }
    }
}

@Composable
fun ClimateScreen(ui: Ui, a: Actions) {
    val car = ui.car
    val c = car.climate
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(stringResource(R.string.climate)) {
            RoundButton(Ic.Power, stringResource(R.string.power), a::climatePower, size = 52.dp, selected = c.on == true)
        }
        Panel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TempControl(stringResource(R.string.driver), c.driverTempC, Modifier.weight(1f)) { a.temp(true, it) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(stringResource(R.string.fan))
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(Ic.Minus, stringResource(R.string.fan_down), { a.fan(-1) }, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        BigNumber("${c.fanLevel ?: "-"}", 56)
                        Spacer(Modifier.width(12.dp))
                        RoundButton(Ic.Plus, stringResource(R.string.fan_up), { a.fan(1) }, size = 48.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Meter((c.fanLevel ?: 0) / c.fanMax.toFloat(), C.Cool, Modifier.width(200.dp))
                }
                TempControl(stringResource(R.string.passenger), c.passengerTempC, Modifier.weight(1f)) { a.temp(false, it) }
            }
        }
        Spacer(Modifier.height(14.dp))
        Panel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Ic.Climate, stringResource(R.string.ac), Modifier.weight(1f), active = c.compressorOn == true, onClick = a::compressor)
                    Tile(Ic.Recirc, stringResource(R.string.recirc), Modifier.weight(1f), active = c.recirculation == true, onClick = a::recirc)
                    ToggleTile(car, a, Ctl.AC_AUTO, Ic.Thermo, R.string.auto, Modifier.weight(1f))
                    ToggleTile(car, a, Ctl.DEFROST_FRONT, Ic.Defrost, R.string.defrost_front, Modifier.weight(1f))
                    ToggleTile(car, a, Ctl.DEFROST_REAR, Ic.Defrost, R.string.defrost_rear, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LevelTile(Ic.Heat, stringResource(R.string.seat_heat_driver), car[Ctl.SEAT_HEAT_DRIVER], 3, Modifier.weight(1f), car.has(Ctl.SEAT_HEAT_DRIVER)) { a.set(Ctl.SEAT_HEAT_DRIVER, it) }
                    LevelTile(Ic.Fan, stringResource(R.string.seat_vent_driver), car[Ctl.SEAT_VENT_DRIVER], 3, Modifier.weight(1f), car.has(Ctl.SEAT_VENT_DRIVER)) { a.set(Ctl.SEAT_VENT_DRIVER, it) }
                    LevelTile(Ic.Fan, stringResource(R.string.seat_vent_pass), car[Ctl.SEAT_VENT_PASS], 3, Modifier.weight(1f), car.has(Ctl.SEAT_VENT_PASS)) { a.set(Ctl.SEAT_VENT_PASS, it) }
                    LevelTile(Ic.Heat, stringResource(R.string.seat_heat_pass), car[Ctl.SEAT_HEAT_PASS], 3, Modifier.weight(1f), car.has(Ctl.SEAT_HEAT_PASS)) { a.set(Ctl.SEAT_HEAT_PASS, it) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun TempControl(label: String, temp: Float?, modifier: Modifier, change: (Float) -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Label(label)
        RoundButton(Ic.Up, stringResource(R.string.warmer), { change(0.5f) }, size = 52.dp)
        BigNumber(temp?.let { "%.1f°".format(it) } ?: "--°", 64, Modifier.padding(vertical = 8.dp))
        RoundButton(Ic.Down, stringResource(R.string.cooler), { change(-0.5f) }, size = 52.dp)
    }
}
