package io.github.opendrive.launcher.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.apps.AppEntry
import io.github.opendrive.launcher.media.NowPlaying
import io.github.opendrive.launcher.phone.CarBluetooth
import io.github.opendrive.launcher.phone.IPhoneLink
import io.github.opendrive.launcher.phone.Notice
import io.github.opendrive.launcher.vehicle.Ctl
import io.github.opendrive.launcher.vehicle.VehicleState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Page { DASH, MENU, CAR, CLIMATE, PHONE, SETTINGS, THEMES, DIAG, WIFI, BLUETOOTH, SOUND, ENERGY }

/** What the setup checklist found. */
data class Setup(
    val overlay: Boolean = false,
    val guard: Boolean = false,
    val notifications: Boolean = false,
    val defaultHome: Boolean = false,
    val iphone: Boolean = false,
) {
    /** Steps still to do. Default home and iPhone are optional, so not counted. */
    val missing get() = listOf(overlay, guard, notifications).count { !it }
}

/** Everything the screens show. */
data class Ui(
    val car: VehicleState = VehicleState(),
    val media: NowPlaying = NowPlaying(),
    val apps: List<AppEntry> = emptyList(),
    val dock: List<AppEntry> = emptyList(),
    val pinnedKeys: List<String> = emptyList(),
    val notices: List<Notice> = emptyList(),
    val link: IPhoneLink.Status = IPhoneLink.Status.OFF,
    val linkName: String? = null,
    val carPhone: CarBluetooth.Phone? = null,
    val setup: Setup = Setup(),
    /** Full-screen moments: welcome animation, door picture, rear camera. */
    val welcome: Boolean = false,
    val door: Boolean = false,
    val reverse: Boolean = false,
    val camera: CamUi = CamUi(),
    val cameras: List<io.github.opendrive.launcher.camera.Cameras.Cam> = emptyList(),
)

/** Everything the screens can do. Implemented by MainActivity. */
interface Actions {
    fun go(page: Page)
    fun launch(app: AppEntry)
    fun togglePin(app: AppEntry)
    fun playPause(); fun next(); fun previous(); fun openPlayer()
    fun climatePower(); fun temp(driver: Boolean, delta: Float); fun fan(delta: Int)
    fun compressor(); fun recirc()
    fun set(ctl: Ctl, value: Int)
    fun setSkin(skin: Skin)
    fun openPhoneApp()
    fun fix(step: String)
    fun toggle(setting: String, on: Boolean)
    fun setDataMode(mode: io.github.opendrive.launcher.Prefs.DataMode)
    /** Closes "welcome", "door" or "reverse". */
    fun dismiss(what: String)
    /** Shows "welcome", "door" or "reverse" now, to see how it looks. */
    fun preview(what: String)
    fun pickCamera(id: String?)
    /** Asks Android for runtime permissions. */
    fun ask(vararg perms: String)
    /** Starts a system confirmation (Wi-Fi save, Bluetooth on) that Android insists on showing itself. */
    fun open(intent: android.content.Intent)
    fun toast(res: Int)
}

/** The whole launcher: wallpaper, dock (CarPlay-style), the current page and message banners. */
@Composable
fun Root(page: Page, ui: Ui, banner: Notice?, a: Actions, prefs: io.github.opendrive.launcher.Prefs) {
    val skin = C.skin
    BoxWithConstraints(Modifier.fillMaxSize().background(skin.bg)) {
        val density = LocalDensity.current.density
        val px = IntSize(constraints.maxWidth, constraints.maxHeight)
        val backdrop by produceState<Backdrop?>(null, skin, px) {
            value = null
            value = withContext(Dispatchers.Default) { Wallpaper.backdrop(skin, px.width, px.height, density) }
        }
        Box(Modifier.fillMaxSize().drawBehind {
            backdrop?.let { drawImage(it.sharp, filterQuality = FilterQuality.Low) }
        })
        val portrait = maxWidth < maxHeight
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            if (!portrait) {
                Row(Modifier.fillMaxSize().systemBarsPadding().padding(14.dp)) {
                    Dock(page, ui, a, vertical = true)
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.weight(1f).fillMaxHeight()) { PageContent(page, ui, a, prefs) }
                }
            } else {
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(12.dp)) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { PageContent(page, ui, a, prefs) }
                    Spacer(Modifier.height(12.dp))
                    Dock(page, ui, a, vertical = false)
                }
            }
            Banner(banner, a, Modifier.align(Alignment.TopCenter).systemBarsPadding().padding(top = 18.dp))
            androidx.compose.animation.AnimatedVisibility(
                ui.door, enter = fadeIn() + androidx.compose.animation.scaleIn(initialScale = .94f), exit = fadeOut(),
            ) { DoorScreen(ui.car) { a.dismiss("door") } }
            androidx.compose.animation.AnimatedVisibility(ui.reverse, enter = fadeIn(), exit = fadeOut()) {
                ReverseScreen(ui.car, ui.camera, a) { a.dismiss("reverse") }
            }
            androidx.compose.animation.AnimatedVisibility(
                ui.welcome, enter = androidx.compose.animation.EnterTransition.None,
                exit = fadeOut(androidx.compose.animation.core.tween(600)),
            ) { WelcomeScreen(ui.car) { a.dismiss("welcome") } }
        }
    }
}

@Composable
private fun PageContent(page: Page, ui: Ui, a: Actions, prefs: io.github.opendrive.launcher.Prefs) {
    AnimatedContent(page, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { p ->
        when (p) {
            Page.DASH -> Dashboard(ui, a)
            Page.MENU -> MainMenu(ui, a)
            Page.CAR -> CarScreen(ui, a)
            Page.CLIMATE -> ClimateScreen(ui, a)
            Page.PHONE -> PhoneScreen(ui, a)
            Page.SETTINGS -> SettingsScreen(ui, a, prefs)
            Page.THEMES -> ThemesScreen(a)
            Page.DIAG -> DiagnosticsScreen(ui, a)
            Page.WIFI -> WifiScreen(a)
            Page.BLUETOOTH -> BluetoothScreen(a)
            Page.SOUND -> SoundScreen(a)
            Page.ENERGY -> EnergyScreen(ui, a)
        }
    }
}

@Composable
fun clock(): Pair<String, String> {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(5_000) } }
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    val day = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now)
    return time to day
}

/** CarPlay-style dock: clock, Home (main menu), the built-in pages and pinned apps. */
@Composable
private fun Dock(page: Page, ui: Ui, a: Actions, vertical: Boolean) {
    val (time, _) = clock()
    val unread = ui.notices.count { it.isMessage || it.call }
    val items = listOf(
        Triple(Page.DASH, Ic.Dashboard, R.string.dashboard),
        Triple(Page.CAR, Ic.Car, R.string.car),
        Triple(Page.CLIMATE, Ic.Climate, R.string.climate),
        Triple(Page.PHONE, Ic.Phone, R.string.phone),
    )
    val content: @Composable (Int) -> Unit = { appSlots ->
        Text(time, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = C.Text)
        // the Home button: opens the main menu; pressed again it returns to the dashboard
        DockButton(Ic.Home, stringResource(R.string.home_button), page == Page.MENU, accent = true) {
            a.go(if (page == Page.MENU) Page.DASH else Page.MENU)
        }
        items.forEach { (p, icon, label) ->
            DockButton(icon, stringResource(label), page == p, badge = if (p == Page.PHONE) unread else 0) { a.go(p) }
        }
        ui.dock.take(appSlots).forEach { app ->
            Image(
                app.icon, app.label,
                Modifier.size(52.dp).clip(squircle()).clickable { a.launch(app) },
                filterQuality = FilterQuality.Medium,
            )
        }
    }
    Panel(padding = 10.dp) {
        if (vertical) BoxWithConstraints(Modifier.width(64.dp).fillMaxHeight()) {
            val slots = ((maxHeight.value - 40 - 5 * 66) / 62).toInt().coerceIn(0, 4)
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content(slots)
                Spacer(Modifier.weight(1f))
                DockButton(Ic.Settings, stringResource(R.string.settings), page == Page.SETTINGS || page == Page.THEMES || page == Page.DIAG || page == Page.WIFI || page == Page.BLUETOOTH || page == Page.SOUND) { a.go(Page.SETTINGS) }
            }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            content(2)
        }
    }
}

fun squircle() = androidx.compose.foundation.shape.RoundedCornerShape(
    if (C.skin.corner <= 8) C.skin.corner.dp else 14.dp,
)

@Composable
private fun DockButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    accent: Boolean = false,
    badge: Int = 0,
    onClick: () -> Unit,
) {
    Box {
        Box(
            Modifier
                .size(56.dp)
                .chip(BtnShape, selected || accent)
                .clickable(onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(28.dp), tint = if (selected || accent) C.OnAccent else C.Text)
        }
        if (badge > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(22.dp).clip(CircleShape).background(C.Warm),
            contentAlignment = Alignment.Center,
        ) { Text(if (badge > 9) "9+" else "$badge", style = MaterialTheme.typography.labelMedium, color = Color.White) }
    }
}

/** Incoming message or call, sliding in from the top. Calls stay until answered or declined. */
@Composable
private fun Banner(n: Notice?, a: Actions, modifier: Modifier) {
    LaunchedEffect(n?.id) {
        if (n != null && !n.call) { delay(7_000); io.github.opendrive.launcher.phone.NoticeHub.hideBanner() }
    }
    AnimatedVisibility(n != null, modifier, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
        val v = n ?: return@AnimatedVisibility
        Panel(Modifier.widthIn(max = 640.dp).fillMaxWidth(.7f), padding = 16.dp, onClick = { a.go(Page.PHONE); io.github.opendrive.launcher.phone.NoticeHub.hideBanner() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(squircle()).background(if (v.call) C.Ok else C.Accent), contentAlignment = Alignment.Center) {
                    Icon(if (v.call) Ic.Call else Ic.Message, null, tint = Color.White)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Label(v.appName + if (v.source == Notice.Source.IPHONE) " · iPhone" else "")
                    Text(v.title.ifEmpty { v.appName }, style = MaterialTheme.typography.titleMedium, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (v.text.isNotEmpty()) Text(v.text, style = MaterialTheme.typography.bodyMedium, color = C.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                v.actions.forEach { act ->
                    Spacer(Modifier.width(8.dp))
                    val positive = v.actions.indexOf(act) == 0
                    Box(
                        Modifier.clip(BtnShape).background(if (v.call) (if (positive) C.Ok else C.Warm) else C.Button)
                            .clickable { act.run(); io.github.opendrive.launcher.phone.NoticeHub.hideBanner() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) { Text(act.label, style = MaterialTheme.typography.labelLarge, color = if (v.call) Color.White else C.Text) }
                }
                Spacer(Modifier.width(6.dp))
                RoundButton(Ic.Close, stringResource(R.string.close), { io.github.opendrive.launcher.phone.NoticeHub.hideBanner() }, size = 40.dp)
            }
        }
    }
}

fun Modifier.outlineIfBrutal(): Modifier =
    if (C.skin.style == Style.BRUTAL) this.border(2.dp, C.Line, squircle()) else this
