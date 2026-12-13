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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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

enum class Page { HOME, APPS, LAUNCHER, CLIMATE }

/** What the screens can ask the activity to do. */
interface Actions {
    fun go(page: Page)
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
    fun boardReset()
    /** Climate bar: "temp_d+", "fan-", "ac", "auto", "recirc", "power", "defrost_front", "defrost_rear", "open"... */
    fun climate(op: String)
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
    /** True while the home board is being arranged. */
    val editing: Boolean = false,
    /** The screensaver is up. */
    val saver: Boolean = false,
)

data class Setup(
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
    /** 0 Standard, 1 Simple. */
    val style: Int = 0,
    /** OpenDrive may see which app is in front, so it can replace the car's home when the car starts. */
    val startAllowed: Boolean = false,
    val saverMin: Int = 2,
    val version: String = "",
)

@Composable
fun Root(page: Page, ui: Ui, banner: Notice?, a: Actions) {
    Box(Modifier.fillMaxSize().background(Od.background)) {
        // with the car's bars hidden, Android still keeps their strips empty: use the whole screen instead
        val edges = if (ui.setup.barsHidden) Modifier else Modifier.windowInsetsPadding(WindowInsets.systemBars)
        BoxWithConstraints(Modifier.fillMaxSize().then(edges)) {
        val short = maxHeight < 600.dp
        val content: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                TopBar(page, ui, if (short) 64.dp else 84.dp)
                Box(Modifier.weight(1f)) {
                    when (page) {
                        Page.HOME -> HomeScreen(ui, a)
                        Page.APPS -> AppsScreen(ui, a)
                        Page.LAUNCHER -> LauncherSettings(ui, a)
                        Page.CLIMATE -> ClimateScreen(ui, a)
                    }
                }
                // the climate bar lives on the home screen; tapping it opens the full climate screen
                if (ui.setup.showClimate && page == Page.HOME) ClimateBar(ui, a, Modifier.padding(top = if (short) 10.dp else 16.dp), if (short) 68.dp else 84.dp)
            }
        }
        if (ui.setup.menuBottom) Column(Modifier.fillMaxSize()) {
            content(Modifier.weight(1f).fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = if (short) 10.dp else 16.dp))
            MenuBar(page, ui.dock, a, if (short) 72.dp else 88.dp)
        } else Row(Modifier.fillMaxSize()) {
            Rail(page, ui.dock, a)
            content(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp, end = 28.dp, bottom = if (short) 12.dp else 24.dp))
        }
        }
        Banner(banner, Modifier.align(Alignment.TopCenter))
        AnimatedVisibility(ui.showSetup, enter = fadeIn(), exit = fadeOut()) { SetupScreen(ui, a) }
        AnimatedVisibility(ui.saver && ui.doors == null, enter = fadeIn(tween(1200)), exit = fadeOut(tween(250))) { Screensaver(ui) }
        AnimatedVisibility(ui.doors != null, enter = fadeIn(), exit = fadeOut()) {
            DoorAlert(ui.doors ?: emptyMap(), ui.doorArt, a)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Rail(page: Page, dock: List<Pin>, a: Actions) {
    Column(
        Modifier.width(104.dp).fillMaxHeight().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Od.Accent))
        }
        Spacer(Modifier.height(12.dp))
        RailItem(Icons.Outlined.Home, "Home", page == Page.HOME) { a.go(Page.HOME) }
        RailItem(Icons.Outlined.Apps, "Apps", page == Page.APPS) { a.go(Page.APPS) }
        Box(Modifier.padding(vertical = 8.dp).width(36.dp).height(1.dp).background(Od.Line))
        // pins sit at the bottom, right above Settings; long-press the empty space to pin something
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
                        Modifier.padding(vertical = 3.dp).size(54.dp).clip(RoundedCornerShape(16.dp))
                            .combinedClickable(onClick = { a.open(p) }, onLongClick = { a.removeFromDock(p.key) }),
                        contentAlignment = Alignment.Center,
                    ) { PinIcon(p, 44.dp) }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        RailItem(Icons.Outlined.Settings, "Settings", false) { a.byd(BydTarget.SETTINGS) }
        RailItem(Icons.Outlined.Tune, "Launcher settings", page == Page.LAUNCHER) { a.go(Page.LAUNCHER) }
    }
}

/**
 * The menu bar along the bottom edge, where the car's own bar was: Home and Apps on the left,
 * your pins on the right right beside Settings. Press and hold an empty part to pin something.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MenuBar(page: Page, dock: List<Pin>, a: Actions, height: Dp) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Od.Line))
        Row(
            Modifier.fillMaxWidth().height(height).background(Od.Card).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RailItem(Icons.Outlined.Home, "Home", page == Page.HOME) { a.go(Page.HOME) }
            Spacer(Modifier.width(8.dp))
            RailItem(Icons.Outlined.Apps, "Apps", page == Page.APPS) { a.go(Page.APPS) }
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { a.addToDock() }) },
            ) {
                Row(
                    Modifier.align(Alignment.CenterEnd).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dock.forEach { p ->
                        Box(
                            Modifier.padding(horizontal = 5.dp).size(58.dp).clip(RoundedCornerShape(16.dp))
                                .combinedClickable(onClick = { a.open(p) }, onLongClick = { a.removeFromDock(p.key) }),
                            contentAlignment = Alignment.Center,
                        ) { PinIcon(p, 46.dp) }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            RailItem(Icons.Outlined.Settings, "Settings", false) { a.byd(BydTarget.SETTINGS) }
            Spacer(Modifier.width(8.dp))
            RailItem(Icons.Outlined.Tune, "Launcher settings", page == Page.LAUNCHER) { a.go(Page.LAUNCHER) }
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

@Composable
private fun TopBar(page: Page, ui: Ui, height: Dp = 84.dp) {
    val now = rememberNow()
    val hour = remember(now) { java.util.Calendar.getInstance().apply { time = now }.get(java.util.Calendar.HOUR_OF_DAY) }
    val title = when (page) {
        Page.HOME -> when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
        Page.APPS -> "Apps"
        Page.LAUNCHER -> "Launcher settings"
        Page.CLIMATE -> "Climate"
    }
    val short = height < 80.dp
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, if (short) 26.sp else 30.sp, weight = FontWeight.Medium)
            T(SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(now), 15.sp, Od.Dim)
        }
        ui.phone?.let { Chip(Icons.Outlined.Bluetooth, it) ; Spacer(Modifier.width(12.dp)) }
        ui.car.outsideTempC?.let { Chip(Icons.Outlined.Thermostat, "%.0f°".format(it)); Spacer(Modifier.width(20.dp)) }
        T(SimpleDateFormat("HH:mm", Locale.ENGLISH).format(now), if (short) 36.sp else 44.sp, weight = FontWeight.Light)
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
