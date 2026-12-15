package io.github.opendrive.byd.ui

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.animation.core.*
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.byd.BydTarget
import io.github.opendrive.byd.vehicle.VehicleState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(ui: Ui, a: Actions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // every page is a free board: page 1 the cards, the next ones the apps, all arranged the same way;
    // while arranging, one more empty page waits at the end for anything moved or added there
    val used = (ui.board.maxOfOrNull { it.page } ?: 0) + 1
    val state = rememberPagerState { if (ui.editing) used + 1 else used }
    LaunchedEffect(state.currentPage) { a.homePage(state.currentPage) }
    // a piece moved to another page: that page comes into view
    LaunchedEffect(ui.jumpNonce) { if (ui.jumpNonce > 0) state.animateScrollToPage(ui.jumpPage) }
    val scope = rememberCoroutineScope()
    // driving: a simple view (big map, speed, music) once moving, back to the home after a stop
    var driving by remember { mutableStateOf(false) }
    // only the car's real speed (the demo car is always driving)
    val speed = if (ui.car.source == VehicleState.Source.BYD || DriveTest.on) ui.car.speedKmh ?: 0f else 0f
    LaunchedEffect(speed > 8f, speed < 1f) {
        if (speed > 8f) driving = true
        else if (speed < 1f) { kotlinx.coroutines.delay(20_000); driving = false }
    }
    if (ui.setup.driveView && driving && !ui.editing) { DriveView(ui, a); return@BoxWithConstraints }
    Column(Modifier.fillMaxSize()) {
        // while arranging the board, sideways swipes move pieces instead of turning the page
        HorizontalPager(state, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 28.dp, beyondViewportPageCount = 1, userScrollEnabled = !ui.editing) { i ->
            Board(ui, a, i)
        }
        if (ui.editing) EditBar(ui, a, state.currentPage, state.pageCount) { scope.launch { state.animateScrollToPage(it) } }
        // to arrange the home: press and hold any card, app or empty spot
        else if (state.pageCount > 1) PageDots(state.currentPage, state.pageCount, Modifier.fillMaxWidth().height(28.dp), null)
    }
}

/** The page dots; while arranging, a tap on one turns to that page. */
@Composable
private fun PageDots(now: Int, count: Int, modifier: Modifier, onPick: ((Int) -> Unit)?) =
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val on = i == now
            Box(Modifier.then(if (onPick != null) Modifier.clip(CircleShape).clickable { onPick(i) } else Modifier).padding(horizontal = 4.dp, vertical = 8.dp)) {
                Box(Modifier.size(if (on) 22.dp else if (onPick != null) 12.dp else 8.dp, if (onPick != null) 12.dp else 8.dp).clip(CircleShape).background(if (on) Od.Accent else Od.LineHi))
            }
        }
    }

/**
 * The bar while arranging the home. Nothing chosen: which page this is, Add, Start over and Done.
 * A piece chosen: move it to the page before or after, or remove it.
 */
@Composable
private fun EditBar(ui: Ui, a: Actions, page: Int, pages: Int, onPage: (Int) -> Unit) {
    var chosen by BoardEdit.chosenState
    val piece = ui.board.firstOrNull { it.id == chosen }
    var askReset by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).height(58.dp).clip(RoundedCornerShape(29.dp)).background(Od.CardHi)
            .border(1.dp, Od.LineHi, RoundedCornerShape(29.dp)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (piece == null) {
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                T("Page ${page + 1} of $pages", 16.sp, weight = FontWeight.Medium)
                T("Drag to move  ·  red x to remove  ·  tap one to size it", 14.sp, Od.Dim)
            }
            PageDots(page, pages, Modifier, onPage)
            Spacer(Modifier.width(12.dp))
            BarButton(Icons.Outlined.Add, "Add") { a.boardAdd() }
            BarButton(Icons.Outlined.RestartAlt, "Start over") { askReset = true }
        } else {
            T("Chosen", 16.sp, Od.Dim, modifier = Modifier.padding(start = 12.dp, end = 8.dp))
            // size in one tap: a step smaller or bigger (it moves over if it would cover something)
            fun resize(d: Int) {
                val others = ui.board.filter { it.page == piece.page && it.id != piece.id }
                val nw = (piece.w + d).coerceIn(1, BOARD_COLS); val nh = (piece.h + d).coerceIn(1, BOARD_ROWS)
                val t = piece.copy(w = nw, h = nh, x = piece.x.coerceAtMost(BOARD_COLS - nw), y = piece.y.coerceAtMost(BOARD_ROWS - nh))
                (if (others.none { it.overlaps(t) }) t else BoardItem.nearest(others, t))?.let { a.boardUpdate(it) }
            }
            BarButton(Icons.Outlined.Remove, "Smaller") { resize(-1) }
            BarButton(Icons.Outlined.Add, "Bigger") { resize(1) }
            if (piece.page > 0) BarButton(Icons.Outlined.ChevronLeft, "To page ${piece.page}") { a.boardMovePage(piece.id, -1); chosen = null }
            BarButton(Icons.Outlined.ChevronRight, "To page ${piece.page + 2}") { a.boardMovePage(piece.id, 1); chosen = null }
            BarButton(Icons.Outlined.DeleteOutline, "Remove", Od.Red) { a.boardRemove(piece.id); chosen = null }
            Spacer(Modifier.weight(1f))
            BarButton(Icons.Outlined.Close, "Let go") { chosen = null }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.clip(CircleShape).background(Od.Accent).clickable { chosen = null; a.boardEdit(false) }.padding(horizontal = 22.dp, vertical = 10.dp),
        ) { T("Done", 16.sp, Od.OnAccent, FontWeight.SemiBold) }
    }
    if (askReset) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askReset = false },
        title = { T("Start over?", 22.sp, weight = FontWeight.Medium) },
        text = { T("Every page goes back to how OpenDrive comes: drive and map, then the car's utilities. Apps you added are taken off the home (they stay in Apps).", 16.sp, Od.Dim, lines = 5) },
        confirmButton = { androidx.compose.material3.TextButton({ askReset = false; chosen = null; a.boardReset() }) { T("Start over", 16.sp, Od.Red) } },
        dismissButton = { androidx.compose.material3.TextButton({ askReset = false }) { T("Cancel", 16.sp) } },
        containerColor = Od.CardHi,
    )
}

/** The automatic test: the demo car's speed counts as real, to see the driving view. */
object DriveTest { var on by mutableStateOf(false) }

/** While driving: a big map with the speed and the music beside it, nothing else to read. */
@Composable
private fun DriveView(ui: Ui, a: Actions) = Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Column(Modifier.weight(.36f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SpeedCard(ui, Modifier.weight(1f).fillMaxWidth(), null)
        MediaCard(ui, a, Modifier.weight(1.3f).fillMaxWidth())
    }
    MapCard(ui, a, Modifier.weight(.64f).fillMaxHeight(), false)
}

/** One page of apps: a fixed grid, so icons line up from page to page. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AppPage(apps: List<io.github.opendrive.byd.apps.AppEntry>, cols: Int, rows: Int, ui: Ui, a: Actions) {
    Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (c in 0 until cols) {
                    val app = apps.getOrNull(r * cols + c)
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (app != null) Column(
                            Modifier.clip(RoundedCornerShape(20.dp))
                                .combinedClickable(onClick = { a.launch(app) }, onLongClick = { a.togglePin(app) })
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(app.icon, null, Modifier.size(72.dp))
                            Spacer(Modifier.height(8.dp))
                            T(app.label, 14.sp, Od.Text, modifier = Modifier.widthIn(max = 120.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dashboard(ui: Ui, a: Actions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // always one screen, never scrolling: with less room (larger screen size, smaller screen)
    // the tiles go to three or two columns and the gaps get smaller instead
    val gap = if (maxHeight < 420.dp || maxWidth < 980.dp) 14.dp else 20.dp
    val cols = when { maxWidth >= 980.dp -> 4; maxWidth >= 700.dp -> 3; else -> 2 }
    val driveWidth = (maxWidth * .37f).coerceIn(240.dp, 420.dp)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        DriveCard(ui.car, Modifier.width(driveWidth).fillMaxHeight().clickable { a.go(Page.CAR) })
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
            // messages need notification access, which BYD blocks; without it the card stays hidden
            val messages = ui.setup.showMessages && ui.setup.notifications && cols == 4
            val cards = ui.setup.showMedia || messages
            if (cards) Row(Modifier.fillMaxWidth().weight(1.05f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (ui.setup.showMedia) MediaCard(ui, a, Modifier.weight(1.35f).fillMaxHeight())
                if (messages) MessagesCard(ui, Modifier.weight(1f).fillMaxHeight())
            }
            QuickTiles(ui, a, if (cards) 2 else 3, cols, gap, Modifier.fillMaxWidth().weight(if (cards) 1f else 3f))
        }
    }
}

// ---------------------------------------------------------------- drive

@Composable
internal fun DriveCard(car: VehicleState, modifier: Modifier) = BoxWithConstraints(modifier) {
    // a short card (large screen size) gets smaller margins and numbers, and the gear as a badge
    val small = maxHeight < 340.dp
    Panel(Modifier.fillMaxSize(), pad = if (small) 18.dp else 28.dp) {
      BoxWithConstraints(Modifier.fillMaxSize()) {
        val tight = maxHeight < 430.dp
        val footer = maxHeight >= 360.dp
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("Drive", Modifier.weight(1f))
                SourceTag(car.source)
            }
            Spacer(Modifier.weight(.6f))
            Row(verticalAlignment = Alignment.Bottom) {
                T("%.0f".format(car.speedKmh ?: 0f), if (small) 50.sp else if (tight) 64.sp else 92.sp, weight = FontWeight.ExtraLight, spacing = (-3).sp)
                Spacer(Modifier.width(10.dp))
                T("km/h", 18.sp, Od.Dim, modifier = Modifier.padding(bottom = if (small) 9.dp else if (tight) 12.dp else 18.dp))
                if (small) car.gear?.takeIf { it.isNotBlank() }?.let { g ->
                    Spacer(Modifier.width(14.dp))
                    Box(
                        Modifier.padding(bottom = 8.dp).size(34.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (g == "R") Od.Red else Od.Accent),
                        contentAlignment = Alignment.Center,
                    ) { T(g, 16.sp, Od.OnAccent, FontWeight.SemiBold) }
                }
            }
            if (!small) {
                Spacer(Modifier.height(if (tight) 8.dp else 14.dp))
                GearRow(car.gear)
            }
            // this drive, counted by OpenDrive from the car's speed
            car.trip?.let { t ->
                Spacer(Modifier.height(if (small) 6.dp else 10.dp))
                val parts = listOf("%.1f km".format(t.km), "${t.minutes} min") +
                    (if (t.avgKmh > 0) listOf("avg %.0f km/h".format(t.avgKmh)) else emptyList())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Caption("Trip", color = Od.Accent)
                    Spacer(Modifier.width(10.dp))
                    T(parts.joinToString("  ·  "), 14.sp, Od.Dim)
                }
            }
            Spacer(Modifier.weight(1f))
            car.batteryPct?.let { Level("Battery", it, car.evRangeKm, Od.Green); Spacer(Modifier.height(if (small) 4.dp else if (tight) 8.dp else 16.dp)) }
            car.fuelPct?.let { Level("Fuel", it, car.fuelRangeKm, Od.Amber); Spacer(Modifier.height(if (small) 0.dp else if (tight) 8.dp else 16.dp)) }
            if (footer) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Od.Line))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Caption("Total range")
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        T(car.totalRangeKm?.toString() ?: "—", if (tight) 30.sp else 40.sp, weight = FontWeight.Light)
                        T(" km", 16.sp, Od.Dim, modifier = Modifier.padding(bottom = 7.dp))
                    }
                }
                car.odometerKm?.let {
                    Column(horizontalAlignment = Alignment.End) {
                        Caption("Odometer")
                        Spacer(Modifier.height(4.dp))
                        T("%,d km".format(Locale.ENGLISH, it), 18.sp, Od.Dim)
                    }
                }
            }
            }
        }
      }
    }
}

@Composable
private fun SourceTag(s: VehicleState.Source) {
    val (txt, col) = when (s) {
        VehicleState.Source.BYD -> "Live" to Od.Green
        VehicleState.Source.DEMO -> "Demo" to Od.Amber
        VehicleState.Source.NONE -> "No data" to Od.Faint
    }
    Row(
        Modifier.clip(CircleShape).background(col.copy(alpha = .12f)).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(7.dp))
        T(txt, 12.sp, col, FontWeight.SemiBold)
    }
}

@Composable
private fun GearRow(gear: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("P", "R", "N", "D").forEach { g ->
            val on = g == gear
            val bg by animateColorAsState(if (on) (if (g == "R") Od.Red else Od.Accent) else Od.CardHi, label = "gear")
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) {
                T(g, 18.sp, if (on) Od.OnAccent else Od.Faint, FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Level(label: String, pct: Float, rangeKm: Int?, color: Color) {
    val p by animateFloatAsState((pct / 100f).coerceIn(0f, 1f), label = "level")
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            T(label, 15.sp, Od.Dim, modifier = Modifier.weight(1f))
            T("%.0f%%".format(pct), 22.sp, weight = FontWeight.Light)
            rangeKm?.let { T("  ·  $it km", 15.sp, Od.Dim, modifier = Modifier.padding(bottom = 2.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Od.CardHi)) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(p).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = .55f), color))),
            )
        }
    }
}

// ---------------------------------------------------------------- media

/**
 * Music: the album cover fills the card behind a dark fade, with the song, the artist, the app
 * that plays it, moving sound bars while it plays, and large buttons easy to hit while driving.
 */
@Composable
internal fun MediaCard(ui: Ui, a: Actions, modifier: Modifier) = BoxWithConstraints(modifier) {
    val m = ui.media
    val shape = RoundedCornerShape(Od.Radius)
    val app = remember(m.appPackage, ui.apps) { ui.apps.firstOrNull { it.packageName == m.appPackage } }
    val art = remember(m.art) { m.art?.asImageBitmap() }
    val small = maxHeight < 230.dp || maxWidth < 360.dp
    val btn = if (small) 48.dp else 60.dp
    Box(Modifier.fillMaxSize().clip(shape).clickable { a.openMedia(m.appPackage) }) {
        // the cover, or a deep colour wash when there is none
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Od.Accent, lerpColor(Od.Accent, Color.Black, if (Od.light) .30f else .55f)))))
        // a fade so the words read well: deeper over a cover, light over the plain colour
        val fade = if (art != null) listOf(.20f, .45f, .80f) else listOf(0f, .08f, .30f)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(fade.map { Color.Black.copy(alpha = it) })))
        Column(Modifier.fillMaxSize().padding(if (small) 16.dp else 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(CircleShape).background(Color.White.copy(alpha = .16f)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (app != null) Image(app.icon, null, Modifier.size(18.dp)) else Icon(Icons.Outlined.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    T(app?.label ?: "Music", 13.sp, Color.White, FontWeight.Medium)
                }
                Spacer(Modifier.weight(1f))
                if (m.playing) SoundBars(Modifier.height(22.dp).width(30.dp))
            }
            Spacer(Modifier.weight(1f))
            T(m.title ?: if (m.playing) "Playing" else "Nothing playing", if (small) 22.sp else 30.sp, Color.White, FontWeight.SemiBold, lines = 2)
            T(m.artist?.takeIf { it.isNotBlank() && !it.startsWith("[") } ?: if (m.title == null) "Tap to open the music" else "", if (small) 14.sp else 17.sp, Color.White.copy(alpha = .75f))
            Spacer(Modifier.height(if (small) 10.dp else 18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (small) 10.dp else 18.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.SkipPrevious, btn, Color.White.copy(alpha = .16f), Color.White) { a.previous() }
                RoundButton(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, btn + 12.dp, Color.White, Color(0xFF101418)) { a.playPause() }
                RoundButton(Icons.Rounded.SkipNext, btn, Color.White.copy(alpha = .16f), Color.White) { a.next() }
            }
        }
    }
}

/** Four bars bouncing to show sound is playing. */
@Composable
private fun SoundBars(modifier: Modifier) {
    // a few steps a second, not a smooth animation: a car's screen would otherwise redraw everything
    // 60 times a second for as long as music plays, which slows the whole screen down
    var step by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(180); step++ } }
    val pattern = remember { listOf(floatArrayOf(.35f, .8f, .55f, 1f, .45f, .7f), floatArrayOf(.9f, .4f, .75f, .3f, 1f, .55f), floatArrayOf(.5f, 1f, .35f, .7f, .6f, .9f), floatArrayOf(.75f, .55f, 1f, .45f, .3f, .8f)) }
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width / 7f
        pattern.forEachIndexed { i, p ->
            val bh = size.height * p[step % p.size]
            drawRoundRect(Color.White, androidx.compose.ui.geometry.Offset(i * 2 * w, size.height - bh), androidx.compose.ui.geometry.Size(w, bh), androidx.compose.ui.geometry.CornerRadius(w / 2, w / 2))
        }
    }
}

@Composable
fun RoundButton(icon: ImageVector, size: Dp, bg: Color, tint: Color = Od.Text, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * .5f))
    }
}

@Composable
fun Pill(text: String, filled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(if (filled) Od.Accent else Od.CardHi)
            .clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
    ) { T(text, 15.sp, if (filled) Od.OnAccent else Od.Text, FontWeight.SemiBold) }
}

// ---------------------------------------------------------------- messages

@Composable
internal fun MessagesCard(ui: Ui, modifier: Modifier) {
    Panel(modifier, pad = 26.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("Messages", Modifier.weight(1f))
                if (ui.notices.isNotEmpty()) T(ui.notices.size.toString(), 13.sp, Od.Accent, FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
            if (ui.notices.isEmpty()) {
                Spacer(Modifier.weight(1f))
                Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Od.Faint, modifier = Modifier.size(34.dp).align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(10.dp))
                T("No new messages", 16.sp, Od.Dim, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.weight(1f))
            } else {
                ui.notices.take(3).forEachIndexed { i, n ->
                    if (i > 0) Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(Od.Line))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(n.title, 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        T(SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(n.time)), 13.sp, Od.Faint)
                    }
                    T(n.text, 14.sp, Od.Dim, lines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the car's own apps

/** Live detail under a tile: temperature for climate, charge for energy... */
internal fun detail(p: Pin, ui: Ui): String {
    if (p !is Pin.Car) return "App"
    val car = ui.car
    val c = car.climate
    return when (p.t) {
        BydTarget.WIFI -> "Networks"
        BydTarget.BLUETOOTH -> ui.phone ?: "Devices"
        BydTarget.SOUND -> "Volume & sound"
        BydTarget.DISPLAY -> "Brightness"
        BydTarget.CLIMATE -> if (c.driverTempC != null) "%.1f°".format(c.driverTempC) + (c.fanLevel?.let { "  ·  Fan $it" } ?: "") else "Air conditioning"
        BydTarget.ENERGY -> car.batteryPct?.let { "%.0f%%".format(it) + (car.evRangeKm?.let { r -> "  ·  $r km" } ?: "") } ?: "Consumption & charging"
        BydTarget.VEHICLE -> "Car settings"
        BydTarget.SETTINGS -> "The car's settings"
        BydTarget.PHONE -> ui.phone ?: "Calls & contacts"
        BydTarget.MUSIC -> ui.media.title ?: "The car's music"
        BydTarget.RADIO -> "FM & AM"
        BydTarget.NAVIGATION -> "Navigation"
        BydTarget.CAMERA -> "Around the car"
    }
}

@Composable
private fun QuickTiles(ui: Ui, a: Actions, rows: Int, cols: Int, gap: Dp, modifier: Modifier) {
    val slots = (0 until rows * cols).map { ui.tiles.getOrNull(it)?.takeIf { p -> ui.available(p) } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        slots.chunked(cols).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEachIndexed { c, p ->
                    val i = r * cols + c
                    QuickTile(p, if (p != null) detail(p, ui) else "", Modifier.weight(1f).fillMaxHeight(),
                        onClick = { if (p != null) a.open(p) else a.editTile(i) },
                        onLongClick = { a.editTile(i) })
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun QuickTile(p: Pin?, sub: String, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    if (p == null) {
        Box(
            modifier.clip(shape).then(if (Od.simple || Od.backdrop == 3) Modifier.background(Od.Card.copy(alpha = .55f)) else Modifier.border(1.5.dp, Od.Line, shape)).combinedClickable(onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Add, null, tint = Od.Faint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                T("Add", 16.sp, Od.Faint)
            }
        }
        return
    }
    Box(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(lerpColor(Od.Card, Color.White, .025f), Od.Card)))
            .border(1.dp, Od.Line, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // icon beside the name, so the name has the whole width and never meets the icon;
        // the small second line only where the tile is wide enough for it
        BoxWithConstraints(Modifier.align(Alignment.CenterStart)) {
            val wide = maxWidth >= 200.dp
            Row(verticalAlignment = Alignment.CenterVertically) {
                PinIcon(p, if (wide) 40.dp else 34.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    T(p.title, 17.sp, weight = FontWeight.Medium)
                    if (wide) T(sub, 13.sp, Od.Dim)
                }
            }
        }
    }
}
