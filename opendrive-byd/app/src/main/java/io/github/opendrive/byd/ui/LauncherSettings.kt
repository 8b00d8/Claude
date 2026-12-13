package io.github.opendrive.byd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.opendrive.byd.Prefs
import io.github.opendrive.byd.apps.AppEntry
import io.github.opendrive.byd.byd.BydTarget
import io.github.opendrive.byd.vehicle.VehicleState

@Composable
fun LauncherSettings(ui: Ui, a: Actions) {
    val s = ui.setup
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item {
                Section("Home screen") {
                    Row_(Icons.Outlined.Home, "Default home app",
                        if (s.isHome) "OpenDrive opens with the Home key" else "Pick OpenDrive in the car's home app setting",
                        ok = s.isHome) { Pill(if (s.isHome) "Change" else "Set", !s.isHome) { a.fix("home") } }
                    Line()
                    Row_(Icons.Outlined.SwapHoriz, "Replace the stock BYD home",
                        if (s.guard) "When the BYD home screen appears, OpenDrive opens instead"
                        else "For cars that do not let you pick a home app. Needs the OpenDrive home accessibility service",
                        ok = s.guard) {
                        if (s.guard) Toggle(s.replaceHome) { a.toggle("replace_home") } else Pill("Turn on") { a.fix("accessibility") }
                    }
                    Line()
                    Row_(Icons.Outlined.PowerSettingsNew, "Open when the car starts", "Show OpenDrive after start-up and when the screen wakes") {
                        Toggle(s.autostart) { a.toggle("autostart") }
                    }
                    Line()
                    Row_(Icons.Outlined.RadioButtonChecked, "Floating Home button",
                        if (s.overlay) "A round button over the car's apps that brings you back here. Hidden in reverse"
                        else "Needs permission to appear over other apps",
                        ok = s.overlay) {
                        if (s.overlay) Toggle(s.floating) { a.toggle("floating") } else Pill("Allow") { a.fix("overlay") }
                    }
                    Line()
                    Row_(Icons.Outlined.Notifications, "Music and messages",
                        if (s.notifications) "Now playing and messages are shown on the home screen" else "Needs notification access",
                        ok = s.notifications) {
                        if (!s.notifications) Pill("Allow") { a.fix("notifications") } else Ok()
                    }
                }
            }
            item {
                Section("Door alert") {
                    Row_(Icons.Outlined.SensorDoor, "Show when a door opens",
                        "Doors, boot and bonnet, while parked. Uses the car's own BYD pictures") {
                        Toggle(s.doorAlert) { a.toggle("door_alert") }
                    }
                    Line()
                    val art = ui.doorArt
                    Row_(Icons.Outlined.Image, "BYD car pictures",
                        when {
                            art == null -> "Looking in the car's BYD apps…"
                            art.found -> "Found in ${art.pkg}: car and ${art.parts.size} door pictures"
                            else -> "None found on this device. The alert lists what is open instead"
                        },
                        ok = art?.found == true) { Pill("Try it", false) { a.testDoors() } }
                    if (art != null && art.names.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        T(art.names.joinToString("  ·  "), 12.sp, Od.Faint, lines = 4, modifier = Modifier.padding(start = 62.dp))
                    }
                }
            }
            item {
                Section("Vehicle data") {
                    Row_(Icons.Outlined.Sensors, "Source",
                        when (ui.car.source) {
                            VehicleState.Source.BYD -> "Reading the car through BYD's vehicle service"
                            VehicleState.Source.DEMO -> "Demo values (no BYD vehicle service on this device)"
                            VehicleState.Source.NONE -> "No data"
                        }) {
                        Segmented(listOf("Auto", "Car", "Demo"), ui.dataMode.ordinal) { a.dataMode(Prefs.DataMode.entries[it]) }
                    }
                }
            }
            item {
                Section("About") {
                    Row_(Icons.Outlined.Info, "OpenDrive ${s.version}",
                        "Open-source launcher for BYD DiLink head units. Not made by or affiliated with BYD. " +
                            "Settings, camera, climate and phone are the car's own software.") {}
                }
            }
        }
        Panel(Modifier.width(460.dp).fillMaxHeight(), pad = 0.dp) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(start = 26.dp, end = 26.dp, top = 26.dp, bottom = 10.dp)) {
                    Caption("Shortcuts")
                    Spacer(Modifier.height(6.dp))
                    T("What each button opens on this car. Tap to choose another app", 14.sp, Od.Dim, lines = 2)
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                    items(BydTarget.entries) { t ->
                        val opens = ui.targets[t]
                        Row(
                            Modifier.fillMaxWidth().clickable { a.pickTarget(t) }.padding(horizontal = 26.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                T(t.title, 17.sp)
                                T(opens ?: "Not found — tap to choose", 14.sp, if (opens != null) Od.Dim else Od.Amber)
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = Od.Faint)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Caption(title, Modifier.padding(start = 6.dp, bottom = 10.dp))
        Panel(Modifier.fillMaxWidth(), pad = 22.dp) { Column(content = content) }
    }
}

@Composable
private fun Line() = Box(Modifier.padding(start = 62.dp, top = 14.dp, bottom = 14.dp).fillMaxWidth().height(1.dp).background(Od.Line))

@Composable
private fun Row_(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    sub: String,
    ok: Boolean? = null,
    end: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Od.CardHi), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (ok == false) Od.Amber else Od.Text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            T(title, 17.sp, weight = FontWeight.Medium)
            T(sub, 14.sp, Od.Dim, lines = 2)
        }
        Spacer(Modifier.width(16.dp))
        end()
    }
}

@Composable
private fun Ok() = Icon(Icons.Outlined.CheckCircle, null, tint = Od.Green, modifier = Modifier.size(26.dp))

@Composable
private fun Toggle(on: Boolean, onClick: () -> Unit) = Switch(
    checked = on, onCheckedChange = { onClick() },
    colors = SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = Od.Accent, checkedBorderColor = Od.Accent,
        uncheckedThumbColor = Od.Dim, uncheckedTrackColor = Od.CardHi, uncheckedBorderColor = Od.LineHi,
    ),
)

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Od.CardHi).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            Box(
                Modifier.clip(CircleShape).background(if (i == selected) Od.Accent else Color.Transparent)
                    .clickable { onSelect(i) }.padding(horizontal = 18.dp, vertical = 8.dp),
            ) { T(o, 14.sp, if (i == selected) Color.White else Od.Dim, FontWeight.SemiBold) }
        }
    }
}

/** Choosing which app a shortcut opens. */
@Composable
fun AppPicker(t: BydTarget, apps: List<AppEntry>, onPick: (AppEntry?) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Panel(Modifier.width(560.dp).heightIn(max = 620.dp), color = Od.CardHi, pad = 0.dp) {
            Column {
                Column(Modifier.padding(26.dp)) {
                    T("${t.title} opens…", 24.sp, weight = FontWeight.Medium)
                    T("Pick the car's app for this button", 15.sp, Od.Dim)
                }
                LazyColumn {
                    item {
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(null) }.padding(horizontal = 26.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.AutoAwesome, null, tint = Od.Accent)
                            }
                            Spacer(Modifier.width(16.dp))
                            T("Automatic", 17.sp)
                        }
                    }
                    items(apps, key = { it.key }) { app ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(app) }.padding(horizontal = 26.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(app.icon, null, Modifier.size(44.dp))
                            Spacer(Modifier.width(16.dp))
                            Column {
                                T(app.label, 17.sp)
                                T(app.packageName, 12.sp, Od.Faint)
                            }
                        }
                    }
                }
            }
        }
    }
}
