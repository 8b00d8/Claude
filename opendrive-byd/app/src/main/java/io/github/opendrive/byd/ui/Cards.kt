package io.github.opendrive.byd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.vehicle.Ctl

/*
 * Extra OpenDrive cards for the home: Speed, Battery and fuel, Car, Trip and Navigation.
 * The original Drive card stays as it is; these are added from "Add to home".
 */

private val darkShape @Composable get() = RoundedCornerShape(Od.Radius)

/** A dark card, like the car's instrument cluster. */
@Composable
private fun Dark(modifier: Modifier, onClick: (() -> Unit)?, content: @Composable BoxScope.() -> Unit) {
    val shape = darkShape
    Box(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF111821), Color(0xFF070A0E))))
            .border(1.dp, Color.White.copy(alpha = .08f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

/** The lit speedometer with the turn signals. */
@Composable
fun SpeedCard(ui: Ui, modifier: Modifier, onClick: (() -> Unit)?) {
    val c = ui.car
    var blink by remember { mutableStateOf(true) }
    val signalling = (c[Ctl.TURN_LEFT] ?: 0) == 1 || (c[Ctl.TURN_RIGHT] ?: 0) == 1
    LaunchedEffect(signalling) { while (signalling) { blink = !blink; kotlinx.coroutines.delay(420) }; blink = true }
    Dark(modifier, onClick) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Speedometer(c) }
        Arrow(true, (c[Ctl.TURN_LEFT] ?: 0) == 1 && blink, Modifier.align(Alignment.TopStart).scale(.8f))
        Arrow(false, (c[Ctl.TURN_RIGHT] ?: 0) == 1 && blink, Modifier.align(Alignment.TopEnd).scale(.8f))
    }
}

/** Battery and fuel as rings, with the range. */
@Composable
fun EnergyCard(ui: Ui, modifier: Modifier, onClick: (() -> Unit)?) {
    val c = ui.car
    Dark(modifier, onClick) {
        Column(Modifier.fillMaxSize()) {
            Caption("Energy", color = InkDim)
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                c.batteryPct?.let { Ring(it, Od.Green, "Battery", c.evRangeKm?.let { r -> "$r km" }) }
                c.fuelPct?.let { Ring(it, Od.Amber, "Fuel", c.fuelRangeKm?.let { r -> "$r km" }) }
                if (c.batteryPct == null && c.fuelPct == null) T("Waiting for the car", 15.sp, InkDim)
            }
            c.totalRangeKm?.let {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    T("$it", 26.sp, Ink, FontWeight.Light); T("  km in all", 14.sp, InkDim)
                }
            }
        }
    }
}

/** The car from above, with its doors, lock, lights and windows. */
@Composable
fun CarCard(ui: Ui, modifier: Modifier, onClick: (() -> Unit)?) {
    val c = ui.car
    var blink by remember { mutableStateOf(true) }
    val signalling = (c[Ctl.TURN_LEFT] ?: 0) == 1 || (c[Ctl.TURN_RIGHT] ?: 0) == 1
    LaunchedEffect(signalling) { while (signalling) { blink = !blink; kotlinx.coroutines.delay(420) }; blink = true }
    Panel(modifier, onClick = onClick, pad = 16.dp) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth > 380.dp) Row(verticalAlignment = Alignment.CenterVertically) {
                CarFromAbove(c, blink, Modifier.fillMaxHeight().aspectRatio(.68f))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { CarStatus(c) }
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CarFromAbove(c, blink, Modifier.weight(1f).aspectRatio(.68f))
                val open = Ctl.openings.count { (c[it] ?: 0) == 1 }
                T(if (open > 0) "$open open" else if ((c[Ctl.LOCK] ?: 0) == 1) "Locked" else "All closed", 15.sp, if (open > 0) Od.Amber else Od.Text, FontWeight.Medium)
            }
        }
    }
}

/** This trip in big numbers. */
@Composable
fun TripCard(ui: Ui, modifier: Modifier, onClick: (() -> Unit)?) {
    val t = ui.car.trip
    Panel(modifier, onClick = onClick, pad = 18.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Timeline, null, tint = Od.Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp)); Caption("This trip")
            }
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                TripNum(t?.let { "%.1f".format(it.km) } ?: "–", "km")
                TripNum(t?.let { "${it.minutes}" } ?: "–", "min")
                TripNum(t?.let { "%.0f".format(it.avgKmh) } ?: "–", "km/h average")
                TripNum(t?.let { "%.0f".format(it.maxKmh) } ?: "–", "km/h top")
            }
        }
    }
}

@Composable
private fun TripNum(v: String, label: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    T(v, 30.sp, Od.Text, FontWeight.Light)
    T(label, 12.sp, Od.Dim)
}

/**
 * Google Maps on the home. While a route is driven it shows the next turn, the distance to it and
 * the time and arrival left, read from Google Maps' own notification. Otherwise: where to?
 */
@Composable
fun NavCard(ui: Ui, a: Actions, modifier: Modifier, editing: Boolean) {
    val nav = ui.nav
    val maps = ui.apps.firstOrNull { it.packageName == "com.google.android.apps.maps" }
    Panel(modifier, onClick = if (editing) null else ({ a.maps(null) }), pad = 18.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (maps != null) Image(maps.icon, null, Modifier.size(24.dp)) else Icon(Icons.Outlined.Map, null, tint = Od.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Caption(if (nav != null) "Navigating" else "Navigation", Modifier.weight(1f))
                if (nav != null) Box(Modifier.size(8.dp).clip(CircleShape).background(Od.Green))
            }
            Spacer(Modifier.height(12.dp))
            if (nav != null) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)).background(Od.Accent), contentAlignment = Alignment.Center) {
                        val arrow = remember(nav.arrow) { nav.arrow?.asImageBitmap() }
                        if (arrow != null) Image(arrow, null, Modifier.size(64.dp))
                        else Icon(Icons.Outlined.Navigation, null, tint = Color.White, modifier = Modifier.size(48.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        T(nav.title, 28.sp, Od.Text, FontWeight.Medium, lines = 2)
                        if (nav.text.isNotBlank()) T(nav.text, 17.sp, Od.Dim, lines = 2)
                    }
                }
                if (nav.sub.isNotBlank()) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Od.CardHi).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Flag, null, tint = Od.Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    T(nav.sub, 16.sp, Od.Text, FontWeight.Medium)
                }
            } else {
                T("Where to?", 28.sp, Od.Text, FontWeight.Medium)
                T("Start a route in Google Maps and it shows here: the next turn and when you arrive", 14.sp, Od.Dim, lines = 2)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Icons.Outlined.Home to "Home", Icons.Outlined.Work to "Work",
                        Icons.Outlined.EvStation to "Charging", Icons.Outlined.LocalGasStation to "Petrol",
                    ).forEach { (icon, label) ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Od.CardHi)
                                .then(if (editing) Modifier else Modifier.clickable {
                                    a.maps(when (label) { "Charging" -> "charging station"; "Petrol" -> "petrol station"; else -> label })
                                }).padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(icon, null, tint = Od.Accent, modifier = Modifier.size(22.dp))
                            T(label, 13.sp, Od.Text)
                        }
                    }
                }
            }
        }
    }
}

/** The power flow: battery, engine, motor and wheels, live. */
@Composable
fun FlowCard(ui: Ui, modifier: Modifier, onClick: (() -> Unit)?) {
    val g by rememberAccel(ui.car.speedKmh)
    PowerFlow(ui.car, flowOf(ui.car, g), modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), compact = true)
}
