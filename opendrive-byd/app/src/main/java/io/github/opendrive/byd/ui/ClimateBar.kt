package io.github.opendrive.byd.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.vehicle.Ctl

/**
 * The AC line along the bottom: driver temperature, power, A/C, auto, fan, recirculation,
 * defrost and passenger temperature. The arrow opens the car's own climate app.
 */
@Composable
fun ClimateBar(ui: Ui, a: Actions, modifier: Modifier = Modifier, height: Dp = 84.dp) {
    BoxWithConstraints(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(26.dp)).background(Od.Card)
            .clickable { a.go(Page.CLIMATE) }.semantics { contentDescription = "Open climate" },
    ) {
        // with room: spread out with labels; without: compact, icons only, and it scrolls sideways if still too wide
        val roomy = maxWidth >= 1060.dp
        val c = ui.car.climate
        val on = c.on == true
        val content: @Composable RowScope.() -> Unit = {
            Temp(c.driverTempC, "Driver", roomy, { a.climate("temp_d-") }, { a.climate("temp_d+") })
            if (roomy) Spacer(Modifier.weight(1f)) else Spacer(Modifier.width(12.dp))
            Chip(Icons.Outlined.PowerSettingsNew, "Climate power", on, tight = !roomy) { a.climate("power") }
            Chip(null, "A/C", c.compressorOn == true, label = "A/C", tight = !roomy) { a.climate("ac") }
            Chip(null, "Auto", ui.car[Ctl.AC_AUTO] == 1, label = "AUTO", tight = !roomy) { a.climate("auto") }
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier.clip(CircleShape).background(Od.CardHi).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Small(Icons.Rounded.Remove, "Fan down", if (roomy) 46.dp else 40.dp) { a.climate("fan-") }
                Icon(Icons.Outlined.Air, null, tint = if (on) Od.Accent else Od.Dim, modifier = Modifier.padding(horizontal = 6.dp).size(24.dp))
                T((c.fanLevel ?: 0).toString(), 20.sp, weight = FontWeight.Medium, modifier = Modifier.padding(end = 6.dp))
                Small(Icons.Rounded.Add, "Fan up", if (roomy) 46.dp else 40.dp) { a.climate("fan+") }
            }
            Spacer(Modifier.width(10.dp))
            Chip(Icons.Outlined.Loop, "Recirculation", c.recirculation == true, tight = !roomy) { a.climate("recirc") }
            Chip(if (roomy) Icons.Outlined.DeviceThermostat else null, "Front defrost", ui.car[Ctl.DEFROST_FRONT] == 1, label = "FRONT", tight = !roomy) { a.climate("defrost_front") }
            Chip(if (roomy) Icons.Outlined.DeviceThermostat else null, "Rear defrost", ui.car[Ctl.DEFROST_REAR] == 1, label = "REAR", tight = !roomy) { a.climate("defrost_rear") }
            // compact: the Climate tile and side-bar pin still open the car's own climate window
            if (roomy) Box(
                Modifier.padding(start = 6.dp).size(48.dp).clip(CircleShape).clickable { a.climate("open") }
                    .semantics { contentDescription = "Open the car's climate" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.OpenInNew, null, tint = Od.Dim, modifier = Modifier.size(22.dp)) }
            if (roomy) Spacer(Modifier.weight(1f)) else Spacer(Modifier.width(12.dp))
            Temp(c.passengerTempC, "Passenger", roomy, { a.climate("temp_p-") }, { a.climate("temp_p+") })
        }
        if (roomy) Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, content = content)
        else Row(
            Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}

@Composable
private fun Temp(t: Float?, who: String, roomy: Boolean, down: () -> Unit, up: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Small(Icons.Rounded.Remove, "$who colder", if (roomy) 46.dp else 40.dp, down)
        Column(Modifier.width(if (roomy) 96.dp else 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(t?.let { "%.1f°".format(it) } ?: "--", if (roomy) 28.sp else 22.sp, weight = FontWeight.Light)
            T(who.uppercase(), 10.sp, Od.Faint, FontWeight.SemiBold, spacing = 1.2.sp)
        }
        Small(Icons.Rounded.Add, "$who warmer", if (roomy) 46.dp else 40.dp, up)
    }
}

@Composable
private fun Small(icon: ImageVector, desc: String, size: Dp = 46.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Od.CardHi).clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Od.Text, modifier = Modifier.size(24.dp)) }
}

@Composable
private fun Chip(icon: ImageVector?, desc: String, active: Boolean, label: String? = null, tight: Boolean = false, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) Od.Accent else Od.CardHi, label = "chip")
    val fg = if (active) Od.OnAccent else Od.Dim
    Row(
        Modifier.padding(horizontal = if (tight) 3.dp else 4.dp).height(if (tight) 44.dp else 50.dp).clip(CircleShape).background(bg).clickable(onClick = onClick)
            .semantics { contentDescription = desc }
            .padding(horizontal = if (tight) 11.dp else if (label != null) 16.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        if (icon != null && label != null) Spacer(Modifier.width(6.dp))
        if (label != null) T(label, 14.sp, fg, FontWeight.Bold)
    }
}
