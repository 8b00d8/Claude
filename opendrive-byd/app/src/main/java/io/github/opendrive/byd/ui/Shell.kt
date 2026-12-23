package io.github.opendrive.byd.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.apps.AppEntry
import io.github.opendrive.byd.byd.BydTarget
import io.github.opendrive.byd.byd.DoorArt
import io.github.opendrive.byd.media.NowPlaying
import io.github.opendrive.byd.phone.Notice
import io.github.opendrive.byd.vehicle.Ctl
import io.github.opendrive.byd.vehicle.VehicleState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Page { HOME, APPS, LAUNCHER, CAR, WALLPAPER, ENERGY, TRIPS, AWARDS, ROUTINES }

/** The car's pages, shown as tabs at the top. */
val CAR_PAGES = listOf(Page.CAR to "Drive", Page.ENERGY to "Energy", Page.TRIPS to "Trips", Page.AWARDS to "Achievements", Page.ROUTINES to "Routines")

/** What the screens can ask the activity to do. */
interface Actions {
    fun go(page: Page)
    /** The home page now on screen (pieces are added there). */
    fun homePage(p: Int) {}
    fun moveInDock(key: String, dir: Int) {}
    fun addAppToHome(app: io.github.opendrive.byd.apps.AppEntry) {}
    fun appInfo(app: io.github.opendrive.byd.apps.AppEntry) {}
    /** Moves a piece to the page before (-1) or after (+1) its own. */
    fun boardMovePage(id: Int, dir: Int) {}
    /** Opens the car's own window (BYD settings, Wi-Fi, climate, camera...). */
    fun byd(t: BydTarget)
    fun launch(app: AppEntry)
    fun togglePin(app: AppEntry)
    /** "overlay", "notifications", "accessibility", "home". */
    fun fix(what: String)
    fun toggle(what: String)
    fun pickTarget(t: BydTarget)
    fun testDoors()
    fun dismissDoors()
    fun playPause()
    fun next()
    fun previous()
    fun openMedia(pkg: String?)
    fun dataMode(mode: io.github.opendrive.byd.Prefs.DataMode)
    /** Opens a pinned item: the car's window or the app. */
    fun open(p: Pin)
    /** Choose what home tile [index] opens. */
    fun editTile(index: Int)
    /** Pin something new to the side bar. */
    fun addToDock()
    fun removeFromDock(key: String)
    /** Pins (or unpins) a car window "byd:NAME" or an app to the side bar. */
    fun pinKey(key: String)
    fun setAccent(index: Int)
    /** Checks GitHub for a newer OpenDrive, or installs the one found. */
    fun update()
    fun finishSetup()
    /** The permissions screen (shown on its own at start whenever something is missing). */
    fun permissions()
    /** Wipes OpenDrive back to a fresh install: settings, shortcuts, trips and its permissions. */
    fun resetAll()
    /** Home board: start or stop arranging; move or resize, remove, add, or go back to the first layout. */
    fun boardEdit(on: Boolean)
    fun boardUpdate(item: BoardItem)
    fun boardRemove(id: Int)
    fun boardAdd()
    /** Opens Google Maps: the route being driven, or a search such as "Home" or "charging station". */
    fun maps(search: String?) {}
    fun boardReset()
    /** Makes [p] the wallpaper (downloaded from the web), or removes the wallpaper (null). */
    fun wallpaper(p: io.github.opendrive.byd.wallpaper.WebPicture?)
    /** Climate bar: "temp_d+", "fan-", "ac", "auto", "recirc", "power", "defrost_front", "defrost_rear", "open"... */
    fun climate(op: String)
    /** A window: [index] 0 front left .. 3 rear right, null all; [cmd] a [io.github.opendrive.byd.vehicle.WindowCmd]. */
    fun window(index: Int?, cmd: Int) {}
    /** A comfort or body control (seats, wheel heat, sunroof, blind, mirrors). */
    fun carSet(ctl: io.github.opendrive.byd.vehicle.Ctl, value: Int) {}
    /** Stops the sunroof or blind where it is. */
    fun roofStop(ctl: io.github.opendrive.byd.vehicle.Ctl) {}
    /** Leaving the car: windows and sunroof closed, mirrors folded (whatever this car has). */
    fun leaveCar() {}
    fun profilePick(id: String) {}
    fun profileAdd(name: String) {}
    fun profileRename(id: String, name: String) {}
    fun profileDelete(id: String) {}
    fun seatSave() {}
    fun seatMove() {}
    fun seatStop() {}
}

/** Everything a screen shows. */
data class Ui(
    val car: VehicleState,
    val media: NowPlaying,
    val apps: List<AppEntry>,
    val dock: List<Pin>,
    /** Home tiles in order; null = empty slot. */
    val tiles: List<Pin?>,
    val pinned: List<String>,
    val notices: List<Notice>,
    val phone: String?,
    val doorArt: DoorArt?,
    /** Openings to show in the door alert, or null when it is hidden. */
    val doors: Map<Ctl, Boolean>?,
    val setup: Setup,
    /** For each shortcut, the name of the app it opens on this car (null = nothing found). */
    val targets: Map<BydTarget, String?>,
    val dataMode: io.github.opendrive.byd.Prefs.DataMode,
    val update: io.github.opendrive.byd.Updater.State = io.github.opendrive.byd.Updater.State.Idle,
    val showSetup: Boolean = false,
    /** The car's model and software, read from the car itself. */
    val carInfo: io.github.opendrive.byd.car.CarInfo? = null,
    /** The home board: every piece and where it sits. */
    val board: List<BoardItem> = emptyList(),
    /** Apps opened lately, newest first. */
    val recentApps: List<String> = emptyList(),
    /** Google Maps' own live map widget for the map card, when Google Maps has one (0 = none). */
    val mapWidget: Int = 0,
    /** True while the home board is being arranged. */
    val editing: Boolean = false,
    /** Turn the home to this page (changes with [jumpNonce] each time). */
    val jumpPage: Int = 0,
    val jumpNonce: Int = 0,
    /** The screensaver is up. */
    val saver: Boolean = false,
    val net: Net = Net(),
    val weather: io.github.opendrive.byd.weather.Weather? = null,
    /** The chosen wallpaper picture, or null. */
    val wallpaper: androidx.compose.ui.graphics.ImageBitmap? = null,
    /** The light version of OpenDrive's own wallpaper, shown instead in the light theme (null: always [wallpaper]). */
    val wallpaperDay: androidx.compose.ui.graphics.ImageBitmap? = null,
    /** OpenDrive's own wallpaper choice: 0 not used, 1 follows the theme, 2 dusk, 3 day. */
    val builtinWp: Int = 0,
    /** The route being driven in Google Maps (or another navigation app), or null. */
    val nav: io.github.opendrive.byd.phone.Nav? = null,
)

data class Setup(
    /** This screen has no car connection: each step uses Android's own settings page instead. */
    val plain: Boolean = false,
    /** Android pages this car really has (BYD answers many with its own "not supported" screen). */
    val notifPage: Boolean = true,
    val overlayPage: Boolean = true,
    /** Android's "allow this widget" question exists on this car (BYD's often has none). */
    val widgetAsk: Boolean = true,
    val isHome: Boolean = false,
    val guard: Boolean = false,
    val overlay: Boolean = false,
    val notifications: Boolean = false,
    val replaceHome: Boolean = true,
    val autostart: Boolean = true,
    val floating: Boolean = true,
    val doorAlert: Boolean = true,
    val showMedia: Boolean = true,
    val showMessages: Boolean = true,
    val accent: Int = 0,
    val palette: Int = 0,
    /** Screen size, index into Od.Sizes. */
    val size: Int = 2,
    /** The OpenDrive Home add-on is installed. */
    val homeAddon: Boolean = false,
    /** The car allowed OpenDrive's connection (everything else is granted through it). */
    val linked: Boolean = false,
    val widgets: Boolean = false,
    /** Live data from the car (BYD's Advanced permissions on). */
    val carLive: Boolean = false,
    val themeMode: Int = 0,
    val showClimate: Boolean = true,
    val hideCarBars: Boolean = true,
    /** The car's bars really are hidden (OpenDrive may change the setting): use the whole screen. */
    val barsHidden: Boolean = false,
    val menuBottom: Boolean = true,
    /** 0 Standard, 1 Simple, 2 Clean. */
    val style: Int = 0,
    /** OpenDrive may see which app is in front, so it can replace the car's home when the car starts. */
    val startAllowed: Boolean = false,
    val saverMin: Int = 10,
    val saverParked: Boolean = true,
    val driveView: Boolean = true,
    val dockStyle: Int = 0,
    val dockBg: Int = 1,
    val dockClimate: Boolean = true,
    val dockClock: Boolean = false,
    val dockSettings: Boolean = true,
    val version: String = "",
    /** 0 nothing, 1 OpenDrive's door picture, 2 the car's 360 camera. */
    val doorMode: Int = 2,
    val windowReminder: Boolean = true,
    /** Driver profiles, and the one in use. */
    val profiles: List<io.github.opendrive.byd.Profiles.Profile> = emptyList(),
    val profile: String? = null,
    /** This car reports the seat position (seat memory can be saved). */
    val seatReadable: Boolean = false,
    /** The active profile has a seat position saved. */
    val seatSaved: Boolean = false,
    /** The seat is moving to the saved position now. */
    val seatMoving: Boolean = false,
    /** The last Move seat was accepted but the seat did not move on this car. */
    val seatNoMove: Boolean = false,
    val dockSize: Int = 1,
    val dockLabels: Boolean = false,
    val clock24: Boolean = true,
    val greeting: Boolean = true,
    val backdrop: Int = 0,
    val saverStyle: Int = 0,
    val saverWeather: Boolean = true,
    val saverCar: Boolean = true,
    val saverMedia: Boolean = true,
    val saverDim: Int = 1,
    val saverGlow: Boolean = true,
    /** The car's 360 camera app found on this car, or null. */
    val cameraApp: String? = null,
)

/** Wi-Fi (null off, 0 not connected, 1-4 bars) and the mobile signal (null no SIM, 0-4 bars). */
data class Net(val wifi: Int? = null, val cell: Int? = null)

@Composable
fun Root(page: Page, ui: Ui, banner: Notice?, a: Actions) {
    val wp = if (Od.light && ui.wallpaperDay != null) ui.wallpaperDay else ui.wallpaper
    val picture = wp != null && ui.setup.backdrop == 3
    // with a wallpaper the plain background is never seen: not drawn at all (one full-screen layer less)
    Box(Modifier.fillMaxSize().then(if (picture) Modifier else Modifier.background(Od.background))) {
        if (picture) {
            // the wallpaper with its veil in one drawing (the veil keeps cards and text easy to read;
            // the other pages veil it more): no second full-screen layer for the car's screen to blend
            val veil = if (page == Page.HOME) 0f else .3f
            val tint = if (Od.light) Color.White.copy(alpha = .35f + veil) else Color.Black.copy(alpha = .42f + veil)
            Image(wp!!, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint, androidx.compose.ui.graphics.BlendMode.SrcOver))
        }
        // with the car's bars hidden, Android still keeps their strips empty: use the whole screen instead
        // OpenDrive hides the screen's bars itself too (plain Android screens follow that); some screens
        // still report the hidden bars' space, which left the dock floating above the bottom edge
        val edges = if (ui.setup.barsHidden || ui.setup.hideCarBars) Modifier else Modifier.windowInsetsPadding(WindowInsets.systemBars)
        BoxWithConstraints(Modifier.fillMaxSize().then(edges)) {
        val short = maxHeight < 600.dp
        val content: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                if (Od.clean) CleanTitle(page, a) else TopBar(page, ui, a, if (short) 64.dp else 84.dp)
                Box(Modifier.weight(1f)) {
                    when (page) {
                        Page.HOME -> if (Od.clean) CleanHome(ui, a) else HomeScreen(ui, a)
                        Page.APPS -> if (Od.clean) CleanApps(ui, a) else AppsScreen(ui, a)
                        Page.LAUNCHER -> LauncherSettings(ui, a)
                        Page.CAR -> CarScreen(ui, a)
                        Page.WALLPAPER -> WallpaperScreen(ui, a)
                        Page.ENERGY -> EnergyScreen(ui)
                        Page.TRIPS -> TripsScreen(ui)
                        Page.AWARDS -> AwardsScreen()
                        Page.ROUTINES -> RoutinesScreen(ui)
                    }
                }
            }
        }
        if (Od.clean) Row(Modifier.fillMaxSize()) {
            CleanRail(page, ui, a)
            // the home runs to the edges; the other pages keep a margin
            content(Modifier.weight(1f).fillMaxHeight().then(if (page == Page.HOME) Modifier else Modifier.padding(start = 28.dp, end = 28.dp, bottom = 18.dp)))
        } else if (ui.setup.menuBottom) Column(Modifier.fillMaxSize()) {
            content(Modifier.weight(1f).fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = if (short) 10.dp else 16.dp))
            Dock(page, ui, a, short)
        } else Row(Modifier.fillMaxSize()) {
            Rail(page, ui.dock, a)
            content(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp, end = 28.dp, bottom = if (short) 12.dp else 24.dp))
        }
        }
        Banner(banner, Modifier.align(Alignment.TopCenter))
        // a routine about to run at the car's start: Cancel or Run now
        val routine by io.github.opendrive.byd.routine.Routines.pending.collectAsState()
        routine?.let { RoutineBanner(it, Modifier.align(Alignment.TopCenter)) }
        AnimatedVisibility(ui.showSetup, enter = fadeIn(), exit = fadeOut()) { SetupScreen(ui, a) }
        AnimatedVisibility(ui.saver && ui.doors == null, enter = fadeIn(tween(1200)), exit = fadeOut(tween(250))) {
            Box(Modifier.fillMaxSize()) {
                Screensaver(ui)
                T("Tap to wake  ·  hold to change the screensaver", 12.sp, Color.White.copy(alpha = .28f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            }
        }
        AnimatedVisibility(ui.doors != null, enter = fadeIn(), exit = fadeOut()) {
            DoorAlert(ui.doors ?: emptyMap(), ui.doorArt, a)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Rail(page: Page, dock: List<Pin>, a: Actions) {
    Column(
        Modifier.width(104.dp).fillMaxHeight().background(Od.DockBg).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailItem(Icons.Outlined.Home, "Home", page == Page.HOME) { a.go(Page.HOME) }
        RailItem(Icons.Outlined.Apps, "Apps", page == Page.APPS) { a.go(Page.APPS) }
        Box(Modifier.padding(vertical = 8.dp).width(36.dp).height(1.dp).background(Od.Line))
        // pins sit at the bottom, right above the settings button; long-press the empty space to pin something
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures(onLongPress = { a.addToDock() }) },
        ) {
            Column(
                Modifier.align(Alignment.BottomCenter).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                dock.forEach { p ->
                    Box(
                        Modifier.padding(vertical = 4.dp).size(60.dp)
                            .combinedClickable(onClick = { a.open(p) }, onLongClick = { a.removeFromDock(p.key) }),
                        contentAlignment = Alignment.Center,
                    ) { PinIcon(p, 52.dp) }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        RailItem(Icons.Outlined.Tune, "OpenDrive settings", page == Page.LAUNCHER) { a.go(Page.LAUNCHER) }
    }
}

/**
 * The dock along the bottom edge, where the car's own bar was. In the middle: the app drawer and your
 * pinned apps, as large round icons. On the left: Home and the driver's temperature; on the right:
 * the passenger's temperature and OpenDrive's settings. Tapping a temperature opens the car's own
 * climate control. Press and hold an empty part to pin something; press and hold a pin to remove it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Dock(page: Page, ui: Ui, a: Actions, short: Boolean) {
    val s = ui.setup
    val icon = when (s.dockSize) { 0 -> 50.dp; 2 -> 68.dp; else -> 60.dp } * (if (short) .86f else 1f)
    val labels = s.dockLabels
    val floating = s.dockStyle == 1
    val height = icon + (if (labels) 40.dp else 26.dp)
    val shape = if (floating) RoundedCornerShape(height / 2) else RoundedCornerShape(0.dp)
    val bg = when (s.dockBg) {
        0 -> Od.DockBg
        2 -> androidx.compose.ui.graphics.lerp(Od.DockBg, Od.Accent, .28f)
        else -> Od.DockBg.copy(alpha = .62f)
    }
    Box(Modifier.fillMaxWidth().then(if (floating) Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp) else Modifier)) {
        if (!floating) Box(Modifier.fillMaxWidth().height(1.dp).background(Od.Line))
        Row(
            Modifier.fillMaxWidth().height(height)
                .then(if (floating) Modifier.shadow(14.dp, shape) else Modifier)
                .clip(shape).background(bg)
                .then(if (floating) Modifier.border(1.dp, Od.LineHi.copy(alpha = .6f), shape) else Modifier)
                .padding(horizontal = if (floating) 14.dp else 20.dp)
                .pointerInput(Unit) { detectTapGestures(onLongPress = { a.addToDock() }) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // left: Home and Apps
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                DockButton(Icons.Outlined.Home, "Home", page == Page.HOME, icon) { a.go(Page.HOME) }
                Spacer(Modifier.width(10.dp))
                DockButton(Icons.Outlined.Apps, "Apps", page == Page.APPS, icon, onLong = { a.addToDock() }) { a.go(if (page == Page.APPS) Page.HOME else Page.APPS) }
            }
            // middle: your apps, as they look
            Row(
                Modifier.widthIn(max = 900.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(if (icon > 62.dp) 14.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ui.dock.forEachIndexed { i, p -> DockApp(p, i, ui.dock.size, icon, labels, a) }
                if (ui.dock.isEmpty()) Row(
                    Modifier.clip(CircleShape).clickable { a.addToDock() }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Add, null, tint = Od.Dim, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    T("Add apps to the dock", 15.sp, Od.Dim)
                }
            }
            // right: climate, the time, settings
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (s.dockClimate) DockTemp(ui, a)
                if (s.dockClock) {
                    Spacer(Modifier.width(14.dp))
                    DockClock(s.clock24)
                }
                if (s.dockSettings) {
                    Spacer(Modifier.width(12.dp))
                    DockButton(Icons.Outlined.Tune, "OpenDrive settings", page == Page.LAUNCHER, icon) { a.go(Page.LAUNCHER) }
                }
            }
        }
    }
}

/** An app in the dock, as the app draws it; hold it to move it or take it out. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DockApp(p: Pin, i: Int, count: Int, icon: Dp, labels: Boolean, a: Actions) {
    var menu by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(
                Modifier.size(icon).combinedClickable(onClick = { a.open(p) }, onLongClick = { menu = true }),
                contentAlignment = Alignment.Center,
            ) { PinIcon(p, icon) }
            androidx.compose.material3.DropdownMenu(menu, { menu = false }, Modifier.background(Od.CardHi)) {
                if (i > 0) DockMenuRow(Icons.Outlined.ChevronLeft, "Move left") { menu = false; a.moveInDock(p.key, -1) }
                if (i < count - 1) DockMenuRow(Icons.Outlined.ChevronRight, "Move right") { menu = false; a.moveInDock(p.key, 1) }
                DockMenuRow(Icons.Outlined.Close, "Remove from the dock") { menu = false; a.removeFromDock(p.key) }
            }
        }
        if (labels) T(p.title, 12.sp, Od.Dim, modifier = Modifier.widthIn(max = icon + 16.dp).padding(top = 3.dp))
    }
}

@Composable
private fun DockMenuRow(icon: ImageVector, label: String, onClick: () -> Unit) =
    androidx.compose.material3.DropdownMenuItem(
        text = { T(label, 17.sp) },
        leadingIcon = { Icon(icon, null, tint = Od.Accent, modifier = Modifier.size(24.dp)) },
        onClick = onClick,
    )

/** The time, in the dock. */
@Composable
private fun DockClock(h24: Boolean) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(5_000) } }
    T(java.text.SimpleDateFormat(if (h24) "HH:mm" else "h:mm", java.util.Locale.getDefault()).format(java.util.Date(now)), 26.sp, Od.Text, FontWeight.Light)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DockButton(icon: ImageVector, label: String, selected: Boolean, size: Dp, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(Modifier.size(size + 8.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(if (selected) Od.AccentSoft else Od.CardHi)
                .combinedClickable(onClick = onClick, onLongClick = onLong),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = if (selected) Od.Accent else Od.Text, modifier = Modifier.size(size * .46f))
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).size(width = 14.dp, height = 3.dp).clip(CircleShape).background(Od.Accent))
    }
}

/**
 * The car's temperature in the dock: one number for both seats, as the car keeps them together.
 * The small arrows change it by half a degree; tapping the number opens the car's own climate control.
 * Without readings from the car: one button for the car's climate.
 */
@Composable
private fun DockTemp(ui: Ui, a: Actions) {
    val c = ui.car.climate
    val t = c.driverTempC ?: c.passengerTempC
    if (t == null) {
        Row(
            Modifier.clip(CircleShape).background(Od.CardHi).clickable { a.climate("open") }.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.AcUnit, "Climate", tint = Od.Text, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            T("Climate", 16.sp, weight = FontWeight.Medium)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { a.climate("temp-") }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.ChevronLeft, "Cooler", tint = Od.Dim, modifier = Modifier.size(28.dp))
        }
        Column(
            Modifier.clip(RoundedCornerShape(14.dp)).clickable { a.climate("open") }.padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            T("%.1f°".format(t), 26.sp, if (c.on == false) Od.Dim else Od.Text, FontWeight.Light)
            T(if (c.on == false) "A/C OFF" else "CLIMATE", 9.sp, Od.Faint, FontWeight.SemiBold, spacing = 1.2.sp)
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { a.climate("temp+") }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.ChevronRight, "Warmer", tint = Od.Dim, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(vertical = 4.dp).size(56.dp).clip(RoundedCornerShape(18.dp))
            .background(if (selected) Od.AccentSoft else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (selected) Od.Accent else Od.Dim, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun rememberNow(): Date {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = Date() } }
    return now
}

/** The clock as the driver chose it: 24-hour or 12-hour. */
fun clockText(now: Date, h24: Boolean): String = SimpleDateFormat(if (h24) "HH:mm" else "h:mm", Locale.ENGLISH).format(now)

@Composable
private fun TopBar(page: Page, ui: Ui, a: Actions, height: Dp = 84.dp) {
    val now = rememberNow()
    val hour = remember(now) { java.util.Calendar.getInstance().apply { time = now }.get(java.util.Calendar.HOUR_OF_DAY) }
    val title = when (page) {
        Page.HOME -> if (!ui.setup.greeting) "" else when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
        Page.APPS -> "Apps"
        Page.LAUNCHER -> "OpenDrive settings"
        Page.CAR, Page.ENERGY, Page.TRIPS, Page.AWARDS, Page.ROUTINES -> ""
        Page.WALLPAPER -> "Wallpapers"
    }
    val short = height < 80.dp
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (CAR_PAGES.any { it.first == page }) Row(
                Modifier.clip(CircleShape).background(Od.Card).padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CAR_PAGES.forEach { (p, label) ->
                    val on = p == page
                    Box(
                        Modifier.clip(CircleShape).background(if (on) Od.Accent else Color.Transparent).clickable { a.go(p) }
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                    ) { T(label, 17.sp, if (on) Od.OnAccent else Od.Dim, FontWeight.Medium) }
                }
            }
            if (title.isNotEmpty()) T(title, if (short) 26.sp else 30.sp, weight = FontWeight.Medium)
            if (page == Page.HOME) T(SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(now), 15.sp, Od.Dim)
        }
        StatusIcons(ui)
        val w = ui.weather
        if (w != null) { Spacer(Modifier.width(14.dp)); Chip(weatherIcon(w), "%.0f°".format(w.tempC) + (w.place?.let { "  $it" } ?: "")) }
        else ui.car.outsideTempC?.let { Spacer(Modifier.width(14.dp)); Chip(Icons.Outlined.Thermostat, "%.0f°".format(it)) }
        Spacer(Modifier.width(20.dp))
        T(clockText(now, ui.setup.clock24), if (short) 36.sp else 44.sp, weight = FontWeight.Light)
    }
}

/** Phone, Wi-Fi and mobile signal: what the car's own top bar showed before it was hidden. */
@Composable
private fun StatusIcons(ui: Ui) {
    val net = ui.net
    Row(
        Modifier.clip(CircleShape).background(Od.Card).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ui.phone?.let {
            Icon(Icons.Outlined.Bluetooth, null, tint = Od.Text, modifier = Modifier.size(20.dp))
            T(it, 15.sp, modifier = Modifier.widthIn(max = 180.dp))
        }
        val wifi = when (net.wifi) { null -> Icons.Outlined.WifiOff; 0 -> Icons.Outlined.SignalWifi0Bar; else -> Icons.Outlined.SignalWifi4Bar }
        val wifiTint = when (net.wifi) { null, 0 -> Od.Faint; 1, 2 -> Od.Dim; else -> Od.Text }
        Icon(wifi, "Wi-Fi", tint = wifiTint, modifier = Modifier.size(22.dp))
        net.cell?.let { SignalBars(it) }
    }
}

@Composable
fun Chip(icon: ImageVector, text: String) {
    Row(
        Modifier.clip(CircleShape).background(Od.Card).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Od.Dim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        T(text, 15.sp)
    }
}

@Composable
private fun Banner(n: Notice?, modifier: Modifier) {
    var shown by remember { mutableStateOf<Notice?>(null) }
    LaunchedEffect(n) {
        shown = n
        if (n != null) { delay(6000); shown = null }
    }
    AnimatedVisibility(shown != null, modifier, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
        val v = shown ?: return@AnimatedVisibility
        Panel(
            Modifier.padding(top = 24.dp).widthIn(max = 640.dp).clickable(remember { MutableInteractionSource() }, null) { shown = null },
            color = Od.CardHi, pad = 20.dp,
        ) {
            Column {
                Caption(v.appName, color = Od.Accent)
                Spacer(Modifier.height(6.dp))
                T(v.title, 18.sp, weight = FontWeight.SemiBold)
                T(v.text, 15.sp, Od.Dim, lines = 2)
            }
        }
    }
}

/**
 * Whether a pin makes sense on this car: a car window whose BYD app is not on this car is left out,
 * so nothing appears that the car does not have. Until the car's apps have been looked up, everything shows.
 */
fun Ui.available(p: Pin?): Boolean = when (p) {
    is Pin.Car -> targets.isEmpty() || targets[p.t] != null
    else -> true
}

/** Four rising bars, [level] of them filled: the mobile signal. */
@Composable
internal fun SignalBars(level: Int, scale: Float = 1f) {
    val on = Od.Text; val off = Od.Faint.copy(alpha = .45f)
    Row(Modifier.height(20.dp * scale), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 1..4) Box(Modifier.width(4.dp * scale).height((5 * i).dp * scale).clip(RoundedCornerShape(1.dp)).background(if (i <= level) on else off))
    }
}

/** An icon for the weather. */
fun weatherIcon(w: io.github.opendrive.byd.weather.Weather): ImageVector = when (w.code) {
    0 -> if (w.day) Icons.Outlined.WbSunny else Icons.Outlined.NightsStay
    1, 2 -> if (w.day) Icons.Outlined.WbCloudy else Icons.Outlined.NightsStay
    3, 45, 48 -> Icons.Outlined.Cloud
    in 51..67, in 80..82 -> Icons.Outlined.Umbrella
    in 71..77, 85, 86 -> Icons.Outlined.AcUnit
    in 95..99 -> Icons.Outlined.FlashOn
    else -> Icons.Outlined.Thermostat
}

/** The temperature outside: the weather service's, else the car's own sensor. */
fun Ui.outsideTemp(): Float? = weather?.tempC ?: car.outsideTempC
