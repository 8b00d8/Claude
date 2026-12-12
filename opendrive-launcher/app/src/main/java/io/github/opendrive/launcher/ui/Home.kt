package io.github.opendrive.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.apps.AppEntry
import io.github.opendrive.launcher.media.NowPlaying
import io.github.opendrive.launcher.vehicle.ClimateState
import io.github.opendrive.launcher.vehicle.VehicleState
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

class HomeActions(
    val openSettings: () -> Unit,
    val openDrawer: () -> Unit,
    val launch: (AppEntry) -> Unit,
    val togglePin: (AppEntry) -> Unit,
    val media: MediaActions,
    val climate: ClimateActions,
)

class MediaActions(
    val playPause: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val requestAccess: () -> Unit,
    val openPlayer: () -> Unit,
)

class ClimateActions(
    val power: () -> Unit,
    val temp: (driver: Boolean, delta: Float) -> Unit,
    val fan: (delta: Int) -> Unit,
    val compressor: () -> Unit,
    val recirc: () -> Unit,
)

@Composable
fun HomeScreen(
    car: VehicleState,
    media: NowPlaying,
    pinned: List<AppEntry>,
    actions: HomeActions,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Backdrop)
            .systemBarsPadding()
            .padding(20.dp)
    ) {
        val landscape = maxWidth > maxHeight
        val gap = 16.dp
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            StatusRow(car, actions.openSettings, if (landscape) null else actions.openDrawer)
            if (landscape) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                        DriveCard(car, Modifier.weight(1.25f).fillMaxWidth())
                        EnergyCard(car, Modifier.weight(1f).fillMaxWidth())
                    }
                    Column(Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(gap)) {
                        MediaCard(media, actions.media, Modifier.weight(1f).fillMaxWidth())
                        AppsPanel(pinned, actions, Modifier.weight(1.15f).fillMaxWidth())
                    }
                }
            } else {
                DriveCard(car, Modifier.weight(1.3f).fillMaxWidth())
                EnergyCard(car, Modifier.weight(0.9f).fillMaxWidth())
                MediaCard(media, actions.media, Modifier.weight(0.75f).fillMaxWidth())
                AppsPanel(pinned, actions, Modifier.weight(1.1f).fillMaxWidth())
            }
            ClimateBar(car.climate, actions.climate, actions.openDrawer, enabled = car.source != VehicleState.Source.NONE)
        }
    }
}

// ---------------------------------------------------------------- status row

@Composable
private fun StatusRow(car: VehicleState, openSettings: () -> Unit, openDrawer: (() -> Unit)?) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) { now = Date(); delay(1000) }
    }
    val timeFmt = remember { android.text.format.DateFormat.getTimeFormat(ctx) }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.FULL) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(timeFmt.format(now), fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = C.Text)
        Spacer(Modifier.width(16.dp))
        Text(
            dateFmt.format(now), style = MaterialTheme.typography.bodyLarge, color = C.Dim,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        car.outsideTempC?.let {
            Chip(Icons.Rounded.Thermostat, "${stringResource(R.string.outside)} ${it.roundToInt()}°", C.Text)
            Spacer(Modifier.width(10.dp))
        }
        val (label, color) = when (car.source) {
            VehicleState.Source.BYD -> stringResource(R.string.source_byd) to C.Accent
            VehicleState.Source.DEMO -> stringResource(R.string.source_demo) to C.Fuel
            VehicleState.Source.NONE -> stringResource(R.string.source_none) to C.Dim
        }
        Chip(Icons.Rounded.DirectionsCar, label, color)
        Spacer(Modifier.width(10.dp))
        if (openDrawer != null) {
            RoundIcon(Icons.Rounded.Apps, stringResource(R.string.all_apps), onClick = openDrawer)
            Spacer(Modifier.width(10.dp))
        }
        RoundIcon(Icons.Rounded.Settings, stringResource(R.string.settings), onClick = openSettings)
    }
}

@Composable
private fun Chip(icon: ImageVector, text: String, tint: Color) {
    Row(
        Modifier.clip(CircleShape).background(C.Button).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint)
    }
}

@Composable
fun RoundIcon(
    icon: ImageVector,
    description: String?,
    size: Int = 52,
    tint: Color = C.Text,
    background: Color = C.Button,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (enabled) tint else C.Faint, modifier = Modifier.size((size * 0.48f).dp))
    }
}

// ---------------------------------------------------------------- drive card

@Composable
private fun DriveCard(car: VehicleState, modifier: Modifier) {
    val speed by animateFloatAsState(car.speedKmh ?: 0f, tween(450), label = "speed")
    Panel(modifier) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val d = minOf(maxWidth, maxHeight * 1.15f)
            Canvas(Modifier.size(d)) {
                val stroke = size.minDimension * 0.055f
                val inset = stroke / 2 + 4f
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                drawArc(C.Stroke, 135f, 270f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val frac = (speed / MAX_GAUGE).coerceIn(0f, 1f)
                if (frac > 0.002f) {
                    drawArc(
                        Brush.sweepGradient(listOf(C.Cool, C.Accent, C.Accent, C.Cool)),
                        135f, 270f * frac, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    car.speedKmh?.let { speed.roundToInt().toString() } ?: "--",
                    style = MaterialTheme.typography.displayLarge,
                    fontSize = (d.value * 0.3f).coerceIn(48f, 140f).sp,
                    color = C.Text,
                )
                Text(stringResource(R.string.speed_unit), style = MaterialTheme.typography.titleMedium, color = C.Dim)
                Spacer(Modifier.height(12.dp))
                GearRow(car.gear)
            }
        }
    }
}

@Composable
private fun GearRow(gear: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf("P", "R", "N", "D").forEach { g ->
            val active = gear?.startsWith(g) == true || (g == "D" && gear == "S")
            Text(
                g,
                fontSize = 22.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) C.Accent else C.Faint,
            )
        }
    }
}

private const val MAX_GAUGE = 180f

// ---------------------------------------------------------------- energy card

@Composable
private fun EnergyCard(car: VehicleState, modifier: Modifier) {
    val km = stringResource(R.string.km)
    Panel(modifier) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            EnergyBar(
                Icons.Rounded.BatteryChargingFull, stringResource(R.string.battery),
                car.batteryPct, car.evRangeKm?.let { "$it $km" }, Brush.horizontalGradient(listOf(C.Cool, C.Accent)),
            )
            if (car.fuelPct != null || car.fuelRangeKm != null) {
                EnergyBar(
                    Icons.Rounded.LocalGasStation, stringResource(R.string.fuel),
                    car.fuelPct, car.fuelRangeKm?.let { "$it $km" }, Brush.horizontalGradient(listOf(C.Warm, C.Fuel)),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Stat(stringResource(R.string.total_range), car.totalRangeKm?.let { "$it $km" } ?: "--")
                Spacer(Modifier.weight(1f))
                Stat(stringResource(R.string.odometer), car.odometerKm?.let { "%,d %s".format(it, km) } ?: "--", end = true)
            }
        }
    }
}

@Composable
private fun EnergyBar(icon: ImageVector, label: String, pct: Float?, range: String?, brush: Brush) {
    val anim by animateFloatAsState((pct ?: 0f) / 100f, tween(600), label = "bar")
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = C.Dim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = C.Dim)
            Spacer(Modifier.weight(1f))
            Text(pct?.let { "${it.roundToInt()}%" } ?: "--", style = MaterialTheme.typography.titleLarge, color = C.Text)
            if (range != null) {
                Text("  ·  $range", style = MaterialTheme.typography.titleMedium, color = C.Dim)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(C.Stroke)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(anim.coerceIn(0f, 1f)).clip(CircleShape).background(brush))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, end: Boolean = false) {
    Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = C.Faint)
        Text(value, style = MaterialTheme.typography.titleMedium, color = C.Text)
    }
}

// ---------------------------------------------------------------- media card

@Composable
private fun MediaCard(np: NowPlaying, actions: MediaActions, modifier: Modifier) {
    Panel(modifier, padding = 16.dp) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1B3B4F), Color(0xFF173A2E))))
                    .clickable(onClick = actions.openPlayer),
                contentAlignment = Alignment.Center,
            ) {
                val art = np.art
                if (art != null) {
                    Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(Icons.Rounded.MusicNote, null, tint = C.Dim, modifier = Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                if (!np.hasAccess) {
                    Text(
                        stringResource(R.string.enable_media),
                        style = MaterialTheme.typography.titleMedium, color = C.Accent,
                        modifier = Modifier.clickable(onClick = actions.requestAccess),
                    )
                } else {
                    Text(
                        np.title ?: stringResource(R.string.no_media),
                        style = MaterialTheme.typography.titleLarge, color = C.Text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    np.artist?.let {
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = C.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RoundIcon(Icons.Rounded.SkipPrevious, null, 48, onClick = actions.previous)
                        RoundIcon(
                            if (np.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, 60,
                            tint = C.OnAccent, background = C.Accent, onClick = actions.playPause,
                        )
                        RoundIcon(Icons.Rounded.SkipNext, null, 48, onClick = actions.next)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- pinned apps

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppsPanel(pinned: List<AppEntry>, actions: HomeActions, modifier: Modifier) {
    Panel(modifier, padding = 14.dp) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = 4
            val rows = 2
            val cellW = maxWidth / cols
            val cellH = maxHeight / rows
            val items = pinned.take(cols * rows)
            Column {
                for (r in 0 until rows) {
                    Row {
                        for (c in 0 until cols) {
                            val app = items.getOrNull(r * cols + c)
                            Box(Modifier.size(cellW, cellH), contentAlignment = Alignment.Center) {
                                if (app != null) AppTile(app, minOf(cellW, cellH), { actions.launch(app) }, { actions.togglePin(app) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(app: AppEntry, cell: androidx.compose.ui.unit.Dp, onClick: () -> Unit, onLongClick: () -> Unit) {
    val icon = (cell * 0.52f).coerceIn(40.dp, 88.dp)
    Column(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(app.icon, app.label, Modifier.size(icon))
        Spacer(Modifier.height(6.dp))
        Text(
            app.label, style = MaterialTheme.typography.bodyMedium, color = C.Text,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = cell),
        )
    }
}

// ---------------------------------------------------------------- climate bar

@Composable
private fun ClimateBar(c: ClimateState, a: ClimateActions, openDrawer: () -> Unit, enabled: Boolean) {
    val on = c.on == true
    Panel(Modifier.fillMaxWidth(), padding = 12.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 980.dp
            val showApps = maxWidth >= 760.dp
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RoundIcon(
                    Icons.Rounded.PowerSettingsNew, stringResource(R.string.power), 60,
                    tint = if (on) C.OnAccent else C.Text, background = if (on) C.Accent else C.Button,
                    enabled = enabled, onClick = a.power,
                )
                TempControl(stringResource(R.string.driver), c.driverTempC, enabled, compact) { a.temp(true, it) }
                FanControl(c, enabled, compact, a.fan)
                ToggleChip(Icons.Rounded.AcUnit, stringResource(R.string.ac), c.compressorOn == true, enabled, C.Cool, compact, a.compressor)
                ToggleChip(Icons.Rounded.Autorenew, stringResource(R.string.recirc), c.recirculation == true, enabled, C.Accent, compact, a.recirc)
                TempControl(stringResource(R.string.passenger), c.passengerTempC, enabled, compact) { a.temp(false, it) }
                if (showApps) {
                    RoundIcon(Icons.Rounded.Apps, stringResource(R.string.all_apps), 60, background = C.Button, onClick = openDrawer)
                }
            }
        }
    }
}

@Composable
private fun TempControl(label: String, temp: Float?, enabled: Boolean, compact: Boolean, change: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.Rounded.Remove, null, 48, tint = C.Cool, background = C.Button, enabled = enabled) { change(-1f) }
        Column(Modifier.width(if (compact) 70.dp else 92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(temp?.let { "${it.roundToInt()}°" } ?: "--°", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = C.Text)
            Text(label, style = MaterialTheme.typography.labelMedium, color = C.Dim)
        }
        RoundIcon(Icons.Rounded.Add, null, 48, tint = C.Warm, background = C.Button, enabled = enabled) { change(1f) }
    }
}

@Composable
private fun FanControl(c: ClimateState, enabled: Boolean, compact: Boolean, change: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.Rounded.Remove, null, 44, background = C.Button, enabled = enabled) { change(-1) }
        Column(Modifier.width(if (compact) 70.dp else 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Air, null, tint = C.Dim, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(c.fanLevel?.toString() ?: "-", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = C.Text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 4.dp)) {
                for (i in 1..c.fanMax) {
                    Box(
                        Modifier.size(width = 7.dp, height = 5.dp).clip(CircleShape)
                            .background(if ((c.fanLevel ?: 0) >= i) C.Accent else C.Stroke)
                    )
                }
            }
        }
        RoundIcon(Icons.Rounded.Add, null, 44, background = C.Button, enabled = enabled) { change(1) }
    }
}

@Composable
private fun ToggleChip(icon: ImageVector, label: String, active: Boolean, enabled: Boolean, color: Color, compact: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .height(52.dp)
            .clip(CircleShape)
            .background(if (active) color.copy(alpha = 0.18f) else C.Button)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 14.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = if (active) color else C.Dim, modifier = Modifier.size(22.dp))
        if (!compact) {
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (active) color else C.Dim)
        }
    }
}
