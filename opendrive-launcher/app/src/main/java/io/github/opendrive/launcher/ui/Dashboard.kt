package io.github.opendrive.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.phone.Notice
import io.github.opendrive.launcher.vehicle.Ctl
import io.github.opendrive.launcher.vehicle.VehicleState

@Composable
fun Dashboard(ui: Ui, a: Actions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 14.dp
        val w = maxWidth
        Column(Modifier.fillMaxSize()) {
            if (ui.setup.missing > 0) {
                Pill(
                    stringResource(R.string.finish_setup, ui.setup.missing),
                    Modifier.padding(bottom = 10.dp).clickable { a.go(Page.SETTINGS) },
                    color = C.OnAccent, fill = C.Accent,
                )
            }
            when {
                w >= 900.dp -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    DriveCard(ui.car, Modifier.weight(1.15f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                        MediaCard(ui, a, Modifier.weight(1f).fillMaxWidth())
                        PhoneCard(ui, a, Modifier.weight(1f).fillMaxWidth())
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                        ClimateCard(ui.car, a, Modifier.weight(1f).fillMaxWidth())
                        QuickCarCard(ui.car, a, Modifier.weight(1f).fillMaxWidth())
                    }
                }
                w >= 560.dp -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Row(Modifier.height(440.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        DriveCard(ui.car, Modifier.weight(1f).fillMaxHeight())
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                            MediaCard(ui, a, Modifier.weight(1f).fillMaxWidth())
                            ClimateCard(ui.car, a, Modifier.weight(1.2f).fillMaxWidth())
                        }
                    }
                    Row(Modifier.height(300.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        PhoneCard(ui, a, Modifier.weight(1f).fillMaxHeight())
                        QuickCarCard(ui.car, a, Modifier.weight(1f).fillMaxHeight())
                    }
                }
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(gap)) {
                    DriveCard(ui.car, Modifier.fillMaxWidth().height(400.dp))
                    MediaCard(ui, a, Modifier.fillMaxWidth().height(190.dp))
                    PhoneCard(ui, a, Modifier.fillMaxWidth().height(260.dp))
                    ClimateCard(ui.car, a, Modifier.fillMaxWidth().height(250.dp))
                    QuickCarCard(ui.car, a, Modifier.fillMaxWidth().height(290.dp))
                }
            }
        }
    }
}

@Composable
fun DriveCard(car: VehicleState, modifier: Modifier) {
    Panel(modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    stringResource(
                        when (car.source) {
                            VehicleState.Source.BYD -> R.string.source_byd
                            VehicleState.Source.DEMO -> R.string.source_demo
                            VehicleState.Source.NONE -> R.string.source_none
                        }
                    ),
                    color = if (car.source == VehicleState.Source.BYD) C.Ok else C.Dim,
                )
                Spacer(Modifier.weight(1f))
                car.outsideTempC?.let { Label("%.0f° ".format(it) + stringResource(R.string.outside)); Spacer(Modifier.width(14.dp)) }
                GearStrip(car.gear)
            }
            SpeedGauge(car.speedKmh, stringResource(R.string.speed_unit), Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                EnergyColumn(Ic.Bolt, stringResource(R.string.battery), car.batteryPct, car.evRangeKm, C.Ok, Modifier.weight(1f))
                if (car.fuelPct != null || car.fuelRangeKm != null) {
                    EnergyColumn(Ic.Fuel, stringResource(R.string.fuel), car.fuelPct, car.fuelRangeKm, C.Warm, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EnergyColumn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, pct: Float?, range: Int?, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = color)
            Spacer(Modifier.width(6.dp))
            Label(label)
            Spacer(Modifier.weight(1f))
            Text(pct?.let { "%.0f%%".format(it) } ?: "--", style = MaterialTheme.typography.titleMedium, color = C.Text)
        }
        Spacer(Modifier.height(6.dp))
        Meter(pct?.div(100f), color)
        Spacer(Modifier.height(4.dp))
        Label(range?.let { "$it ${stringResource(R.string.km)}" } ?: "--")
    }
}

@Composable
fun MediaCard(ui: Ui, a: Actions, modifier: Modifier) {
    val m = ui.media
    Panel(modifier, onClick = if (m.hasAccess) a::openPlayer else ({ a.fix("notifications") })) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val art = minOf(maxHeight, maxWidth * .38f)
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(art).clip(C.Small)
                        .background(Brush.linearGradient(listOf(C.Accent, C.Cool))),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = m.art
                    if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Ic.Music, null, Modifier.size(art * .4f), tint = C.OnAccent)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Label(stringResource(R.string.now_playing))
                    Text(
                        if (!m.hasAccess) stringResource(R.string.enable_media) else m.title ?: stringResource(R.string.no_media),
                        style = MaterialTheme.typography.titleLarge, color = C.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    m.artist?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = C.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundButton(Ic.Prev, stringResource(R.string.previous), a::previous, size = 48.dp, enabled = m.hasAccess)
                        RoundButton(if (m.playing) Ic.Pause else Ic.Play, stringResource(R.string.play_pause), a::playPause, size = 48.dp, selected = true, enabled = m.hasAccess)
                        RoundButton(Ic.Next, stringResource(R.string.next), a::next, size = 48.dp, enabled = m.hasAccess)
                    }
                }
            }
        }
    }
}

@Composable
fun PhoneCard(ui: Ui, a: Actions, modifier: Modifier) {
    Panel(modifier, onClick = { a.go(Page.PHONE) }) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Phone, null, Modifier.size(22.dp), tint = C.Accent)
                Spacer(Modifier.width(8.dp))
                Text(phoneTitle(ui), style = MaterialTheme.typography.titleMedium, color = C.Text, maxLines = 1, modifier = Modifier.weight(1f))
                ui.carPhone?.battery?.let { Label("$it%") }
            }
            Spacer(Modifier.height(10.dp))
            val list = ui.notices.take(3)
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.no_messages), style = MaterialTheme.typography.bodyLarge, color = C.Dim)
                }
            } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { NoticeLine(it) }
            }
        }
    }
}

@Composable
fun phoneTitle(ui: Ui): String = when {
    ui.linkName != null && ui.link == io.github.opendrive.launcher.phone.IPhoneLink.Status.CONNECTED -> ui.linkName
    ui.carPhone != null -> ui.carPhone.name
    else -> stringResource(R.string.phone)
}

@Composable
fun NoticeLine(n: Notice) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(34.dp).clip(squircle()).background(if (n.call) C.Ok else C.Accent), contentAlignment = Alignment.Center) {
            Icon(if (n.call) Ic.Call else if (n.isMessage) Ic.Message else Ic.Bell, null, Modifier.size(18.dp), tint = C.OnAccent)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(n.title.ifEmpty { n.appName }, style = MaterialTheme.typography.labelLarge, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            if (n.text.isNotEmpty()) Text(n.text, style = MaterialTheme.typography.bodyMedium, color = C.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ClimateCard(car: VehicleState, a: Actions, modifier: Modifier) {
    val c = car.climate
    Panel(modifier, onClick = { a.go(Page.CLIMATE) }) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(stringResource(R.string.climate), Modifier.weight(1f))
                RoundButton(Ic.Power, stringResource(R.string.power), a::climatePower, size = 44.dp, selected = c.on == true)
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Ic.Minus, stringResource(R.string.cooler), { a.temp(true, -0.5f) }, size = 48.dp)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BigNumber(c.driverTempC?.let { "%.1f°".format(it) } ?: "--°", 52)
                }
                RoundButton(Ic.Plus, stringResource(R.string.warmer), { a.temp(true, 0.5f) }, size = 48.dp)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Ic.Fan, stringResource(R.string.fan), { a.fan(1) }, size = 44.dp)
                Label("${c.fanLevel ?: "-"}", Modifier.width(18.dp))
                Spacer(Modifier.weight(1f))
                Pill(stringResource(R.string.ac), Modifier.clickable { a.compressor() }, if (c.compressorOn == true) C.OnAccent else C.Text, if (c.compressorOn == true) C.Accent else C.Button)
                Pill(stringResource(R.string.recirc), Modifier.clickable { a.recirc() }, if (c.recirculation == true) C.OnAccent else C.Text, if (c.recirculation == true) C.Accent else C.Button)
            }
        }
    }
}

@Composable
fun QuickCarCard(car: VehicleState, a: Actions, modifier: Modifier) {
    val locked = car[Ctl.LOCK] == 1
    val anyOpen = Ctl.windows.any { (car[it] ?: 0) > 0 }
    Panel(modifier, padding = 16.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.clickable { a.go(Page.CAR) }, verticalAlignment = Alignment.CenterVertically) {
                Label(stringResource(R.string.car), Modifier.weight(1f))
                Icon(Ic.Chevron, null, tint = C.Dim)
            }
            Spacer(Modifier.height(10.dp))
            val tiles = listOf<@Composable (Modifier) -> Unit>(
                { m -> Tile(if (locked) Ic.Lock else Ic.Unlock, stringResource(if (locked) R.string.locked else R.string.unlocked), m, active = locked, enabled = car.has(Ctl.LOCK)) { a.set(Ctl.LOCK, if (locked) 0 else 1) } },
                { m -> Tile(Ic.Window, stringResource(if (anyOpen) R.string.close_windows else R.string.vent_windows), m, active = anyOpen, enabled = car.has(Ctl.WINDOW_FL)) { Ctl.windows.forEach { w -> a.set(w, if (anyOpen) 0 else 20) } } },
                { m -> Tile(Ic.Trunk, stringResource(R.string.trunk), m, active = car[Ctl.TRUNK] == 1, enabled = car.has(Ctl.TRUNK)) { a.set(Ctl.TRUNK, if (car[Ctl.TRUNK] == 1) 0 else 1) } },
                { m -> Tile(Ic.Mirror, stringResource(R.string.mirrors), m, active = car[Ctl.MIRROR_FOLD] == 1, enabled = car.has(Ctl.MIRROR_FOLD)) { a.set(Ctl.MIRROR_FOLD, if (car[Ctl.MIRROR_FOLD] == 1) 0 else 1) } },
                { m -> Tile(Ic.Defrost, stringResource(R.string.defrost), m, active = car[Ctl.DEFROST_FRONT] == 1, enabled = car.has(Ctl.DEFROST_FRONT)) { a.set(Ctl.DEFROST_FRONT, if (car[Ctl.DEFROST_FRONT] == 1) 0 else 1) } },
                { m -> Tile(Ic.Car, stringResource(R.string.more), m) { a.go(Page.CAR) } },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles.chunked(3).forEach { row ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { t -> t(Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }
}
