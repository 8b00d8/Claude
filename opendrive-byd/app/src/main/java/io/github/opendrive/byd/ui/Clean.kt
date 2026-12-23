package io.github.opendrive.byd.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.apps.AppEntry
import io.github.opendrive.byd.byd.BydTarget
import io.github.opendrive.byd.vehicle.VehicleState

/*
 * The Clean look: a slim bar down the side, large icons on a quiet background, and one dashboard
 * (map, music, car). Every picture here is a plain Material symbol on OpenDrive's own colours.
 */

/** Which page of the Clean home is on screen: 0 the dashboard, 1 and up the icons. */
object CleanNav {
    const val DASHBOARD = 0
    const val ICONS = 1
    var page by mutableIntStateOf(ICONS)
    /** Turn to this page (changes with [nonce] each time). */
    var want by mutableIntStateOf(ICONS)
        private set
    var nonce by mutableIntStateOf(0)
        private set
    fun turn(p: Int) { want = p; nonce++ }
}

// ---------------------------------------------------------------- icons

private class Look(val icon: ImageVector, val top: Long, val bottom: Long)

private fun look(t: BydTarget): Look = when (t) {
    BydTarget.PHONE -> Look(Icons.Rounded.Call, 0xFF3CCB7F, 0xFF17A35B)
    BydTarget.NAVIGATION -> Look(Icons.Rounded.Navigation, 0xFF4DA3FF, 0xFF1F6FE0)
    BydTarget.MUSIC -> Look(Icons.Rounded.MusicNote, 0xFFFF7A8A, 0xFFE0405E)
    BydTarget.RADIO -> Look(Icons.Rounded.Radio, 0xFFB18CFF, 0xFF7C4FE0)
    BydTarget.CLIMATE -> Look(Icons.Rounded.AcUnit, 0xFF55D3E6, 0xFF1A9DBB)
    BydTarget.ENERGY -> Look(Icons.Rounded.Bolt, 0xFFFFC75A, 0xFFEE9418)
    BydTarget.CAMERA -> Look(Icons.Rounded.Videocam, 0xFF6B7688, 0xFF434C5B)
    BydTarget.VEHICLE -> Look(Icons.Rounded.CarRepair, 0xFF5E8BFF, 0xFF3557D6)
    BydTarget.SETTINGS -> Look(Icons.Rounded.Settings, 0xFF98A2B3, 0xFF667085)
    BydTarget.WIFI -> Look(Icons.Rounded.Wifi, 0xFF4DA3FF, 0xFF1F6FE0)
    BydTarget.BLUETOOTH -> Look(Icons.Rounded.Bluetooth, 0xFF5E8BFF, 0xFF3557D6)
    BydTarget.SOUND -> Look(Icons.AutoMirrored.Rounded.VolumeUp, 0xFFFF9F68, 0xFFE76A2C)
    BydTarget.DISPLAY -> Look(Icons.Rounded.LightMode, 0xFFFFC75A, 0xFFEE9418)
}
private val MyCar = Look(Icons.Rounded.DirectionsCar, 0xFF2FC6B0, 0xFF128C7D)
private val AllApps = Look(Icons.Rounded.Apps, 0xFF6B7688, 0xFF434C5B)
private val OpenDrive = Look(Icons.Rounded.Tune, 0xFF6B7688, 0xFF434C5B)
private val StockHome = Look(Icons.Rounded.Home, 0xFF98A2B3, 0xFF667085)
private val Split = Look(Icons.Rounded.VerticalSplit, 0xFFB18CFF, 0xFF7C4FE0)

private fun iconShape(size: Dp) = RoundedCornerShape(size * .24f)

@Composable
private fun Symbol(l: Look, size: Dp) = Box(
    Modifier.size(size).clip(iconShape(size)).background(Brush.verticalGradient(listOf(Color(l.top), Color(l.bottom)))),
    contentAlignment = Alignment.Center,
) { Icon(l.icon, null, tint = Color.White, modifier = Modifier.size(size * .56f)) }

@Composable
private fun AppPicture(app: AppEntry, size: Dp) =
    Image(app.tile, null, Modifier.size(size).clip(iconShape(size)), contentScale = ContentScale.Crop)

/** The picture of anything pinned, in the Clean look. */
@Composable
fun CleanPinIcon(p: Pin, size: Dp) = when (p) {
    is Pin.Car -> Symbol(look(p.t), size)
    is Pin.App -> AppPicture(p.app, size)
}

// ---------------------------------------------------------------- the bar down the side

/** The time and signal at the top, the pinned apps, and one button: icons, or the dashboard. */
@Composable
fun CleanRail(page: Page, ui: Ui, a: Actions) {
    val now = rememberNow()
    Column(
        Modifier.width(112.dp).fillMaxHeight().background(Od.DockBg).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        T(clockText(now, ui.setup.clock24), 27.sp, weight = FontWeight.SemiBold)
        Row(Modifier.height(28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ui.phone != null) Icon(Icons.Rounded.Bluetooth, "Phone connected", tint = Od.Dim, modifier = Modifier.size(18.dp))
            ui.net.cell?.let { SignalBars(it, .75f) }
            val wifi = ui.net.wifi
            Icon(if (wifi == null) Icons.Rounded.WifiOff else Icons.Rounded.Wifi, "Wi-Fi",
                tint = if (wifi == null || wifi == 0) Od.Faint else Od.Text, modifier = Modifier.size(20.dp))
        }
        Column(
            Modifier.weight(1f).padding(vertical = 10.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        ) {
            val shown = ui.dock.filter { ui.available(it) }
            shown.forEachIndexed { i, p -> RailPin(p, shown.getOrNull(i - 1), shown.getOrNull(i + 1), a) }
        }
        val icons = page == Page.HOME && CleanNav.page >= CleanNav.ICONS
        Box(
            Modifier.size(72.dp).clip(iconShape(72.dp)).clickable {
                if (page != Page.HOME) a.go(Page.HOME)
                else CleanNav.turn(if (icons) CleanNav.DASHBOARD else CleanNav.ICONS)
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (icons) Icons.Rounded.SpaceDashboard else Icons.Rounded.Apps, if (icons) "Dashboard" else "Home",
                tint = Od.Text, modifier = Modifier.size(44.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailPin(p: Pin, before: Pin?, after: Pin?, a: Actions) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.clip(iconShape(68.dp)).combinedClickable(onClickLabel = p.title, onClick = { a.open(p) }, onLongClick = { menu = true })) { CleanPinIcon(p, 68.dp) }
        DropdownMenu(menu, { menu = false }, Modifier.background(Od.CardHi)) {
            if (before != null) Item(Icons.Outlined.ChevronLeft, "Move up") { menu = false; a.swapInDock(p.key, before.key) }
            if (after != null) Item(Icons.Outlined.ChevronRight, "Move down") { menu = false; a.swapInDock(p.key, after.key) }
            Item(Icons.Outlined.RemoveCircleOutline, "Remove from the side bar") { menu = false; a.removeFromDock(p.key) }
        }
    }
}

@Composable
private fun Item(icon: ImageVector, label: String, onClick: () -> Unit) = DropdownMenuItem(
    text = { T(label, 18.sp) },
    leadingIcon = { Icon(icon, null, tint = Od.Text, modifier = Modifier.size(24.dp)) },
    onClick = onClick,
)

/** The top of every page but the home: its name, or the car's tabs. The time is in the side bar. */
@Composable
fun CleanTitle(page: Page, a: Actions) {
    if (page == Page.HOME) return
    Row(Modifier.fillMaxWidth().height(84.dp), verticalAlignment = Alignment.CenterVertically) {
        if (CAR_PAGES.any { it.first == page }) Row(Modifier.clip(CircleShape).background(Od.Card).padding(5.dp)) {
            CAR_PAGES.forEach { (p, label) ->
                val on = p == page
                Box(
                    Modifier.clip(CircleShape).background(if (on) Od.CardHi else Color.Transparent).clickable { a.go(p) }
                        .padding(horizontal = 24.dp, vertical = 11.dp),
                ) { T(label, 18.sp, if (on) Od.Text else Od.Dim, if (on) FontWeight.SemiBold else FontWeight.Medium) }
            }
        } else T(
            when (page) { Page.APPS -> "All apps"; Page.LAUNCHER -> "OpenDrive settings"; Page.WALLPAPER -> "Wallpapers"; else -> "" },
            32.sp, weight = FontWeight.SemiBold,
        )
    }
}

// ---------------------------------------------------------------- home

/** One icon on the home. [app] and [boardId] are set for apps (their hold menu needs them). */
private class Tile(val key: String, val title: String, val look: Look? = null, val app: AppEntry? = null, val boardId: Int? = null, val open: () -> Unit)

private const val COLS = 5
private const val ROWS = 3

private fun tiles(ui: Ui, a: Actions): List<Tile> {
    val hasGoogleMaps = ui.apps.any { it.packageName == GOOGLE_MAPS }
    fun car(t: BydTarget) = Tile("byd:${t.name}", if (t == BydTarget.SETTINGS) "Car settings" else t.title, look(t)) { a.byd(t) }
    val out = mutableListOf<Tile>()
    listOf(BydTarget.PHONE, BydTarget.NAVIGATION, BydTarget.MUSIC, BydTarget.RADIO, BydTarget.CLIMATE)
        // Google Maps stands in for the car's own maps once it is installed
        .filter { ui.available(Pin.Car(it)) && !(it == BydTarget.NAVIGATION && hasGoogleMaps) }.forEach { out += car(it) }
    if (hasGoogleMaps) ui.apps.first { it.packageName == GOOGLE_MAPS }.let { m -> out.add(minOf(1, out.size), Tile(m.key, m.label, app = m) { a.launch(m) }) }
    out += Tile("my-car", "My car", MyCar) { a.go(Page.CAR) }
    listOf(BydTarget.CAMERA, BydTarget.ENERGY, BydTarget.VEHICLE, BydTarget.SETTINGS).filter { ui.available(Pin.Car(it)) }.forEach { out += car(it) }
    out += Tile("all-apps", "All apps", AllApps) { a.go(Page.APPS) }
    out += Tile("opendrive", "OpenDrive", OpenDrive) { a.go(Page.LAUNCHER) }
    // what the driver put on the home, then the apps installed on this car by hand
    val byKey = ui.apps.associateBy { it.key }
    ui.board.sortedWith(compareBy({ it.page }, { it.y }, { it.x })).forEach { b ->
        val k = b.kind.removePrefix("app:").removePrefix("pin:")
        if (k == b.kind) return@forEach
        when (val p = Pin.of(k, byKey)) {
            is Pin.App -> out += Tile(k, p.title, app = p.app, boardId = b.id) { a.launch(p.app) }
            is Pin.Car -> if (ui.available(p)) out += car(p.t)
            null -> {}
        }
    }
    ui.apps.filter { !it.system }.forEach { app -> out += Tile(app.key, app.label, app = app) { a.launch(app) } }
    return out.distinctBy { it.key }
}

private const val GOOGLE_MAPS = "com.google.android.apps.maps"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CleanHome(ui: Ui, a: Actions) {
    val pages = remember(ui.apps, ui.board, ui.targets) { tiles(ui, a).chunked(COLS * ROWS) }
    val state = rememberPagerState(CleanNav.page.coerceIn(0, pages.size)) { pages.size + 1 }
    LaunchedEffect(state.currentPage) { CleanNav.page = state.currentPage }
    val asked = remember { CleanNav.nonce }
    LaunchedEffect(CleanNav.nonce) { if (CleanNav.nonce != asked) state.animateScrollToPage(CleanNav.want.coerceIn(0, pages.size)) }
    // the Home button: the icons; an app just added to the home: the last page, where it is
    val jumped = remember { ui.jumpNonce }
    LaunchedEffect(ui.jumpNonce) { if (ui.jumpNonce != jumped) state.animateScrollToPage(if (ui.jumpPage == 0) CleanNav.ICONS else pages.size) }
    // driving off: the dashboard comes up by itself (only for the car's real speed; the demo car always drives)
    val speed = if (ui.car.source == VehicleState.Source.BYD || DriveTest.on) ui.car.speedKmh ?: 0f else 0f
    var driving by remember { mutableStateOf(false) }
    LaunchedEffect(speed > 8f, speed < 1f) {
        if (speed > 8f) driving = true
        else if (speed < 1f) { kotlinx.coroutines.delay(20_000); driving = false }
    }
    LaunchedEffect(driving) { if (driving && ui.setup.driveView) state.animateScrollToPage(CleanNav.DASHBOARD) }

    // the pages run the whole height, with room left under them for the dots
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i ->
            Box(Modifier.fillMaxSize().padding(bottom = 34.dp)) {
                if (i == CleanNav.DASHBOARD) Dashboard(ui, a) else IconPage(pages.getOrElse(i - 1) { emptyList() }, ui, a)
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            repeat(pages.size + 1) { i ->
                Box(Modifier.padding(horizontal = 5.dp).size(9.dp).clip(CircleShape).background(if (i == state.currentPage) Od.Text else Od.Faint.copy(alpha = .5f)))
            }
        }
    }
}

@Composable
private fun IconPage(tiles: List<Tile>, ui: Ui, a: Actions) = BoxWithConstraints(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 22.dp)) {
    // as large as the page allows, with the name and some air around each
    val size = minOf(maxHeight / ROWS - 66.dp, maxWidth / COLS - 60.dp).coerceIn(56.dp, 132.dp)
    Column(Modifier.fillMaxSize()) {
        for (r in 0 until ROWS) Row(Modifier.fillMaxWidth().weight(1f)) {
            for (c in 0 until COLS) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                tiles.getOrNull(r * COLS + c)?.let { IconTile(it, size, ui, a) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IconTile(t: Tile, size: Dp, ui: Ui, a: Actions) {
    var menu by remember { mutableStateOf(false) }
    // anything that can sit in the side bar has a hold menu
    val pinKey = t.key.takeIf { t.app != null || it.startsWith("byd:") }
    Box {
        Column(
            Modifier.clip(RoundedCornerShape(24.dp))
                .combinedClickable(onClick = t.open, onLongClick = if (pinKey != null) ({ menu = true }) else null)
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (t.app != null) AppPicture(t.app, size) else t.look?.let { Symbol(it, size) }
            Spacer(Modifier.height(9.dp))
            T(t.title, 18.sp, weight = FontWeight.Medium, modifier = Modifier.widthIn(max = size + 44.dp))
        }
        if (pinKey != null) DropdownMenu(menu, { menu = false }, Modifier.background(Od.CardHi)) {
            val pinned = pinKey in ui.pinned
            Item(Icons.Outlined.PushPin, if (pinned) "Remove from the side bar" else "Add to the side bar") { menu = false; if (pinned) a.removeFromDock(pinKey) else a.pinKey(pinKey) }
            t.boardId?.let { id -> Item(Icons.Outlined.RemoveCircleOutline, "Remove from home") { menu = false; a.boardRemove(id) } }
            t.app?.let { app -> Item(Icons.Outlined.Info, "App info") { menu = false; a.appInfo(app) } }
        }
    }
}

// ---------------------------------------------------------------- dashboard

/** A big map, and beside it the music, the car and the temperature. */
@Composable
private fun Dashboard(ui: Ui, a: Actions) = Row(
    Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    MapCard(ui, a, Modifier.weight(.6f).fillMaxHeight(), false)
    Column(Modifier.weight(.4f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        NowPlayingCard(ui, a, Modifier.weight(1.15f).fillMaxWidth())
        CarGlance(ui.car, Modifier.weight(1f).fillMaxWidth()) { a.go(Page.CAR) }
        if (ui.setup.dockClimate) ClimateRow(ui, a)
    }
}

@Composable
private fun NowPlayingCard(ui: Ui, a: Actions, modifier: Modifier) {
    val m = ui.media
    val art: ImageBitmap? = remember(m.art) { m.art?.asImageBitmap() }
    val app = remember(m.appPackage, ui.apps) { ui.apps.firstOrNull { it.packageName == m.appPackage } }
    Panel(modifier, onClick = { a.openMedia(m.appPackage) }, pad = 20.dp) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (art != null) Image(art, null, Modifier.size(92.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                else Symbol(look(BydTarget.MUSIC), 92.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    T(m.title ?: if (m.playing) "Playing" else "Nothing playing", 23.sp, weight = FontWeight.SemiBold, lines = 2)
                    T(m.artist?.takeIf { it.isNotBlank() && !it.startsWith("[") } ?: app?.label ?: "Tap to open the music", 17.sp, Od.Dim)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Press(Icons.Rounded.FastRewind, "Previous", 46.dp) { a.previous() }
                Press(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (m.playing) "Pause" else "Play", 62.dp) { a.playPause() }
                Press(Icons.Rounded.FastForward, "Next", 46.dp) { a.next() }
            }
        }
    }
}

/** A plain symbol to press, with a large area around it. */
@Composable
private fun Press(icon: ImageVector, label: String, size: Dp, onClick: () -> Unit) =
    Box(Modifier.size(76.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Od.Text, modifier = Modifier.size(size))
    }

@Composable
private fun CarGlance(car: VehicleState, modifier: Modifier, onClick: () -> Unit) = Panel(modifier, onClick = onClick, pad = 20.dp) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                T(car.speedKmh?.let { "%.0f".format(it) } ?: "–", 68.sp, weight = FontWeight.SemiBold, spacing = (-2).sp)
                T(" km/h", 17.sp, Od.Dim, modifier = Modifier.padding(bottom = 13.dp))
            }
            car.gear?.takeIf { it.isNotBlank() }?.let { T("Gear $it", 18.sp, Od.Dim, FontWeight.Medium) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            car.batteryPct?.let { Charge(Icons.Rounded.Bolt, it, car.evRangeKm, Od.Green) }
            car.fuelPct?.let { Charge(Icons.Rounded.LocalGasStation, it, car.fuelRangeKm, Od.Amber) }
            if (car.batteryPct == null && car.fuelPct == null) T("Waiting for the car", 16.sp, Od.Dim)
        }
    }
}

@Composable
private fun Charge(icon: ImageVector, pct: Float, km: Int?, color: Color) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        T("%.0f%%".format(pct), 20.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        km?.let { T("$it km", 16.sp, Od.Dim) }
    }
    Spacer(Modifier.height(7.dp))
    Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Od.CardHi)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth((pct / 100f).coerceIn(0f, 1f)).clip(CircleShape).background(color))
    }
}

@Composable
private fun ClimateRow(ui: Ui, a: Actions) {
    val c = ui.car.climate
    val t = c.driverTempC ?: c.passengerTempC
    Row(
        Modifier.fillMaxWidth().height(84.dp).clip(Od.Shape).background(Od.Card).clickable { a.climate("open") }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (t == null) {
            Icon(Icons.Rounded.AcUnit, null, tint = Od.Dim, modifier = Modifier.padding(start = 12.dp).size(28.dp))
            T("Climate", 20.sp, weight = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp).weight(1f))
        } else {
            Press(Icons.Rounded.Remove, "Cooler", 34.dp) { a.climate("temp-") }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T("%.1f°".format(t), 30.sp, if (c.on == false) Od.Dim else Od.Text, FontWeight.SemiBold)
                if (c.on == false) T("Off", 14.sp, Od.Dim)
            }
            Press(Icons.Rounded.Add, "Warmer", 34.dp) { a.climate("temp+") }
        }
    }
}

// ---------------------------------------------------------------- all apps

/** Every app, A to Z, with a search. Hold one to put it on the home or in the side bar. */
@Composable
fun CleanApps(ui: Ui, a: Actions) {
    var query by remember { mutableStateOf("") }
    var split by remember { mutableStateOf(SplitOpen.ask) }
    LaunchedEffect(Unit) { SplitOpen.ask = null }
    val shown = remember(ui.apps, query) { ui.apps.filter { query.isBlank() || it.label.contains(query.trim(), true) } }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(168.dp), Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { SearchBox(query, Modifier.fillMaxWidth().padding(bottom = 8.dp)) { query = it } }
            if (query.isBlank()) {
                item { Plain("Split screen", Split) { split = "" } }
                item { Plain("BYD Home", StockHome) { a.toggle("stock_home") } }
            } else if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { T("No app called \"$query\"", 18.sp, Od.Dim, modifier = Modifier.padding(16.dp)) }
            items(shown, key = { it.key }) { app -> CleanAppTile(app, app.key in ui.pinned, a) { split = app.key } }
        }
        split?.let { SplitPicker(ui, it.ifBlank { null }) { split = null } }
    }
}

@Composable
private fun Plain(title: String, look: Look, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Symbol(look, 88.dp)
    Spacer(Modifier.height(9.dp))
    T(title, 16.sp, weight = FontWeight.Medium)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanAppTile(app: AppEntry, pinned: Boolean, a: Actions, onSplit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .combinedClickable(onClick = { a.launch(app) }, onLongClick = { menu = true }).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppPicture(app, 88.dp)
            Spacer(Modifier.height(9.dp))
            T(app.label, 16.sp, weight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 6.dp))
        }
        DropdownMenu(menu, { menu = false }, Modifier.background(Od.CardHi)) {
            Item(Icons.AutoMirrored.Outlined.AddToHomeScreen, "Add to home") { menu = false; a.addAppToHome(app) }
            Item(Icons.Outlined.PushPin, if (pinned) "Remove from the side bar" else "Add to the side bar") { menu = false; a.togglePin(app) }
            Item(Icons.Outlined.VerticalSplit, "Open in split screen") { menu = false; onSplit() }
            Item(Icons.Outlined.Info, "App info") { menu = false; a.appInfo(app) }
        }
    }
}
