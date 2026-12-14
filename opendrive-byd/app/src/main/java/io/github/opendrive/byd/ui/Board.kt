package io.github.opendrive.byd.ui

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Widgets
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
data class BoardItem(val id: Int, val kind: String, val x: Int, val y: Int, val w: Int, val h: Int) {
    fun json() = JSONObject().put("i", id).put("k", kind).put("x", x).put("y", y).put("w", w).put("h", h)
    fun overlaps(o: BoardItem) = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h

    companion object {
        fun list(s: String?): List<BoardItem>? = s?.let {
            runCatching {
                val a = JSONArray(it)
                (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    BoardItem(o.getInt("i"), o.getString("k"), o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"))
                }
            }.getOrNull()
        }
        fun save(l: List<BoardItem>) = JSONArray(l.map { it.json() }).toString()

        /** The first layout: drive card, music, a clock, and the eight home tiles as shortcuts. */
        fun defaults(tiles: List<String>): List<BoardItem> {
            val out = mutableListOf(
                BoardItem(1, "drive", 0, 0, 4, 8),
                BoardItem(2, "media", 4, 0, 5, 4),
                BoardItem(3, "clock", 9, 0, 3, 4),
            )
            tiles.filter { it.isNotBlank() }.take(8).forEachIndexed { i, k ->
                out += BoardItem(10 + i, "pin:$k", 4 + (i % 4) * 2, 4 + (i / 4) * 2, 2, 2)
            }
            return out
        }

        /** Pieces shown as an empty "Add" tile: a new widget may take their place. */
        val empty = mutableSetOf<Int>()

        /** Where a new [w] x [h] piece fits without covering anything (top-left first), or null. */
        fun freeSpot(items: List<BoardItem>, w: Int, h: Int): Pair<Int, Int>? {
            for (y in 0..BOARD_ROWS - h) for (x in 0..BOARD_COLS - w) {
                val t = BoardItem(0, "", x, y, w, h)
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
        manager(c).installedProviders.sortedBy { it.loadLabel(c.packageManager).lowercase() }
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
 * The board. Normally everything simply works (tap to open). Press and hold an empty spot, or tap
 * Edit, and every piece can be dragged anywhere, resized from its corner handle or removed.
 */
@Composable
fun Board(ui: Ui, a: Actions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val cellW = (maxWidth + GAP) / BOARD_COLS
    val cellH = (maxHeight + GAP) / BOARD_ROWS
    // empty space: press and hold to start editing
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onLongPress = { a.boardEdit(true) }) })
    for (item in ui.board) key(item.id) {
        Placed(item, cellW, cellH, ui.editing, a) { Piece(item, ui, a) }
    }
    if (ui.editing) Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).clip(CircleShape)
            .background(Od.CardHi).border(1.dp, Od.LineHi, CircleShape).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pill("Add") { a.boardAdd() }
        Pill("Start over", false) { a.boardReset() }
        Pill("Done") { a.boardEdit(false) }
    }
    if (ui.board.isEmpty() && !ui.editing) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        T("Your home is empty", 22.sp, Od.Dim)
        Spacer(Modifier.height(12.dp))
        Pill("Add something") { a.boardEdit(true); a.boardAdd() }
    }
}

@Composable
private fun Placed(item: BoardItem, cellW: Dp, cellH: Dp, editing: Boolean, a: Actions, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val cw = with(density) { cellW.toPx() }
    val ch = with(density) { cellH.toPx() }
    var drag by remember(item) { mutableStateOf(Offset.Zero) }
    var grow by remember(item) { mutableStateOf(Offset.Zero) }
    val w = (cellW * item.w + with(density) { grow.x.toDp() } - GAP).coerceAtLeast(cellW - GAP)
    val h = (cellH * item.h + with(density) { grow.y.toDp() } - GAP).coerceAtLeast(cellH - GAP)
    val shape = RoundedCornerShape(Od.Radius)
    Box(
        Modifier.offset { IntOffset((item.x * cw + drag.x).roundToInt(), (item.y * ch + drag.y).roundToInt()) }
            .size(w, h),
    ) {
        content()
        if (editing) {
            // the whole piece is the drag handle while editing (also over other apps' widgets)
            Box(
                Modifier.matchParentSize().clip(shape).background(Od.Accent.copy(alpha = .08f)).border(2.dp, Od.Accent, shape)
                    .pointerInput(item) {
                        detectDragGestures(
                            onDragEnd = {
                                val nx = (item.x + drag.x / cw).roundToInt().coerceIn(0, BOARD_COLS - item.w)
                                val ny = (item.y + drag.y / ch).roundToInt().coerceIn(0, BOARD_ROWS - item.h)
                                drag = Offset.Zero
                                a.boardUpdate(item.copy(x = nx, y = ny))
                            },
                            onDragCancel = { drag = Offset.Zero },
                        ) { c, d -> c.consume(); drag += d }
                    },
            )
            Box(
                Modifier.align(Alignment.TopStart).padding(6.dp).size(38.dp).clip(CircleShape).background(Od.Red)
                    .clickable { a.boardRemove(item.id) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Close, "Remove", tint = Color.White, modifier = Modifier.size(22.dp)) }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(42.dp).clip(CircleShape).background(Od.Accent)
                    .pointerInput(item) {
                        detectDragGestures(
                            onDragEnd = {
                                val nw = (item.w + grow.x / cw).roundToInt().coerceIn(1, BOARD_COLS - item.x)
                                val nh = (item.h + grow.y / ch).roundToInt().coerceIn(1, BOARD_ROWS - item.y)
                                grow = Offset.Zero
                                a.boardUpdate(item.copy(w = nw, h = nh))
                            },
                            onDragCancel = { grow = Offset.Zero },
                        ) { c, d -> c.consume(); grow += d }
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.OpenInFull, "Resize", tint = Color.White, modifier = Modifier.size(20.dp).rotate(90f)) }
        }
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
        k.startsWith("pin:") -> {
            val p = Pin.of(k.removePrefix("pin:"), ui.apps.associateBy { it.key })?.takeIf { ui.available(it) }
            if (p == null) BoardItem.empty += item.id else BoardItem.empty -= item.id
            if (p == null) QuickTile(null, "", fill, onClick = { a.boardEdit(true) }, onLongClick = { a.boardEdit(true) })
            else QuickTile(p, detail(p, ui), fill, onClick = { a.open(p) }, onLongClick = { a.boardEdit(true) })
        }
        k.startsWith("widget:") -> k.removePrefix("widget:").toIntOrNull()?.let { WidgetPiece(it, fill) }
    }
}

/** Another app's own widget, live, at the size of its piece. */
@Composable
private fun WidgetPiece(id: Int, modifier: Modifier) {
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

/** What can be added: OpenDrive's cards, a shortcut, or any app's own widget. */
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
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Panel(Modifier.width(620.dp).heightIn(max = 680.dp), color = Od.CardHi, pad = 0.dp) {
            androidx.compose.foundation.lazy.LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Column(Modifier.padding(26.dp)) {
                        T("Add to home", 24.sp, weight = FontWeight.Medium)
                        T("Then drag it where you want it and pull its corner to size it", 15.sp, Od.Dim, lines = 2)
                    }
                }
                item { Caption("OpenDrive", Modifier.padding(start = 26.dp, bottom = 6.dp)) }
                val cards = listOf("clock" to "Clock", "drive" to "Drive: speed, battery, fuel, trip", "media" to "Music") +
                    (if (ui.setup.notifications) listOf("messages" to "Messages") else emptyList())
                items(cards.size) { i ->
                    val (k, label) = cards[i]
                    AddRow({ onCard(k) }) { AddIcon(Icons.Outlined.Widgets); Spacer(Modifier.width(16.dp)); T(label, 17.sp) }
                }
                item {
                    AddRow(onShortcut) { AddIcon(Icons.Outlined.Add); Spacer(Modifier.width(16.dp)); T("Shortcut to an app or one of the car's windows", 17.sp, lines = 2) }
                }
                item { Caption("Widgets from your apps", Modifier.padding(start = 26.dp, top = 18.dp, bottom = 6.dp)) }
                if (providers.isEmpty()) item { T("No app on this car offers widgets", 15.sp, Od.Dim, modifier = Modifier.padding(horizontal = 26.dp)) }
                items(providers.size) { i ->
                    val p = providers[i]
                    val app = icons[p.provider.packageName]
                    val (w, h) = Widgets.cells(ctx, p)
                    AddRow({ onWidget(p) }) {
                        if (app != null) androidx.compose.foundation.Image(app.icon, null, Modifier.size(44.dp)) else AddIcon(Icons.Outlined.Widgets)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            T(p.loadLabel(ctx.packageManager), 17.sp)
                            T((app?.label ?: p.provider.packageName) + "  ·  $w × $h", 13.sp, Od.Dim)
                        }
                    }
                }
            }
        }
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
