package io.github.opendrive.byd.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.vehicle.Trip
import io.github.opendrive.byd.vehicle.TripTracker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Every trip OpenDrive has counted: totals, the last two weeks as a chart, and each drive. */
@Composable
fun TripsScreen(ui: Ui) {
    val trips = remember { TripTracker.history() }
    val totals = remember { TripTracker.totals() }
    val now = System.currentTimeMillis()
    fun startOf(field: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (field == Calendar.WEEK_OF_YEAR) set(Calendar.DAY_OF_WEEK, firstDayOfWeek) else set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
    val week = trips.filter { it.startMs >= startOf(Calendar.WEEK_OF_YEAR) }
    val month = trips.filter { it.startMs >= startOf(Calendar.MONTH) }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Total("This week", week.sumOf { it.km.toDouble() }.toFloat(), "${week.size} trips", Modifier.weight(1f))
                Total("This month", month.sumOf { it.km.toDouble() }.toFloat(), "${month.size} trips", Modifier.weight(1f))
                Total("All time", totals.km, "${totals.trips} trips  ·  ${totals.movingMs / 3_600_000} h", Modifier.weight(1f))
            }
            Panel(Modifier.fillMaxWidth().weight(1f), pad = 22.dp) {
                Column(Modifier.fillMaxSize()) {
                    Caption("The last 14 days")
                    Spacer(Modifier.height(14.dp))
                    val days = (13 downTo 0).map { back ->
                        val c0 = Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, -back); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                        }
                        val from = c0.timeInMillis; val to = from + 86_400_000L
                        c0 to trips.filter { it.startMs in from until to }.sumOf { it.km.toDouble() }.toFloat()
                    }
                    val max = (days.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(10f)
                    val accent = Od.Accent; val track = Od.CardHi
                    Canvas(Modifier.fillMaxWidth().weight(1f)) {
                        val gap = 10f
                        val bw = (size.width - gap * 13) / 14
                        days.forEachIndexed { i, (_, km) ->
                            val x = i * (bw + gap)
                            drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), CornerRadius(10f))
                            val bh = size.height * (km / max)
                            if (km > 0) drawRoundRect(if (i == 13) accent else accent.copy(alpha = .55f), Offset(x, size.height - bh), Size(bw, bh), CornerRadius(10f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth()) {
                        days.forEachIndexed { i, (c0, _) ->
                            T(if (i == 13) "Today" else SimpleDateFormat("EEEEE", Locale.ENGLISH).format(c0.time), 12.sp, Od.Dim,
                                modifier = Modifier.weight(1f), lines = 1)
                        }
                    }
                }
            }
        }
        Panel(Modifier.weight(1.1f).fillMaxHeight(), pad = 0.dp) {
            if (trips.isEmpty() && ui.car.trip == null) Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Timeline, null, tint = Od.Accent, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                T("No trips yet", 22.sp, weight = FontWeight.Medium)
                T("Every drive is counted on its own and appears here", 15.sp, Od.Dim)
            } else LazyColumn(contentPadding = PaddingValues(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Caption("Trips", Modifier.padding(bottom = 4.dp)) }
                ui.car.trip?.takeIf { now - it.lastMoveMs < 20 * 60_000L }?.let { t -> item { TripRow(t, live = true) } }
                val byDay = trips.groupBy { SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(Date(it.startMs)) }
                byDay.forEach { (day, list) ->
                    item { T(day, 14.sp, Od.Dim, FontWeight.Medium, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)) }
                    items(list) { t -> TripRow(t, live = false) }
                }
            }
        }
    }
}

@Composable
private fun Total(label: String, km: Float, sub: String, modifier: Modifier) = Panel(modifier, pad = 20.dp) {
    Column {
        Caption(label)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            T("%,d".format(km.toInt()), 38.sp, Od.Text, FontWeight.Light)
            T(" km", 16.sp, Od.Dim, modifier = Modifier.padding(bottom = 6.dp))
        }
        T(sub, 13.sp, Od.Dim)
    }
}

@Composable
private fun TripRow(t: Trip, live: Boolean) {
    val f = SimpleDateFormat("HH:mm", Locale.ENGLISH)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Od.CardHi).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(if (live) Od.Green.copy(alpha = .18f) else Od.Accent.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(if (live) Icons.Outlined.Navigation else Icons.Outlined.DirectionsCar, null, tint = if (live) Od.Green else Od.Accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(if (live) "Driving now" else "${f.format(Date(t.startMs))} – ${f.format(Date(t.lastMoveMs))}", 16.sp, weight = FontWeight.Medium)
            T(buildString {
                append("${t.minutes} min  ·  avg %.0f  ·  top %.0f km/h".format(t.avgKmh, t.maxKmh))
                t.batteryUsed?.takeIf { it > 0.5f }?.let { append("  ·  battery −%.0f%%".format(it)) }
                t.fuelUsed?.takeIf { it > 0.5f }?.let { append("  ·  fuel −%.0f%%".format(it)) }
            }, 13.sp, Od.Dim)
        }
        T("%.1f km".format(t.km), 20.sp, Od.Text, FontWeight.Medium)
    }
}
