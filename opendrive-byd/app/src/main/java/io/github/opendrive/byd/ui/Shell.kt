package io.github.opendrive.byd.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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

enum class Page { HOME, APPS, LAUNCHER }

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
}

/** Everything a screen shows. */
data class Ui(
    val car: VehicleState,
    val media: NowPlaying,
    val apps: List<AppEntry>,
    val dock: List<AppEntry>,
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
    val version: String = "",
)

@Composable
fun Root(page: Page, ui: Ui, banner: Notice?, a: Actions) {
    Box(Modifier.fillMaxSize().background(Od.background)) {
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            Rail(page, ui.dock, a)
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp, end = 28.dp, bottom = 24.dp)) {
                TopBar(page, ui)
                Box(Modifier.weight(1f)) {
                    when (page) {
                        Page.HOME -> HomeScreen(ui, a)
                        Page.APPS -> AppsScreen(ui, a)
                        Page.LAUNCHER -> LauncherSettings(ui, a)
                    }
                }
            }
        }
        Banner(banner, Modifier.align(Alignment.TopCenter))
        AnimatedVisibility(ui.doors != null, enter = fadeIn(), exit = fadeOut()) {
            DoorAlert(ui.doors ?: emptyMap(), ui.doorArt, a)
        }
    }
}

@Composable
private fun Rail(page: Page, dock: List<AppEntry>, a: Actions) {
    Column(
        Modifier.width(104.dp).fillMaxHeight().padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Od.Accent))
        }
        Spacer(Modifier.height(26.dp))
        RailItem(Icons.Outlined.Home, "Home", page == Page.HOME) { a.go(Page.HOME) }
        RailItem(Icons.Outlined.Apps, "Apps", page == Page.APPS) { a.go(Page.APPS) }
        Box(Modifier.padding(vertical = 14.dp).width(36.dp).height(1.dp).background(Od.Line))
        dock.take(5).forEach { app ->
            Box(
                Modifier.padding(vertical = 7.dp).size(56.dp).clip(RoundedCornerShape(16.dp))
                    .clickable { a.launch(app) },
                contentAlignment = Alignment.Center,
            ) { Image(app.icon, app.label, Modifier.size(48.dp)) }
        }
        Spacer(Modifier.weight(1f))
        RailItem(Icons.Outlined.Settings, "Settings", false) { a.byd(BydTarget.SETTINGS) }
        RailItem(Icons.Outlined.Tune, "Launcher settings", page == Page.LAUNCHER) { a.go(Page.LAUNCHER) }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(vertical = 6.dp).size(60.dp).clip(RoundedCornerShape(20.dp))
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
private fun TopBar(page: Page, ui: Ui) {
    val now = rememberNow()
    val hour = remember(now) { java.util.Calendar.getInstance().apply { time = now }.get(java.util.Calendar.HOUR_OF_DAY) }
    val title = when (page) {
        Page.HOME -> when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
        Page.APPS -> "Apps"
        Page.LAUNCHER -> "Launcher settings"
    }
    Row(Modifier.fillMaxWidth().height(96.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 30.sp, weight = FontWeight.Medium)
            T(SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(now), 15.sp, Od.Dim)
        }
        ui.phone?.let { Chip(Icons.Outlined.Bluetooth, it) ; Spacer(Modifier.width(12.dp)) }
        ui.car.outsideTempC?.let { Chip(Icons.Outlined.Thermostat, "%.0f°".format(it)); Spacer(Modifier.width(20.dp)) }
        T(SimpleDateFormat("HH:mm", Locale.ENGLISH).format(now), 44.sp, weight = FontWeight.Light)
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
