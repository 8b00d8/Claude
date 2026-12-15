package io.github.opendrive.byd.ui

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.SensorDoor
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The home screen is a free board: a 12 x 8 grid where every piece (OpenDrive's cards, a clock, a
 * shortcut to any app or car window, or any app's own Android widget) can sit anywhere at any size.
 */
const val BOARD_COLS = 12
const val BOARD_ROWS = 8

/** One piece on the board. [kind]: "drive", "media", "messages", "clock", "pin:KEY" or "widget:ID". */
data class BoardItem(val id: Int, val kind: String, val x: Int, val y: Int, val w: Int, val h: Int, val page: Int = 0) {
    fun json() = JSONObject().put("i", id).put("k", kind).put("x", x).put("y", y).put("w", w).put("h", h).put("p", page)
    fun overlaps(o: BoardItem) = page == o.page && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h

    companion object {
        fun list(s: String?): List<BoardItem>? = s?.let {
            runCatching {
                val a = JSONArray(it)
                (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    BoardItem(o.getInt("i"), o.getString("k"), o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"), o.optInt("p", 0))
                }
            }.getOrNull()
        }
        fun save(l: List<BoardItem>) = JSONArray(l.map { it.json() }).toString()

        /**
         * The first layout. Page 1: the drive card (speed) and a big live map. Page 2: the car's
         * utilities: music, battery, the car, the trip and one-tap climate, phone and camera.
         * Apps live in Apps; any of them can be added to a page of their own.
         */
        @Suppress("UNUSED_PARAMETER")
        fun defaults(tiles: List<String>): List<BoardItem> = listOf(
            BoardItem(1, "drive", 0, 0, 4, 8),
            BoardItem(2, "map", 4, 0, 8, 8),
            BoardItem(3, "media", 0, 0, 6, 5, 1),
            BoardItem(4, "energy", 6, 0, 3, 5, 1),
            BoardItem(5, "car", 9, 0, 3, 5, 1),
            BoardItem(6, "trip", 0, 5, 6, 3, 1),
            BoardItem(7, "pin:byd:CLIMATE", 6, 5, 2, 3, 1),
            BoardItem(8, "pin:byd:PHONE", 8, 5, 2, 3, 1),
            BoardItem(9, "pin:byd:CAMERA", 10, 5, 2, 3, 1),
        )

        /** The size an OpenDrive card starts at on the board. */
        fun cardSize(k: String): Pair<Int, Int> = when (k) {
            "clock" -> 3 to 3; "drive" -> 4 to 8; "media" -> 5 to 4
            "speed" -> 4 to 5; "energy" -> 4 to 4; "flow" -> 5 to 4; "car" -> 4 to 5; "trip" -> 6 to 2; "nav" -> 5 to 4; "map" -> 6 to 5
            else -> 4 to 4
        }

        /** Pieces shown as an empty "Add" tile: a new widget may take their place. */
        val empty = mutableSetOf<Int>()

        /** App icons on the pages after the first: 2 x 2 each, six across and four down. */
        const val APP_W = 2
        const val APP_H = 2

        /** Adds [keys] as app icons after the last piece of the app pages, opening new pages as they fill. */
        fun addApps(items: List<BoardItem>, keys: List<String>): List<BoardItem> {
            val out = items.toMutableList()
            var id = (out.maxOfOrNull { it.id } ?: 0) + 1
            var page = maxOf(1, out.maxOfOrNull { it.page } ?: 1)
            for (k in keys) {
                var spot = freeSpot(out, APP_W, APP_H, page)
                if (spot == null) { page++; spot = 0 to 0 }
                out += BoardItem(id++, "app:$k", spot.first, spot.second, APP_W, APP_H, page)
            }
            return out
        }

        /**
         * Where [t] lands when its spot is taken: swapped with the one piece in the way (that piece goes
         * where [from] was), else the free spot nearest to where it was dropped. Null when the page is full.
         */
        fun landing(items: List<BoardItem>, from: BoardItem, t: BoardItem): List<BoardItem>? {
            val others = items.filter { it.page == t.page && it.id != t.id }
            if (others.none { it.overlaps(t) }) return listOf(t)
            val hit = others.filter { it.overlaps(t) }
            if (hit.size == 1 && from.page == t.page) {
                val o = hit[0]
                val moved = o.copy(x = from.x.coerceAtMost(BOARD_COLS - o.w), y = from.y.coerceAtMost(BOARD_ROWS - o.h))
                if (!moved.overlaps(t) && (others - o).none { it.overlaps(moved) }) return listOf(moved, t)
            }
            return nearest(others, t)?.let { listOf(it) }
        }

        /** The free spot for [t] closest to where it is, on its page. */
        fun nearest(others: List<BoardItem>, t: BoardItem): BoardItem? {
            var best: BoardItem? = null; var bestD = Int.MAX_VALUE
            for (y in 0..BOARD_ROWS - t.h) for (x in 0..BOARD_COLS - t.w) {
                val c = t.copy(x = x, y = y)
                if (others.any { it.overlaps(c) }) continue
                val d = (x - t.x) * (x - t.x) + (y - t.y) * (y - t.y)
                if (d < bestD) { bestD = d; best = c }
            }
            return best
        }

        /** Where a new [w] x [h] piece fits on [page] without covering anything (top-left first), or null. */
        fun freeSpot(items: List<BoardItem>, w: Int, h: Int, page: Int = 0): Pair<Int, Int>? {
            for (y in 0..BOARD_ROWS - h) for (x in 0..BOARD_COLS - w) {
                val t = BoardItem(0, "", x, y, w, h, page)
                if (items.none { it.overlaps(t) }) return x to y
            }
            return null
        }
    }
}

/** Hosts other apps' widgets (Google Maps, clocks, music...), as every launcher does. */
object Widgets {
    private const val HOST_ID = 0x0DB0
    private var host: AppWidgetHost? = null

    fun host(c: Context): AppWidgetHost = host ?: AppWidgetHost(c.applicationContext, HOST_ID).also { host = it }
    fun manager(c: Context): AppWidgetManager = AppWidgetManager.getInstance(c)

    /** Every widget the installed apps offer, by name. */
    fun providers(c: Context): List<AppWidgetProviderInfo> = runCatching {
        manager(c).installedProviders
            // widgets their app asks launchers not to list
            .filter { android.os.Build.VERSION.SDK_INT < 28 || (it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER) == 0 }
            .sortedBy { runCatching { it.loadLabel(c.packageManager) }.getOrNull().orEmpty().lowercase() }
    }.getOrDefault(emptyList())

    fun view(c: Context, id: Int): View {
        val info = manager(c).getAppWidgetInfo(id)
            ?: return TextView(c).apply { text = "This widget's app is gone. Long-press to remove it." }
        return host(c).createView(c, id, info).apply { setPadding(0, 0, 0, 0) }
    }

    /** A widget's own minimum size, in board cells (a cell is about 98 x 70). */
    fun cells(c: Context, info: AppWidgetProviderInfo): Pair<Int, Int> {
        val d = c.resources.displayMetrics.density
        val w = ceil(info.minWidth / d / 98f).toInt().coerceIn(2, BOARD_COLS)
        val h = ceil(info.minHeight / d / 70f).toInt().coerceIn(2, BOARD_ROWS)
        return w to h
    }
}

private val GAP = 16.dp

/**
 * The board. Normally everything simply works (tap to open). While arranging, a faint grid shows
 * where pieces can go: drag a piece and a frame shows where it will land (red where it would cover
 * another one, and then it goes back). Tap a piece to choose it: the bar under the home moves it to
 * another page or removes it, and the handle on its corner sizes it.
 */
@Composable
fun Board(ui: Ui, a: Actions, page: Int = 0) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val cellW = (maxWidth + GAP) / BOARD_COLS
    val cellH = (maxHeight + GAP) / BOARD_ROWS
    var chosen by BoardEdit.chosenState
    var preview by remember { mutableStateOf<Pair<BoardItem, Boolean>?>(null) }
    LaunchedEffect(ui.editing) { if (!ui.editing) { chosen = null; preview = null } }
    val mine = ui.board.filter { it.page == page }
    // empty space: press and hold to start arranging; a tap while arranging lets go of the chosen piece
    Box(Modifier.fillMaxSize().pointerInput(ui.editing) {
        detectTapGestures(onTap = { chosen = null }, onLongPress = { a.boardEdit(true) })
    })
    if (ui.editing) {
        // the grid the pieces snap to
        val dot = Od.Text.copy(alpha = .14f)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val cw = cellW.toPx(); val ch = cellH.toPx(); val g = GAP.toPx()
            for (x in 0 until BOARD_COLS) for (y in 0 until BOARD_ROWS)
                drawRoundRect(dot, androidx.compose.ui.geometry.Offset(x * cw, y * ch),
                    androidx.compose.ui.geometry.Size(cw - g, ch - g), androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        // where the piece being moved or sized will land
        preview?.let { (t, ok) ->
            val c = if (ok) Od.Accent else Od.Red
            Box(Modifier.offset(cellW * t.x, cellH * t.y).size(cellW * t.w - GAP, cellH * t.h - GAP)
                .clip(RoundedCornerShape(Od.Radius)).background(c.copy(alpha = .18f)).border(2.dp, c, RoundedCornerShape(Od.Radius)))
        }
    }
    // the chosen piece last, so its bar sits above the others
    for (item in mine.sortedBy { it.id == chosen }) key(item.id) {
        Placed(item, mine, cellW, cellH, ui.editing, item.id == chosen, page, a,
            onChoose = { chosen = item.id }, onPreview = { preview = it }) { Piece(item, ui, a) }
    }
    if (mine.isEmpty() && !ui.editing) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        T("This page is empty", 22.sp, Od.Dim)
        Spacer(Modifier.height(12.dp))
        Pill("Add something") { a.boardEdit(true); a.boardAdd() }
    }
}

@Composable
private fun Placed(
    item: BoardItem, mine: List<BoardItem>, cellW: Dp, cellH: Dp, editing: Boolean, chosen: Boolean, page: Int, a: Actions,
    onChoose: () -> Unit, onPreview: (Pair<BoardItem, Boolean>?) -> Unit, content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val cw = with(density) { cellW.toPx() }
    val ch = with(density) { cellH.toPx() }
    var drag by remember(item) { mutableStateOf(Offset.Zero) }
    var grow by remember(item) { mutableStateOf(Offset.Zero) }
    var moving by remember { mutableStateOf(false) }
    val others = mine.filter { it.id != item.id }
    fun fits(t: BoardItem) = others.none { it.overlaps(t) }
    // dropped on another piece: they swap places, or it moves to the nearest free spot (never just goes back)
    fun land(t: BoardItem) = BoardItem.landing(mine, item, t)?.forEach { a.boardUpdate(it) }
    fun moved() = item.copy(
        x = (item.x + drag.x / cw).roundToInt().coerceIn(0, BOARD_COLS - item.w),
        y = (item.y + drag.y / ch).roundToInt().coerceIn(0, BOARD_ROWS - item.h),
    )
    fun sized() = item.copy(
        w = (item.w + grow.x / cw).roundToInt().coerceIn(1, BOARD_COLS - item.x),
        h = (item.h + grow.y / ch).roundToInt().coerceIn(1, BOARD_ROWS - item.y),
    )
    val w = (cellW * item.w + with(density) { grow.x.toDp() } - GAP).coerceAtLeast(cellW - GAP)
    val h = (cellH * item.h + with(density) { grow.y.toDp() } - GAP).coerceAtLeast(cellH - GAP)
    val shape = RoundedCornerShape(Od.Radius)
    val lift by androidx.compose.animation.core.animateFloatAsState(if (moving) 1.03f else 1f, label = "lift")
    Box(
        Modifier.offset { IntOffset((item.x * cw + drag.x).roundToInt(), (item.y * ch + drag.y).roundToInt()) }
            .size(w, h)
            .graphicsLayer { scaleX = lift; scaleY = lift; alpha = if (moving) .9f else 1f }
            // press and hold the piece (whatever it is, a widget too) to arrange the home with it chosen
            .then(if (editing) Modifier else Modifier.pointerInput(item.id) { holdToEdit { onChoose(); a.boardEdit(true) } }),
    ) {
        content()
        if (editing) {
            // the whole piece: tap to choose it, drag to move it
            Box(
                Modifier.matchParentSize().clip(shape)
                    .background(if (chosen) Od.Accent.copy(alpha = .10f) else Color.Black.copy(alpha = .12f))
                    .border(if (chosen) 3.dp else 1.5.dp, if (chosen) Od.Accent else Od.Text.copy(alpha = .35f), shape)
                    .pointerInput(item) { detectTapGestures(onTap = { onChoose() }) }
                    .pointerInput(item, mine) {
                        detectDragGestures(
                            onDragStart = { moving = true; onChoose() },
                            onDragEnd = {
                                land(moved())
                                drag = Offset.Zero; moving = false; onPreview(null)
                            },
                            onDragCancel = { drag = Offset.Zero; moving = false; onPreview(null) },
                        ) { c, d -> c.consume(); drag += d; val t = moved(); onPreview(t to (BoardItem.landing(mine, item, t) != null)) }
                    },
            )
            // remove: the round x on its corner, one tap
            if (!moving) Box(
                Modifier.align(Alignment.TopStart).offset((-10).dp, (-10).dp).size(44.dp).clip(CircleShape)
                    .clickable { a.boardRemove(item.id) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(30.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Od.Red), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, "Remove", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            if (chosen && !moving) {
                // its size: drag the corner
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp).size(44.dp)
                        .pointerInput(item, mine) {
                            detectDragGestures(
                                onDragEnd = {
                                    val t = sized()
                                    if (fits(t)) a.boardUpdate(t) else BoardItem.nearest(others, t)?.let { a.boardUpdate(it) }
                                    grow = Offset.Zero; onPreview(null)
                                },
                                onDragCancel = { grow = Offset.Zero; onPreview(null) },
                            ) { c, d -> c.consume(); grow += d; val t = sized(); onPreview(t to fits(t)) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(30.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.OpenInFull, "Size", tint = Color.Black, modifier = Modifier.size(16.dp).rotate(90f))
                    }
                }
            }
        }
    }
}

/**
 * Press and hold, seen before the piece itself sees the touch, so it works over buttons and other
 * apps' widgets alike: after the hold, the rest of the touch is kept from the piece (no tap follows).
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.holdToEdit(onHold: () -> Unit) {
    val initial = androidx.compose.ui.input.pointer.PointerEventPass.Initial
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = initial)
        val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val e = awaitPointerEvent(initial)
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            true
        }
        if (ended == null) {
            onHold()
            while (true) {
                val e = awaitPointerEvent(initial)
                e.changes.forEach { it.consume() }
                if (e.changes.none { it.pressed }) break
            }
        }
    }
}

/** The piece chosen while arranging (its controls are in the bar under the home). */
object BoardEdit { val chosenState = mutableStateOf<Int?>(null) }

/** A button in the arranging bar: an icon and a short word. */
@Composable
fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color = Od.Text, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        T(label, 15.sp, tint, FontWeight.Medium)
    }
}

@Composable
private fun Piece(item: BoardItem, ui: Ui, a: Actions) {
    val fill = Modifier.fillMaxSize()
    val k = item.kind
    when {
        k == "drive" -> DriveCard(ui.car, if (ui.editing) fill else fill.clickable { a.go(Page.CAR) })
        k == "media" -> MediaCard(ui, a, fill)
        k == "messages" -> MessagesCard(ui, fill)
        k == "clock" -> ClockCard(ui, fill)
        k == "speed" -> SpeedCard(ui, fill, if (ui.editing) null else ({ a.go(Page.CAR) }))
        k == "energy" -> EnergyCard(ui, fill, if (ui.editing) null else ({ a.go(Page.ENERGY) }))
        k == "flow" -> FlowCard(ui, fill, if (ui.editing) null else ({ a.go(Page.ENERGY) }))
        k == "car" -> CarCard(ui, fill, if (ui.editing) null else ({ a.go(Page.CAR) }))
        k == "trip" -> TripCard(ui, fill, if (ui.editing) null else ({ a.go(Page.TRIPS) }))
        k == "nav" -> NavCard(ui, a, fill, ui.editing)
        k == "map" -> MapCard(ui, a, fill, ui.editing)
        k.startsWith("pin:") -> {
            val p = Pin.of(k.removePrefix("pin:"), ui.apps.associateBy { it.key })?.takeIf { ui.available(it) }
            if (p == null) BoardItem.empty += item.id else BoardItem.empty -= item.id
            if (p == null) QuickTile(null, "", fill, onClick = { a.boardEdit(true) }, onLongClick = { a.boardEdit(true) })
            else QuickTile(p, detail(p, ui), fill, onClick = { a.open(p) }, onLongClick = { a.boardEdit(true) })
        }
        k.startsWith("widget:") -> k.removePrefix("widget:").toIntOrNull()?.let { WidgetPiece(it, fill) }
        k.startsWith("app:") -> ui.apps.firstOrNull { it.key == k.removePrefix("app:") }?.let { AppIcon(it, ui, a, fill) }
    }
}

/** An app on the home, as a large icon with its name; press and hold to arrange the page. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AppIcon(app: io.github.opendrive.byd.apps.AppEntry, ui: Ui, a: Actions, modifier: Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    val icon = (minOf(maxWidth, maxHeight) * .58f).coerceIn(40.dp, 110.dp)
    val nameW = maxWidth - 8.dp
    Column(
        Modifier.clip(RoundedCornerShape(22.dp))
            .then(if (ui.editing) Modifier else Modifier.combinedClickable(onClick = { a.launch(app) }, onLongClick = { a.boardEdit(true) }))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Image(app.icon, null, Modifier.size(icon))
        Spacer(Modifier.height(6.dp))
        T(app.label, 14.sp, Od.Text, modifier = Modifier.widthIn(max = nameW))
    }
}

/** Another app's own widget, live, at the size of its piece. */
@Composable
internal fun WidgetPiece(id: Int, modifier: Modifier) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(Od.Radius)
    Box(modifier.clip(shape).background(Od.Card).border(1.dp, Od.Line, shape)) {
        AndroidView(
            factory = { Widgets.view(it, id) },
            modifier = Modifier.fillMaxSize().onSizeChanged { s ->
                // tell the widget its real size so it lays itself out to fit
                val d = ctx.resources.displayMetrics.density
                val w = (s.width / d).toInt(); val h = (s.height / d).toInt()
                runCatching {
                    (Widgets.manager(ctx)).updateAppWidgetOptions(id, android.os.Bundle().apply {
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
                    })
                }
            },
        )
    }
}

/** A clock: the time as large as the piece allows, the date and the outside temperature. */
@Composable
internal fun ClockCard(ui: Ui, modifier: Modifier) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    val h24 = ui.setup.clock24
    Panel(modifier, pad = 16.dp) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val big = minOf(maxWidth.value * .30f, maxHeight.value * .46f).coerceAtLeast(18f)
            val showDate = maxHeight > 90.dp
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T(SimpleDateFormat(if (h24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now)), big.sp, weight = FontWeight.ExtraLight, spacing = (-1).sp)
                if (showDate) {
                    val date = SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(Date(now))
                    T(date + (ui.weather?.let { "  ·  %.0f° %s".format(it.tempC, it.words) } ?: ui.car.outsideTempC?.let { "  ·  %.0f°".format(it) } ?: ""), (big * .2f).coerceIn(12f, 20f).sp, Od.Dim)
                }
            }
        }
    }
}

/** One widget offered in the picker, with a readable name and its app. */
private class Offer(val info: AppWidgetProviderInfo, val name: String, val app: String, val w: Int, val h: Int)

/**
 * What can be added to the home: OpenDrive's own cards, a shortcut, or any app's widget. Widgets
 * are grouped by app, with each widget's own preview picture and a readable name.
 */
@Composable
fun AddToHome(
    ui: Ui,
    providers: List<AppWidgetProviderInfo>,
    onCard: (String) -> Unit,
    onShortcut: () -> Unit,
    onWidget: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val icons = remember(ui.apps) { ui.apps.associateBy { it.packageName } }
    val groups = remember(providers) {
        providers.map { p ->
            val (w, h) = Widgets.cells(ctx, p)
            Offer(p, Names.widget(ctx, p), Names.app(ctx, p.provider.packageName), w, h)
        }.groupBy { it.app }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Panel(Modifier.fillMaxWidth(.92f).fillMaxHeight(.9f), color = Od.CardHi, pad = 0.dp) {
            Row(Modifier.fillMaxSize()) {
                // left: OpenDrive's own cards and a shortcut
                Column(Modifier.width(320.dp).fillMaxHeight().background(Od.Card).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T("Add to home", 26.sp, weight = FontWeight.Medium)
                    T("Then drag it where you want it and pull its corner to size it", 14.sp, Od.Dim, lines = 3)
                    Spacer(Modifier.height(8.dp))
                    Caption("OpenDrive")
                    val cards = listOf(
                        Triple("drive", "Drive", Icons.Outlined.DirectionsCar), Triple("speed", "Speed", Icons.Outlined.Speed),
                        Triple("energy", "Battery and fuel", Icons.Outlined.BatteryChargingFull),
                        Triple("flow", "Power flow: what drives the car", Icons.Outlined.Bolt), Triple("car", "Car: doors and lights", Icons.Outlined.SensorDoor),
                        Triple("trip", "Trip", Icons.Outlined.Timeline), Triple("nav", "Navigation (Google Maps)", Icons.Outlined.Navigation), Triple("map", "Live map", Icons.Outlined.Place),
                        Triple("media", "Music", Icons.Outlined.MusicNote), Triple("clock", "Clock", Icons.Outlined.Schedule),
                    ) + (if (ui.setup.notifications) listOf(Triple("messages", "Messages", Icons.Outlined.Chat)) else emptyList())
                    cards.forEach { (k, label, icon) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Od.CardHi).clickable { onCard(k) }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) { AddIcon(icon); Spacer(Modifier.width(14.dp)); T(label, 17.sp) }
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Od.CardHi).clickable(onClick = onShortcut).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { AddIcon(Icons.Outlined.Add); Spacer(Modifier.width(14.dp)); T("Shortcut to an app or a car window", 16.sp, lines = 2) }
                    Spacer(Modifier.height(8.dp))
                    T("${providers.size} widgets from ${groups.size} apps", 13.sp, Od.Faint)
                }
                // right: every app's widgets
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    androidx.compose.foundation.lazy.grid.GridCells.Adaptive(210.dp),
                    Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (groups.isEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        T("No app on this car offers widgets", 16.sp, Od.Dim)
                    }
                    groups.forEach { (app, list) ->
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "h:$app") {
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                val icon = icons[list.first().info.provider.packageName]?.icon
                                if (icon != null) androidx.compose.foundation.Image(icon, null, Modifier.size(30.dp))
                                else Icon(Icons.Outlined.Widgets, null, tint = Od.Accent, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.width(12.dp))
                                T(app, 19.sp, weight = FontWeight.Medium)
                                Spacer(Modifier.width(10.dp))
                                T(if (list.size == 1) "1 widget" else "${list.size} widgets", 13.sp, Od.Faint)
                            }
                        }
                        items(list.size, key = { i -> "w:${list[i].info.provider.flattenToString()}" }) { i -> WidgetOffer(list[i], icons[list[i].info.provider.packageName]?.icon) { onWidget(list[i].info) } }
                    }
                }
            }
        }
    }
}

/** A widget in the picker: its preview picture, name and size. */
@Composable
private fun WidgetOffer(o: Offer, appIcon: androidx.compose.ui.graphics.ImageBitmap?, onClick: () -> Unit) {
    val ctx = LocalContext.current
    var preview by remember(o.info) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(o.info) {
        preview = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val d = o.info.loadPreviewImage(ctx, 0) ?: return@runCatching null
                val iw = d.intrinsicWidth.takeIf { it > 0 } ?: 400; val ih = d.intrinsicHeight.takeIf { it > 0 } ?: 300
                val scale = minOf(1f, 420f / maxOf(iw, ih))
                d.toBitmap((iw * scale).toInt().coerceAtLeast(1), (ih * scale).toInt().coerceAtLeast(1)).asImageBitmap()
            }.getOrNull()
        }
    }
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).background(Od.Card).border(1.dp, Od.Line, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(12.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Od.Accent.copy(alpha = .16f), Od.Accent.copy(alpha = .04f)))),
            contentAlignment = Alignment.Center,
        ) {
            val p = preview
            when {
                p != null -> androidx.compose.foundation.Image(p, o.name, Modifier.fillMaxSize().padding(8.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                appIcon != null -> androidx.compose.foundation.Image(appIcon, null, Modifier.size(54.dp))
                else -> Icon(Icons.Outlined.Widgets, null, tint = Od.Accent, modifier = Modifier.size(44.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        T(o.name, 16.sp, weight = FontWeight.Medium)
        T("${o.w} × ${o.h} spaces", 12.sp, Od.Dim)
    }
}

@Composable
private fun AddIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) =
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Od.Card), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Od.Accent)
    }

@Composable
private fun AddRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 26.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)
