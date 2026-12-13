package io.github.opendrive.byd.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.byd.DoorArt
import io.github.opendrive.byd.vehicle.Ctl

private val NAMES = mapOf(
    Ctl.DOOR_FL to "Driver's door", Ctl.DOOR_FR to "Front passenger door",
    Ctl.DOOR_RL to "Rear left door", Ctl.DOOR_RR to "Rear right door",
    Ctl.TRUNK to "Boot", Ctl.HOOD to "Bonnet",
)
private val SHORT = mapOf(
    Ctl.DOOR_FL to "Front left", Ctl.DOOR_FR to "Front right",
    Ctl.DOOR_RL to "Rear left", Ctl.DOOR_RR to "Rear right",
    Ctl.TRUNK to "Boot", Ctl.HOOD to "Bonnet",
)

/**
 * Full-screen door alert. With the car's own BYD pictures, each opening fades in the BYD drawing
 * of that door open on top of the BYD drawing of the car, and fades it out again when it closes.
 * Without them, the openings are shown as labelled tiles placed where they are on the car.
 */
@Composable
fun DoorAlert(doors: Map<Ctl, Boolean>, art: DoorArt?, a: Actions) {
    val open = Ctl.openings.filter { doors[it] == true }
    Box(
        Modifier.fillMaxSize().background(Od.Bg0).background(Od.background)
            .clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(32.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (art?.found == true) BydCar(art, doors) else DoorPlan(doors)
            }
            Spacer(Modifier.width(48.dp))
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                val all = open.isEmpty()
                Icon(
                    if (all) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber, null,
                    tint = if (all) Od.Green else Od.Amber, modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(16.dp))
                T(
                    when {
                        all -> "All closed"
                        open.size == 1 -> "${NAMES[open[0]]} open"
                        else -> "${open.size} openings"
                    },
                    40.sp, weight = FontWeight.Light,
                )
                Spacer(Modifier.height(8.dp))
                T(if (all) "Everything is shut." else "Check before driving off.", 18.sp, Od.Dim)
                Spacer(Modifier.height(30.dp))
                Ctl.openings.forEach { c ->
                    val isOpen = doors[c] == true
                    val dot by animateColorAsState(if (isOpen) Od.Amber else Od.Faint, tween(400), label = "dot")
                    Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                        Spacer(Modifier.width(16.dp))
                        T(NAMES[c].orEmpty(), 19.sp, if (isOpen) Od.Text else Od.Dim, modifier = Modifier.weight(1f))
                        T(if (isOpen) "Open" else "Closed", 16.sp, if (isOpen) Od.Amber else Od.Faint, FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(34.dp))
                Pill("Close") { a.dismissDoors() }
            }
        }
    }
}

/** The car's own BYD drawing, with the BYD "open" drawing of each opening layered on top. */
@Composable
private fun BydCar(art: DoorArt, doors: Map<Ctl, Boolean>) {
    val body = art.body ?: return
    Box(Modifier.aspectRatio(body.width.toFloat() / body.height), contentAlignment = Alignment.Center) {
        Image(body, "Car", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        Ctl.openings.forEach { c ->
            val img = art.parts[c] ?: return@forEach
            // a door picture only lines up if it is drawn on the same canvas as the car
            val same = kotlin.math.abs(img.width.toFloat() / img.height - body.width.toFloat() / body.height) < .03f
            if (!same) return@forEach
            val t by animateFloatAsState(if (doors[c] == true) 1f else 0f, tween(650), label = "door")
            if (t > 0f) Image(
                img, null,
                Modifier.fillMaxSize().graphicsLayer { alpha = t; scaleX = .985f + .015f * t; scaleY = .985f + .015f * t },
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/** No BYD pictures on this device: the six openings as tiles, placed where they are on the car. */
@Composable
private fun DoorPlan(doors: Map<Ctl, Boolean>) = BoxWithConstraints(contentAlignment = Alignment.Center) {
    // the plan is 300 x 660 at full size; shrink it evenly to fit the room there is
    val u = minOf(1f, maxHeight / 660.dp, maxWidth / 300.dp)
    val g = 14.dp * u
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(g)) {
        Caption("Front")
        PlanTile(Ctl.HOOD, doors, 300.dp * u, 96.dp * u)
        Row(horizontalArrangement = Arrangement.spacedBy(g)) {
            PlanTile(Ctl.DOOR_FL, doors, 143.dp * u, 150.dp * u); PlanTile(Ctl.DOOR_FR, doors, 143.dp * u, 150.dp * u)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(g)) {
            PlanTile(Ctl.DOOR_RL, doors, 143.dp * u, 150.dp * u); PlanTile(Ctl.DOOR_RR, doors, 143.dp * u, 150.dp * u)
        }
        PlanTile(Ctl.TRUNK, doors, 300.dp * u, 96.dp * u)
        Caption("Rear")
    }
}

@Composable
private fun PlanTile(c: Ctl, doors: Map<Ctl, Boolean>, w: Dp, h: Dp) {
    val isOpen = doors[c] == true
    val bg by animateColorAsState(if (isOpen) Od.Amber.copy(alpha = .16f) else Od.Card, tween(500), label = "bg")
    val line by animateColorAsState(if (isOpen) Od.Amber else Od.Line, tween(500), label = "line")
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.size(w, h).clip(shape).background(bg).border(1.5.dp, line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T(SHORT[c].orEmpty(), 16.sp, if (isOpen) Od.Text else Od.Dim, FontWeight.Medium)
            T(if (isOpen) "Open" else "Closed", 13.sp, if (isOpen) Od.Amber else Od.Faint)
        }
    }
}
