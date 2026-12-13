package io.github.opendrive.byd.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.byd.BydTarget
import io.github.opendrive.byd.vehicle.VehicleState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(ui: Ui, a: Actions) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        DriveCard(ui.car, Modifier.width(420.dp).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            val cards = ui.setup.showMedia || ui.setup.showMessages
            if (cards) Row(Modifier.fillMaxWidth().weight(1.05f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (ui.setup.showMedia) MediaCard(ui, a, Modifier.weight(1.35f).fillMaxHeight())
                if (ui.setup.showMessages) MessagesCard(ui, Modifier.weight(1f).fillMaxHeight())
            }
            QuickTiles(ui, a, if (cards) 2 else 3, Modifier.fillMaxWidth().weight(if (cards) 1f else 3f))
        }
    }
}

// ---------------------------------------------------------------- drive

@Composable
private fun DriveCard(car: VehicleState, modifier: Modifier) {
    Panel(modifier, pad = 28.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("Drive", Modifier.weight(1f))
                SourceTag(car.source)
            }
            Spacer(Modifier.weight(.6f))
            Row(verticalAlignment = Alignment.Bottom) {
                T("%.0f".format(car.speedKmh ?: 0f), 112.sp, weight = FontWeight.ExtraLight, spacing = (-4).sp)
                Spacer(Modifier.width(10.dp))
                T("km/h", 18.sp, Od.Dim, modifier = Modifier.padding(bottom = 22.dp))
            }
            Spacer(Modifier.height(14.dp))
            GearRow(car.gear)
            Spacer(Modifier.weight(1f))
            car.batteryPct?.let { Level("Battery", it, car.evRangeKm, Od.Green); Spacer(Modifier.height(22.dp)) }
            car.fuelPct?.let { Level("Fuel", it, car.fuelRangeKm, Od.Amber); Spacer(Modifier.height(22.dp)) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Od.Line))
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Caption("Total range")
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        T(car.totalRangeKm?.toString() ?: "—", 40.sp, weight = FontWeight.Light)
                        T(" km", 16.sp, Od.Dim, modifier = Modifier.padding(bottom = 7.dp))
                    }
                }
                car.odometerKm?.let {
                    Column(horizontalAlignment = Alignment.End) {
                        Caption("Odometer")
                        Spacer(Modifier.height(4.dp))
                        T("%,d km".format(Locale.ENGLISH, it), 18.sp, Od.Dim)
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceTag(s: VehicleState.Source) {
    val (txt, col) = when (s) {
        VehicleState.Source.BYD -> "Live" to Od.Green
        VehicleState.Source.DEMO -> "Demo" to Od.Amber
        VehicleState.Source.NONE -> "No data" to Od.Faint
    }
    Row(
        Modifier.clip(CircleShape).background(col.copy(alpha = .12f)).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(7.dp))
        T(txt, 12.sp, col, FontWeight.SemiBold)
    }
}

@Composable
private fun GearRow(gear: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("P", "R", "N", "D").forEach { g ->
            val on = g == gear
            val bg by animateColorAsState(if (on) (if (g == "R") Od.Red else Od.Accent) else Od.CardHi, label = "gear")
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) {
                T(g, 18.sp, if (on) Color.White else Od.Faint, FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Level(label: String, pct: Float, rangeKm: Int?, color: Color) {
    val p by animateFloatAsState((pct / 100f).coerceIn(0f, 1f), label = "level")
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            T(label, 15.sp, Od.Dim, modifier = Modifier.weight(1f))
            T("%.0f%%".format(pct), 22.sp, weight = FontWeight.Light)
            rangeKm?.let { T("  ·  $it km", 15.sp, Od.Dim, modifier = Modifier.padding(bottom = 2.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Od.CardHi)) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(p).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = .55f), color))),
            )
        }
    }
}

// ---------------------------------------------------------------- media

@Composable
private fun MediaCard(ui: Ui, a: Actions, modifier: Modifier) {
    val m = ui.media
    Panel(modifier, onClick = { a.openMedia(m.appPackage) }, pad = 26.dp) {
        Column(Modifier.fillMaxSize()) {
            Caption("Now playing")
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(128.dp).clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF1F2A3A), Color(0xFF151B24)))),
                    contentAlignment = Alignment.Center,
                ) {
                    val art = m.art
                    if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Outlined.MusicNote, null, tint = Od.Faint, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    when {
                        !m.hasAccess -> {
                            T("Music from the car", 22.sp, weight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            T("Allow notification access to show what is playing", 15.sp, Od.Dim, lines = 2)
                            Spacer(Modifier.height(12.dp))
                            Pill("Allow") { a.fix("notifications") }
                        }
                        m.title == null -> {
                            T("Nothing playing", 22.sp, weight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            T("Tap to open the car's music", 15.sp, Od.Dim)
                        }
                        else -> {
                            T(m.title.orEmpty(), 24.sp, weight = FontWeight.Medium, lines = 2)
                            Spacer(Modifier.height(4.dp))
                            T(m.artist.orEmpty(), 16.sp, Od.Dim)
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                RoundButton(Icons.Rounded.SkipPrevious, 56.dp, Od.CardHi) { a.previous() }
                RoundButton(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 56.dp, Od.Text, Od.Bg0) { a.playPause() }
                RoundButton(Icons.Rounded.SkipNext, 56.dp, Od.CardHi) { a.next() }
            }
        }
    }
}

@Composable
fun RoundButton(icon: ImageVector, size: Dp, bg: Color, tint: Color = Od.Text, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * .5f))
    }
}

@Composable
fun Pill(text: String, filled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(if (filled) Od.Accent else Od.CardHi)
            .clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
    ) { T(text, 15.sp, if (filled) Color.White else Od.Text, FontWeight.SemiBold) }
}

// ---------------------------------------------------------------- messages

@Composable
private fun MessagesCard(ui: Ui, modifier: Modifier) {
    Panel(modifier, pad = 26.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("Messages", Modifier.weight(1f))
                if (ui.notices.isNotEmpty()) T(ui.notices.size.toString(), 13.sp, Od.Accent, FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
            if (ui.notices.isEmpty()) {
                Spacer(Modifier.weight(1f))
                Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Od.Faint, modifier = Modifier.size(34.dp).align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(10.dp))
                T("No new messages", 16.sp, Od.Dim, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.weight(1f))
            } else {
                ui.notices.take(3).forEachIndexed { i, n ->
                    if (i > 0) Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(Od.Line))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(n.title, 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        T(SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(n.time)), 13.sp, Od.Faint)
                    }
                    T(n.text, 14.sp, Od.Dim, lines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the car's own apps

/** Live detail under a tile: temperature for climate, charge for energy... */
private fun detail(p: Pin, ui: Ui): String {
    if (p !is Pin.Car) return "App"
    val car = ui.car
    val c = car.climate
    return when (p.t) {
        BydTarget.WIFI -> "Networks"
        BydTarget.BLUETOOTH -> ui.phone ?: "Devices"
        BydTarget.SOUND -> "Volume & sound"
        BydTarget.DISPLAY -> "Brightness"
        BydTarget.CLIMATE -> if (c.driverTempC != null) "%.1f°".format(c.driverTempC) + (c.fanLevel?.let { "  ·  Fan $it" } ?: "") else "Air conditioning"
        BydTarget.CAMERA -> "Panoramic view"
        BydTarget.ENERGY -> car.batteryPct?.let { "%.0f%%".format(it) + (car.evRangeKm?.let { r -> "  ·  $r km" } ?: "") } ?: "Consumption & charging"
        BydTarget.VEHICLE -> "Car settings"
        BydTarget.SETTINGS -> "The car's settings"
        BydTarget.PHONE -> ui.phone ?: "Calls & contacts"
        BydTarget.MUSIC -> ui.media.title ?: "The car's music"
        BydTarget.RADIO -> "FM & AM"
        BydTarget.NAVIGATION -> "Navigation"
    }
}

@Composable
private fun QuickTiles(ui: Ui, a: Actions, rows: Int, modifier: Modifier) {
    val slots = (0 until rows * 4).map { ui.tiles.getOrNull(it) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        slots.chunked(4).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEachIndexed { c, p ->
                    val i = r * 4 + c
                    QuickTile(p, if (p != null) detail(p, ui) else "", Modifier.weight(1f).fillMaxHeight(),
                        onClick = { if (p != null) a.open(p) else a.editTile(i) },
                        onLongClick = { a.editTile(i) })
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun QuickTile(p: Pin?, sub: String, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    if (p == null) {
        Box(
            modifier.clip(shape).border(1.5.dp, Od.Line, shape).combinedClickable(onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Add, null, tint = Od.Faint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                T("Add", 16.sp, Od.Faint)
            }
        }
        return
    }
    Box(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(lerpColor(Od.Card, Color.White, .025f), Od.Card)))
            .border(1.dp, Od.Line, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(18.dp),
    ) {
        Box(Modifier.align(Alignment.TopEnd)) { PinIcon(p, 40.dp) }
        Column(Modifier.align(Alignment.BottomStart)) {
            T(p.title, 19.sp, weight = FontWeight.Medium)
            T(sub, 14.sp, Od.Dim)
        }
    }
}
