package io.github.opendrive.byd.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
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

/** Which settings page is open; kept while OpenDrive runs. */
object SettingsNav {
    var cat by mutableIntStateOf(0)
}

private data class Cat(val title: String, val sub: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val CATS = listOf(
    Cat("Look", "Style, colours, background", Icons.Outlined.Palette),
    Cat("Home & dock", "Dock, clock, cards, screensaver", Icons.Outlined.Dashboard),
    Cat("Screensaver", "Look, brightness, what it shows", Icons.Outlined.Bedtime),
    Cat("Doors & camera", "What opens when a door opens", Icons.Outlined.SensorDoor),
    Cat("Car", "Model, data and shortcuts", Icons.Outlined.DirectionsCar),
    Cat("Permissions", "Home button, start-up, access", Icons.Outlined.VerifiedUser),
    Cat("Update & about", "Version, update, reset", Icons.Outlined.SystemUpdate),
    Cat("Profiles", "Drivers and seat memory", Icons.Outlined.People),
)

/** The order the pages are listed in (Profiles first; the numbers stay the same for links). */
private val ORDER = listOf(7, 0, 1, 2, 3, 4, 5, 6)

/**
 * OpenDrive's settings: the list of pages on the left, the open page on the right,
 * one clear row per setting with room to breathe.
 */
@Composable
fun LauncherSettings(ui: Ui, a: Actions) {
    val cat = SettingsNav.cat.coerceIn(0, CATS.lastIndex)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Panel(Modifier.width(300.dp).fillMaxHeight(), pad = 10.dp) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ORDER.forEach { i -> val c = CATS[i]
                    val on = i == cat
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(Od.Radius - 8.dp))
                            .background(if (on) Od.AccentSoft else Color.Transparent)
                            .clickable { SettingsNav.cat = i }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(c.icon, null, tint = if (on) Od.Accent else Od.Dim, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            T(c.title, 17.sp, if (on) Od.Text else Od.Text, if (on) FontWeight.SemiBold else FontWeight.Medium)
                            T(c.sub, 13.sp, Od.Dim)
                        }
                        if (i == 5 && !(ui.setup.isHome && ui.setup.linked)) Box(Modifier.size(9.dp).clip(CircleShape).background(Od.Amber))
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            when (cat) {
                0 -> LookPage(ui, a)
                1 -> HomePage(ui, a)
                2 -> SaverPage(ui, a)
                3 -> DoorsPage(ui, a)
                4 -> CarPage(ui, a)
                5 -> PermissionsPage(ui, a)
                7 -> ProfilesPage(ui, a)
                else -> AboutPage(ui, a)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookPage(ui: Ui, a: Actions) {
    val s = ui.setup
    Section("Style") {
        Row_(Icons.Outlined.Style, "Style", when (s.style) { 2 -> "Clean: a side bar, large icons and one dashboard"; 1 -> "Simple: plain and flat, no shading or outlines"; else -> "Standard: soft shading and outlines" }) {
            Segmented(listOf("Standard", "Simple", "Clean"), s.style) { a.toggle("style_$it") }
        }
        Line()
        Row_(Icons.Outlined.Brightness6, "Day and night",
            when (s.themeMode) { 1 -> "Always light"; 2 -> "Always dark"; 3 -> "Follows the car's night mode"
                else -> "Follows the sun: light from sunrise, dark from sunset" }) {
            Segmented(listOf("Auto", "Light", "Dark", "Car"), s.themeMode) { a.toggle("theme_$it") }
        }
        Line()
        Row_(Icons.Outlined.Wallpaper, "Background",
            when (s.backdrop) { 1 -> "Plain colour"; 2 -> "Pure black at night, pure white by day"; 3 -> "Your wallpaper"; else -> "Soft gradient" }) {
            Segmented(listOf("Gradient", "Plain", "Black", "Picture"), s.backdrop) { a.toggle("backdrop_$it") }
        }
        Line()
        Row_(Icons.Outlined.Image, "Wallpaper", "Search the web for a picture and make it the background", onClick = { a.go(Page.WALLPAPER) }) {
            Pill("Choose") { a.go(Page.WALLPAPER) }
        }
    }
    // Clean has its own colours
    if (s.style != 2) Section("Theme") {
        Row_(Icons.Outlined.Palette, "Colour theme", Od.Palettes[s.palette.coerceIn(0, Od.Palettes.lastIndex)].name + ": the screen, cards and dock, by day and by night") {}
        Spacer(Modifier.height(16.dp))
        FlowRow(Modifier.padding(start = 62.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Od.Palettes.forEachIndexed { i, p ->
                val on = i == s.palette
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).clickable { a.toggle("palette_$i") }
                        .border(if (on) 3.dp else 1.dp, if (on) Od.Accent else Od.Line, RoundedCornerShape(18.dp)).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // a tiny preview: night on the left, day on the right
                    Row(Modifier.size(112.dp, 56.dp).clip(RoundedCornerShape(12.dp))) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(Brush.verticalGradient(p.nGlow.map { Color(it) })), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(34.dp, 22.dp).clip(RoundedCornerShape(6.dp)).background(Color(p.nCard)))
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().background(Brush.verticalGradient(p.dGlow.map { Color(it) })), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(34.dp, 22.dp).clip(RoundedCornerShape(6.dp)).background(Color(p.dCard)).border(1.dp, Color(0x220F172A), RoundedCornerShape(6.dp)))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    T(p.name, 14.sp, if (on) Od.Accent else Od.Text, if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
    Section("Colour") {
        Row_(Icons.Outlined.Palette, "Accent colour", Od.Accents[s.accent.coerceIn(0, Od.Accents.lastIndex)].first + ": buttons, highlights and the dock") {}
        Spacer(Modifier.height(16.dp))
        FlowRow(Modifier.padding(start = 62.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Od.Accents.forEachIndexed { i, (name, c) ->
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(c)
                        .then(if (i == s.accent) Modifier.border(3.dp, Od.Text, CircleShape) else Modifier)
                        .clickable { a.setAccent(i) }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) { if (i == s.accent) Icon(Icons.Outlined.Check, name, tint = Od.OnAccent, modifier = Modifier.size(24.dp)) }
            }
        }
    }
    Section("Size") {
        Row_(Icons.Outlined.ZoomIn, "Screen size",
            "Everything smaller or larger: ${Od.Sizes[s.size.coerceIn(0, Od.Sizes.lastIndex)].first}") {
            Segmented(listOf("XS", "S", "M", "L", "XL"), s.size) { a.toggle("size_$it") }
        }
    }
}

@Composable
private fun HomePage(ui: Ui, a: Actions) {
    val s = ui.setup
    if (s.style == 2) {
        CleanHomePage(ui, a)
        return
    }
    Section("Dock") {
        Row_(Icons.Outlined.ViewDay, "Position", "Along the bottom (where the car's buttons were) or down the left side") {
            Segmented(listOf("Bottom", "Side"), if (s.menuBottom) 0 else 1) { a.toggle(if (it == 0) "menu_bottom" else "menu_side") }
        }
        Line()
        Row_(Icons.Outlined.CropFree, "Shape", if (s.dockStyle == 1) "Floating: rounded, with space around it" else "A bar along the edge of the screen") {
            Segmented(listOf("Floating", "Bar"), if (s.dockStyle == 1) 0 else 1) { a.toggle(if (it == 0) "dock_style_1" else "dock_style_0") }
        }
        Line()
        Row_(Icons.Outlined.Opacity, "Background", "What is behind the icons") {
            Segmented(listOf("Solid", "See-through", "Colour"), s.dockBg) { a.toggle("dock_bg_$it") }
        }
        Line()
        Row_(Icons.Outlined.Apps, "Icon size", "How large the apps in the dock are") {
            Segmented(listOf("Small", "Medium", "Large"), s.dockSize) { a.toggle("dock_$it") }
        }
        Line()
        Row_(Icons.AutoMirrored.Outlined.Label, "Names under icons", "Show each app's name under its icon in the dock", onClick = { a.toggle("dock_labels") }) {
            Toggle(s.dockLabels) { a.toggle("dock_labels") }
        }
        Line()
        Row_(Icons.Outlined.AcUnit, "Climate", "The temperature, with arrows to change it", onClick = { a.toggle("dock_climate") }) {
            Toggle(s.dockClimate) { a.toggle("dock_climate") }
        }
        Line()
        Row_(Icons.Outlined.Schedule, "Clock", "The time on the right of the dock", onClick = { a.toggle("dock_clock") }) {
            Toggle(s.dockClock) { a.toggle("dock_clock") }
        }
        Line()
        Row_(Icons.Outlined.Tune, "Settings button", "OpenDrive's settings (also in Apps)", onClick = { a.toggle("dock_settings") }) {
            Toggle(s.dockSettings) { a.toggle("dock_settings") }
        }
        Line()
        Row_(Icons.Outlined.PushPin, "Apps in the dock",
            "Any app or any of the car's windows. Hold an icon in the dock to move it left or right, or remove it") {
            Pill("Add", false) { a.addToDock() }
        }
    }
    Section("Top of the screen") {
        Row_(Icons.Outlined.Schedule, "24-hour clock", if (s.clock24) "13:45" else "1:45", onClick = { a.toggle("clock24") }) {
            Toggle(s.clock24) { a.toggle("clock24") }
        }
        Line()
        Row_(Icons.Outlined.DirectionsCar, "Driving view", "While driving: a big map, your speed and the music, nothing else", onClick = { a.toggle("drive_view") }) {
            Toggle(s.driveView) { a.toggle("drive_view") }
        }
        Line()
        Row_(Icons.Outlined.WbSunny, "Greeting", "\"Good morning\" and the date on the home screen", onClick = { a.toggle("greeting") }) {
            Toggle(s.greeting) { a.toggle("greeting") }
        }
        Line()
        Row_(Icons.Outlined.Fullscreen, "Hide the car's bars on home",
            "The car's clock and its buttons are hidden on this home and come back inside apps",
            onClick = { a.toggle("hide_car_bars") }) {
            Toggle(s.hideCarBars) { a.toggle("hide_car_bars") }
        }
    }
    Section("Home screen") {
        Row_(Icons.Outlined.MusicNote, "Now playing card", "What is playing, with play, pause and skip", onClick = { a.toggle("show_media") }) {
            Toggle(ui.board.any { it.kind == "media" }) { a.toggle("show_media") }
        }
        Line()
        // messages need notification access, which the car may not have given
        if (s.notifications) Row_(Icons.Outlined.ChatBubbleOutline, "Messages card", "Messages from the phone connected to the car", onClick = { a.toggle("show_messages") }) {
            Toggle(ui.board.any { it.kind == "messages" }) { a.toggle("show_messages") }
        }
        Line()
        Row_(Icons.Outlined.GridView, "Arrange the home screen",
            "Press and hold the home screen to move, resize, add widgets or remove pieces") {
            Pill("Reset", false) { a.boardReset() }
        }
    }
}

/** The home settings that mean something in the Clean look. */
@Composable
private fun CleanHomePage(ui: Ui, a: Actions) {
    val s = ui.setup
    Section("Side bar") {
        Row_(Icons.Outlined.PushPin, "Apps in the side bar", "Hold an icon in the side bar to move it or take it out") {
            Pill("Add", false) { a.addToDock() }
        }
        Line()
        Row_(Icons.Outlined.Schedule, "24-hour clock", if (s.clock24) "13:45" else "1:45", onClick = { a.toggle("clock24") }) {
            Toggle(s.clock24) { a.toggle("clock24") }
        }
    }
    Section("Dashboard") {
        Row_(Icons.Outlined.DirectionsCar, "Show when driving", "The map, music and speed come up when you drive off", onClick = { a.toggle("drive_view") }) {
            Toggle(s.driveView) { a.toggle("drive_view") }
        }
        Line()
        Row_(Icons.Outlined.AcUnit, "Climate", "The temperature, with buttons to change it", onClick = { a.toggle("dock_climate") }) {
            Toggle(s.dockClimate) { a.toggle("dock_climate") }
        }
    }
    Section("Screen") {
        Row_(Icons.Outlined.Fullscreen, "Hide the car's bars on home",
            "The car's clock and its buttons are hidden on this home and come back inside apps",
            onClick = { a.toggle("hide_car_bars") }) {
            Toggle(s.hideCarBars) { a.toggle("hide_car_bars") }
        }
    }
}

@Composable
private fun SaverPage(ui: Ui, a: Actions) {
    val s = ui.setup
    Section("When") {
        Row_(Icons.Outlined.Bedtime, "Start after",
            if (s.saverMin == 0) "Off" else "${s.saverMin} min without a touch. Tap to wake, hold to come here") {
            val opts = listOf(0, 2, 5, 10, 15, 30)
            Segmented(listOf("Off", "2 min", "5", "10", "15", "30"), opts.indexOf(s.saverMin).coerceAtLeast(0)) { a.toggle("saver_${opts[it]}") }
        }
        Line()
        Row_(Icons.Outlined.DirectionsCar, "Only when parked", "Never over the map while driving or reversing", onClick = { a.toggle("saver_parked") }) {
            Toggle(s.saverParked) { a.toggle("saver_parked") }
        }
        Line()
        Row_(Icons.Outlined.PlayCircleOutline, "Preview", "See it now. Tap anywhere to come back") {
            Pill("Preview") { a.toggle("saver_preview") }
        }
    }
    Section("Look") {
        Row_(Icons.Outlined.Watch, "Style",
            when (s.saverStyle) {
                1 -> "Split: the time on the left, weather and car on the right"
                2 -> "Analog: a clock face with hands"
                3 -> "Minimal: a small clock on pure black"
                else -> "Clock: a large clock with the weather and the car underneath"
            }) {
            Segmented(SAVER_STYLES, s.saverStyle) { a.toggle("saver_style_$it") }
        }
        Line()
        Row_(Icons.Outlined.Brightness4, "Brightness", "How bright the screensaver is") {
            Segmented(listOf("Dim", "Normal", "Bright"), s.saverDim) { a.toggle("saver_dim_$it") }
        }
        Line()
        Row_(Icons.Outlined.AutoAwesome, "Colour glow", "A slow, soft light in your accent colour behind the clock", onClick = { a.toggle("saver_glow") }) {
            Toggle(s.saverGlow) { a.toggle("saver_glow") }
        }
    }
    Section("What it shows") {
        Row_(Icons.Outlined.WbSunny, "Weather", "Temperature and sky where you are", onClick = { a.toggle("saver_weather") }) {
            Toggle(s.saverWeather) { a.toggle("saver_weather") }
        }
        Line()
        Row_(Icons.Outlined.BatteryChargingFull, "Battery and fuel", "Charge, fuel and range", onClick = { a.toggle("saver_car") }) {
            Toggle(s.saverCar) { a.toggle("saver_car") }
        }
        Line()
        Row_(Icons.Outlined.MusicNote, "Now playing", "The song that is playing", onClick = { a.toggle("saver_media") }) {
            Toggle(s.saverMedia) { a.toggle("saver_media") }
        }
    }
}

@Composable
private fun DoorsPage(ui: Ui, a: Actions) {
    val s = ui.setup
    Section("When a door opens") {
        Row_(Icons.Outlined.SensorDoor, "When a door opens",
            when (s.doorMode) {
                0 -> "Nothing happens"
                1 -> "OpenDrive shows which doors are open"
                else -> "The car's 360 camera opens and shows the open doors, then closes 4 seconds after they are all shut. Only while parked, never while driving or reversing"
            }) {
            Segmented(listOf("Off", "Picture", "Camera"), s.doorMode) { a.toggle("door_$it") }
        }
        if (s.doorMode == 2) {
            Line()
            Row_(Icons.Outlined.Videocam, "The car's 360 camera",
                s.cameraApp?.let { "Found: $it. Tap to choose another app" } ?: "Not found on this car: OpenDrive shows its door picture instead. Tap to choose the camera app",
                ok = s.cameraApp != null, onClick = { a.pickTarget(BydTarget.CAMERA) }) {
                Pill("Try it", false) { a.toggle("door_camera_test") }
            }
        }
    }
    Section("Windows") {
        Row_(Icons.Outlined.Window, "Open window reminder",
            "When you park (into P) with a window or the sunroof open, a card shows on top of any app with a Close all button") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Try it", false) { a.toggle("window_reminder_test") }
                Spacer(Modifier.width(10.dp))
                Toggle(s.windowReminder) { a.toggle("window_reminder") }
            }
        }
    }
    Section("Doors now") {
        val names = mapOf(
            Ctl.DOOR_FL to "front left door", Ctl.DOOR_FR to "front right door",
            Ctl.DOOR_RL to "rear left door", Ctl.DOOR_RR to "rear right door",
            Ctl.TRUNK to "boot", Ctl.HOOD to "bonnet",
        )
        val known = Ctl.openings.filter { it in ui.car.values }
        val open = known.filter { (ui.car[it] ?: 0) > 0 }
        Row_(Icons.Outlined.DirectionsCar, "Reported by the car",
            when {
                known.isEmpty() -> "The car is not reporting its doors yet (Car data in Permissions)"
                open.isEmpty() -> "All closed (${known.size} of 6 reported by the car)"
                else -> "Open: " + open.joinToString(", ") { names[it].orEmpty() }
            },
            ok = if (known.isEmpty()) false else null) {}
        Line()
        val art = ui.doorArt
        Row_(Icons.Outlined.Image, "Door picture",
            when {
                art == null -> "Looking in the car's BYD apps…"
                art.found -> "Uses the car's own BYD pictures (${art.parts.size} door pictures)"
                else -> "Lists what is open (no BYD pictures on this device)"
            }) { Pill("Show", false) { a.testDoors() } }
    }
}

@Composable
private fun CarPage(ui: Ui, a: Actions) {
    Section("This car") {
        val info = ui.carInfo
        Row_(Icons.Outlined.DirectionsCar, info?.model ?: "Reading the car…",
            info?.let { "Software ${it.software} · Android ${it.android}" } ?: "") {}
        Line()
        val found = Ctl.entries.filter { it in ui.car.values || it in ui.car.writable }
        Row_(Icons.AutoMirrored.Outlined.FactCheck, "Features found",
            if (found.isEmpty()) "The car's vehicle service has not answered yet"
            else "${found.size} found. OpenDrive shows only what the car has") {}
        Line()
        Row_(Icons.Outlined.Sensors, "Data",
            when (ui.car.source) {
                VehicleState.Source.BYD -> "Live from the car"
                VehicleState.Source.DEMO -> "Demo values (the car's data is not available)"
                VehicleState.Source.NONE -> "No data"
            }) {
            Segmented(listOf("Auto", "Car", "Demo"), ui.dataMode.ordinal) { a.dataMode(Prefs.DataMode.entries[it]) }
        }
    }
    Section("Shortcuts") {
        T("What each of the car's buttons opens. Tap one to choose another app", 14.sp, Od.Dim, lines = 2, modifier = Modifier.padding(bottom = 6.dp))
        BydTarget.entries.forEachIndexed { i, t ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Od.Line))
            val opens = ui.targets[t]
            Row(
                Modifier.fillMaxWidth().clickable { a.pickTarget(t) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(bydIcon(t), null, tint = Od.Dim, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(18.dp))
                T(t.title, 16.sp, modifier = Modifier.width(180.dp))
                T(opens ?: "Not found. Tap to choose", 15.sp, if (opens != null) Od.Dim else Od.Amber, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ChevronRight, null, tint = Od.Faint)
            }
        }
    }
}

@Composable
private fun PermissionsPage(ui: Ui, a: Actions) {
    val s = ui.setup
    Section("Everything at once") {
        Row_(Icons.Outlined.VerifiedUser, "All permissions",
            "Every permission with a tick or a cross, and Allow everything in one tap") {
            Pill("Open") { a.permissions() }
        }
    }
    Section("Home") {
        // OpenDrive is the car's Home: it opens when the car starts by itself, nothing to allow
        Row_(Icons.Outlined.PowerSettingsNew, "Open when the car starts",
            if (s.isHome) "OpenDrive is the car's Home, so it opens by itself when the car starts"
            else if (s.startAllowed) "OpenDrive replaces the car's own home when the car starts"
            else "Needs one permission: tap Allow", ok = if (s.autostart && !s.startAllowed && !s.isHome) false else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.autostart && !s.startAllowed && !s.isHome) { Pill("Allow") { a.fix("start") }; Spacer(Modifier.width(10.dp)) }
                Toggle(s.autostart) { a.toggle("autostart") }
            }
        }
        Line()
        Row_(Icons.Outlined.SwapHoriz, "Keep OpenDrive in front",
            "When the car's own home screen appears by itself, OpenDrive takes its place (BYD Home in Apps still opens it)") {
            Toggle(s.replaceHome) { a.toggle("replace_home") }
        }
        Line()
        Row_(Icons.Outlined.RadioButtonChecked, "Floating Home button",
            if (s.overlay) "A round button over the car's apps that brings you back here. Hidden in reverse"
            else "Needs permission to appear over other apps",
            ok = if (s.overlay) null else false) {
            if (s.overlay) Toggle(s.floating) { a.toggle("floating") } else Pill("Allow") { a.fix("overlay") }
        }
    }
}

@Composable
private fun AboutPage(ui: Ui, a: Actions) {
    val s = ui.setup
    Section("Update") {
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
    Section("Start again") {
        // two taps, so it never happens by accident
        var armed by remember { mutableStateOf(false) }
        LaunchedEffect(armed) { if (armed) { kotlinx.coroutines.delay(5000); armed = false } }
        Row_(Icons.Outlined.RestartAlt, "Reset OpenDrive",
            if (armed) "Tap again to erase everything and start OpenDrive as if it were just installed"
            else "Erases every setting, shortcut, home tile and trip. OpenDrive then opens like the first time") {
            Pill(if (armed) "Tap again to reset" else "Reset", armed) { if (armed) a.resetAll() else armed = true }
        }
    }
    Section("About") {
        Row_(Icons.Outlined.Info, "OpenDrive ${s.version}",
            "Open-source launcher for BYD DiLink head units. Not made by or affiliated with BYD. " +
                "Settings, camera, climate and phone are the car's own software.") {}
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
private fun Line() = Box(Modifier.padding(start = 62.dp, top = 16.dp, bottom = 16.dp).fillMaxWidth().height(1.dp).background(if (Od.simple) Od.CardHi else Od.Line))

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
internal fun Toggle(on: Boolean, onClick: () -> Unit) = Switch(
    checked = on, onCheckedChange = { onClick() },
    colors = SwitchDefaults.colors(
        checkedThumbColor = Od.OnAccent, checkedTrackColor = Od.Accent, checkedBorderColor = Od.Accent,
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

