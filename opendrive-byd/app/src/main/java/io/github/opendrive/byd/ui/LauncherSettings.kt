package io.github.opendrive.byd.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.opendrive.byd.Prefs
import io.github.opendrive.byd.Updater
import io.github.opendrive.byd.byd.BydTarget
import io.github.opendrive.byd.vehicle.Ctl
import io.github.opendrive.byd.vehicle.VehicleState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LauncherSettings(ui: Ui, a: Actions) {
    val s = ui.setup
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item {
                Section("This car") {
                    val info = ui.carInfo
                    Row_(Icons.Outlined.DirectionsCar, info?.model ?: "Reading the car…",
                        info?.let { "Software ${it.software} · ${it.android}" } ?: "") {}
                    Line()
                    // what the car's own vehicle service answers: OpenDrive shows only these
                    val found = Ctl.entries.filter { it in ui.car.values || it in ui.car.writable }
                    Row_(Icons.Outlined.FactCheck, "Features found on this car",
                        if (found.isEmpty()) "The car's vehicle service has not answered yet"
                        else "${found.size} found. OpenDrive shows only what the car has") {}
                    if (found.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        T(found.joinToString(", ") { it.name.lowercase().replace('_', ' ').replaceFirstChar(Char::uppercase) },
                            13.sp, Od.Dim, lines = 8, modifier = Modifier.padding(start = 62.dp))
                    }
                    if (info != null && info.details.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        T(info.details.joinToString("  ·  ") { "${it.first} = ${it.second}" }, 12.sp, Od.Faint, lines = 4, modifier = Modifier.padding(start = 62.dp))
                    }
                }
            }
            item {
                Section("Customize") {
                    Row_(Icons.Outlined.Palette, "Accent colour", Od.Accents[s.accent.coerceIn(0, Od.Accents.lastIndex)].first) {}
                    Spacer(Modifier.height(14.dp))
                    // wraps onto a second line when there is no room
                    FlowRow(Modifier.padding(start = 62.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Od.Accents.forEachIndexed { i, (name, c) ->
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(c)
                                    .then(if (i == s.accent) Modifier.border(3.dp, Od.Text, CircleShape) else Modifier)
                                    .clickable { a.setAccent(i) }
                                    .semantics { contentDescription = name },
                                contentAlignment = Alignment.Center,
                            ) { if (i == s.accent) Icon(Icons.Outlined.Check, name, tint = Od.Bg0, modifier = Modifier.size(22.dp)) }
                        }
                    }
                    Line()
                    Row_(Icons.Outlined.ZoomIn, "Screen size",
                        "Make everything smaller or larger: ${Od.Sizes[s.size.coerceIn(0, Od.Sizes.lastIndex)].first}") {
                        Segmented(listOf("XS", "S", "M", "L", "XL"), s.size) { a.toggle("size_$it") }
                    }
                    Line()
                    Row_(Icons.Outlined.Brightness6, "Day and night",
                        when (s.themeMode) { 1 -> "Always light"; 2 -> "Always dark"; else -> "Follows the car: light by day, dark at night" }) {
                        Segmented(listOf("Auto", "Light", "Dark"), s.themeMode) { a.toggle("theme_$it") }
                    }
                    Line()
                    Row_(Icons.Outlined.Style, "Style", if (s.style == 1) "Simple: plain and flat, no shading or outlines" else "Standard: soft shading and outlines") {
                        Segmented(listOf("Standard", "Simple"), s.style) { a.toggle("style_$it") }
                    }
                    Line()
                    Row_(Icons.Outlined.ViewDay, "Menu bar", "Home, Apps, your pins and Settings: along the bottom or down the side") {
                        Segmented(listOf("Bottom", "Side"), if (s.menuBottom) 0 else 1) { a.toggle(if (it == 0) "menu_bottom" else "menu_side") }
                    }
                    Line()
                    Row_(Icons.Outlined.Fullscreen, "Hide the car's bars on home",
                        "The car's clock along the top and its buttons along the bottom are hidden on this home and come back inside apps",
                        onClick = { a.toggle("hide_car_bars") }) {
                        Toggle(s.hideCarBars) { a.toggle("hide_car_bars") }
                    }
                    Line()
                    Row_(Icons.Outlined.Bedtime, "Screensaver",
                        if (s.saverMin == 0) "Off" else "A dim clock after ${s.saverMin} min without a touch. Tap to wake. Never while reversing") {
                        val opts = listOf(0, 1, 2, 5, 10)
                        Segmented(listOf("Off", "1", "2", "5", "10"), opts.indexOf(s.saverMin).coerceAtLeast(0)) { a.toggle("saver_${opts[it]}") }
                    }
                    Line()
                    Row_(Icons.Outlined.AcUnit, "Climate bar", "Temperature, fan and A/C along the bottom of the screen",
                        onClick = { a.toggle("show_climate") }) {
                        Toggle(s.showClimate) { a.toggle("show_climate") }
                    }
                    Line()
                    Row_(Icons.Outlined.MusicNote, "Now playing card", "Hide both cards to get twelve home tiles", onClick = { a.toggle("show_media") }) {
                        Toggle(s.showMedia) { a.toggle("show_media") }
                    }
                    Line()
                    Row_(Icons.Outlined.ChatBubbleOutline, "Messages card", "Messages from the phone connected to the car", onClick = { a.toggle("show_messages") }) {
                        Toggle(s.showMessages) { a.toggle("show_messages") }
                    }
                    Line()
                    Row_(Icons.Outlined.GridView, "Home tiles",
                        "Press and hold any tile on the home screen to pin something else: one of the car's windows or any app") {
                        Pill("Reset", false) { a.toggle("reset_tiles") }
                    }
                    Line()
                    Row_(Icons.Outlined.PushPin, "Side bar",
                        "Press and hold an empty part of the menu bar to pin anything (it goes right beside Settings). Press and hold a pin to remove it") {
                        Pill("Add", false) { a.addToDock() }
                    }
                }
            }
            item {
                Section("Home screen") {
                    Row_(Icons.Outlined.VerifiedUser, "Permissions",
                        "Everything OpenDrive is allowed to do, and Allow everything in one tap") {
                        Pill("Open") { a.permissions() }
                    }
                    Line()
                    Row_(Icons.Outlined.Home, "Home button opens OpenDrive",
                        if (s.isHome) "OpenDrive is the car's Home" else "Tap Allow. When the car asks \"Allow USB debugging?\", tick Always allow and tap Allow",
                        ok = s.isHome) {
                        if (s.isHome) Ok() else Pill("Allow") { a.fix("home") }
                    }
                    // only where the accessibility switch could be turned on (BYD blocks that page)
                    if (s.guard) {
                        Line()
                        Row_(Icons.Outlined.SwapHoriz, "Replace the stock BYD home",
                            "When the BYD home screen appears, OpenDrive opens instead", ok = true) {
                            Toggle(s.replaceHome) { a.toggle("replace_home") }
                        }
                    }
                    Line()
                    Row_(Icons.Outlined.PowerSettingsNew, "Open when the car starts",
                        if (s.startAllowed) "Allowed. OpenDrive replaces the car's own home when the car starts"
                        else "Needs one permission: tap Allow, then tap Allow when the car asks") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (s.autostart && !s.startAllowed) { Pill("Allow") { a.fix("start") }; Spacer(Modifier.width(10.dp)) }
                            Toggle(s.autostart) { a.toggle("autostart") }
                        }
                    }
                    Line()
                    Row_(Icons.Outlined.RadioButtonChecked, "Floating Home button",
                        if (s.overlay) "A round button over the car's apps that brings you back here. Hidden in reverse"
                        else "Needs permission to appear over other apps",
                        ok = s.overlay) {
                        if (s.overlay) Toggle(s.floating) { a.toggle("floating") } else Pill("Allow") { a.fix("overlay") }
                    }
                    Line()
                    Row_(Icons.Outlined.MusicNote, "Music",
                        "The music card connects to the car's music app by itself; no permission needed") { Ok() }
                }
            }
            item {
                Section("Door alert") {
                    Row_(Icons.Outlined.SensorDoor, "Show when a door opens",
                        "Doors, boot and bonnet, while parked. Uses the car's own BYD pictures") {
                        Toggle(s.doorAlert) { a.toggle("door_alert") }
                    }
                    Line()
                    // what the car reports right now: open a door and this line changes
                    val names = mapOf(
                        Ctl.DOOR_FL to "front left door", Ctl.DOOR_FR to "front right door",
                        Ctl.DOOR_RL to "rear left door", Ctl.DOOR_RR to "rear right door",
                        Ctl.TRUNK to "boot", Ctl.HOOD to "bonnet",
                    )
                    val known = Ctl.openings.filter { it in ui.car.values }
                    val open = known.filter { (ui.car[it] ?: 0) > 0 }
                    Row_(Icons.Outlined.DirectionsCar, "Now",
                        when {
                            known.isEmpty() -> "The car is not reporting its doors"
                            open.isEmpty() -> "All closed (${known.size} of 6 reported by the car)"
                            else -> "Open: " + open.joinToString(", ") { names[it].orEmpty() }
                        },
                        ok = if (known.isEmpty()) false else null) {}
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
                Section("Updates") {
                    val u = ui.update
                    Row_(Icons.Outlined.SystemUpdate, "OpenDrive updates",
                        when (u) {
                            is Updater.State.Available -> "Version 1.0.${u.version} is ready. Tap Update: OpenDrive installs it and opens again by itself"
                            Updater.State.Checking -> "Looking for a newer version…"
                            is Updater.State.Downloading -> if (u.pct >= 0) "Downloading… ${u.pct}%" else "Downloading…"
                            Updater.State.Installing -> "Installing. OpenDrive closes and opens again by itself in a few seconds"
                            Updater.State.Opened -> "Tap the finished download in Chrome to install it"
                            is Updater.State.UpToDate -> "Version ${s.version}. You have the newest version"
                            else -> "Version ${s.version}. Tap Update: OpenDrive downloads and installs the newest version by itself"
                        },
                        ok = if (u is Updater.State.Available) false else null) {
                        Pill("Update") { a.update() }
                    }
                }
            }
            item {
                Section("Start again") {
                    // two taps, so it never happens by accident
                    var armed by remember { mutableStateOf(false) }
                    LaunchedEffect(armed) { if (armed) { kotlinx.coroutines.delay(5000); armed = false } }
                    Row_(Icons.Outlined.RestartAlt, "Reset OpenDrive",
                        if (armed) "Tap again to erase everything and start OpenDrive as if it were just installed"
                        else "Erases every setting, shortcut, home tile and trip, and takes back OpenDrive's permissions. " +
                            "OpenDrive then opens like the first time. The Home button choice stays with OpenDrive Home") {
                        Pill(if (armed) "Tap again to reset" else "Reset", armed) { if (armed) a.resetAll() else armed = true }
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
        Panel(Modifier.fillMaxWidth(.36f).fillMaxHeight(), pad = 0.dp) {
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
    onClick: (() -> Unit)? = null,
    end: @Composable () -> Unit,
) {
    // narrow (large screen size): the control goes under the text instead of squeezing it
    BoxWithConstraints(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        val narrow = maxWidth < 560.dp
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Od.CardHi), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (ok == false) Od.Amber else Od.Text, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    T(title, 17.sp, weight = FontWeight.Medium, lines = 2)
                    T(sub, 14.sp, Od.Dim, lines = 3)
                }
                if (!narrow) { Spacer(Modifier.width(16.dp)); end() }
            }
            if (narrow) Box(Modifier.padding(start = 62.dp, top = 10.dp)) { end() }
        }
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
            ) { T(o, 14.sp, if (i == selected) Od.OnAccent else Od.Dim, FontWeight.SemiBold) }
        }
    }
}

