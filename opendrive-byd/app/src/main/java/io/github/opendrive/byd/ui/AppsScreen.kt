package io.github.opendrive.byd.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.byd.BydTarget

/** The main menu: the two settings (the car's own BYD settings and OpenDrive's), the car's apps, then every app. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(ui: Ui, a: Actions) {
    var query by remember { mutableStateOf("") }
    val shown = remember(ui.apps, query) {
        ui.apps.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }.sortedBy { it.label.lowercase() }
    }
    val recent = remember(ui.apps, ui.recentApps) { ui.recentApps.mapNotNull { k -> ui.apps.firstOrNull { it.key == k } }.take(6) }
    // split screen: null closed, "" open, or an app's key to put on the left
    var split by remember { mutableStateOf(SplitOpen.ask) }
    LaunchedEffect(Unit) { SplitOpen.ask = null }
    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        GridCells.Adaptive(140.dp),
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().heightIn(min = 132.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BigEntry(
                    Icons.Outlined.Settings, "BYD Settings",
                    "The car's own settings: Wi-Fi, Bluetooth, display, sound",
                    Modifier.weight(1f), onLong = { a.pinKey("byd:SETTINGS") },
                ) { a.byd(BydTarget.SETTINGS) }
                BigEntry(
                    Icons.Outlined.DirectionsCar, "BYD Home",
                    "The car's original home screen. The Home button brings you back",
                    Modifier.weight(1f),
                ) { a.toggle("stock_home") }
                BigEntry(
                    Icons.Outlined.Speed, "Car",
                    "Speed, energy, tyres, doors and every reading",
                    Modifier.weight(1f),
                ) { a.go(Page.CAR) }
                BigEntry(
                    Icons.Outlined.Tune, "OpenDrive settings",
                    "Look, dock, doors, permissions and updates",
                    Modifier.weight(1f),
                ) { a.go(Page.LAUNCHER) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(top = 16.dp)) { SplitEntry(ui) { split = "" } } }
        item(span = { GridItemSpan(maxLineSpan) }) { Caption("The car", Modifier.padding(top = 22.dp, bottom = 6.dp, start = 4.dp)) }
        items(
            listOf(
                BydTarget.PHONE, BydTarget.CLIMATE, BydTarget.ENERGY,
                BydTarget.VEHICLE, BydTarget.CAMERA, BydTarget.MUSIC, BydTarget.RADIO, BydTarget.NAVIGATION,
            ).filter { ui.targets.isEmpty() || ui.targets[it] != null }, // only what this car has
        ) { t ->
            val shape = RoundedCornerShape(22.dp)
            Box(
                Modifier.fillMaxWidth().height(104.dp).clip(shape).background(Od.Card).border(1.dp, Od.Line, shape)
                    .combinedClickable(onClick = { a.byd(t) }, onLongClick = { a.pinKey("byd:${t.name}") })
                    .padding(10.dp),
            ) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(bydIcon(t), null, tint = Od.Accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(10.dp))
                    T(t.title, 15.sp)
                }
            }
        }
        // every app: search, the ones used lately, then A to Z
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(top = 26.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Caption("Apps", Modifier.padding(start = 4.dp, end = 18.dp))
                SearchBox(query, Modifier.weight(1f)) { query = it }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            T("Tap to open  ·  hold for Add to home, Pin to dock, Split screen and App info", 13.sp, Od.Faint, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        }
        if (query.isBlank() && recent.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Caption("Used lately", Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp)) }
            items(recent, key = { "r:" + it.key }) { app -> AppTile(app, app.key in ui.pinned, a) { split = app.key } }
        }
        if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            T("No app called \"$query\"", 16.sp, Od.Dim, modifier = Modifier.padding(16.dp))
        }
        shown.groupBy { it.label.firstOrNull()?.uppercaseChar()?.takeIf { c -> c.isLetter() } ?: '#' }.toSortedMap().forEach { (letter, list) ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "l:$letter") {
                Row(Modifier.padding(top = 16.dp, bottom = 2.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(letter.toString(), 20.sp, Od.Accent, FontWeight.SemiBold)
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(Od.Line))
                }
            }
            items(list, key = { it.key }) { app -> AppTile(app, app.key in ui.pinned, a) { split = app.key } }
        }
    }
    split?.let { SplitPicker(ui, it.ifBlank { null }) { split = null } }
    }
}

/** The automatic test opens the split screen picker straight away. */
object SplitOpen { var ask: String? = null }

/** Search the apps by name. */
@Composable
internal fun SearchBox(query: String, modifier: Modifier, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier.height(52.dp).clip(shape).background(Od.Card).border(1.dp, Od.Line, shape).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = Od.Dim, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) T("Search apps", 17.sp, Od.Faint)
            androidx.compose.foundation.text.BasicTextField(
                query, onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Od.Text, fontSize = 17.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Od.Accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) Icon(Icons.Outlined.Close, "Clear", tint = Od.Dim, modifier = Modifier.size(24.dp).clip(CircleShape).clickable { onChange("") })
    }
}

/** One app: a big icon on a soft tile; hold for its menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: io.github.opendrive.byd.apps.AppEntry, pinned: Boolean, a: Actions, onSplit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    Box {
        Column(
            Modifier.fillMaxWidth().clip(shape)
                .combinedClickable(onClick = { a.launch(app) }, onLongClick = { menu = true })
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                Image(app.icon, null, Modifier.size(68.dp))
                if (pinned) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(14.dp).clip(CircleShape).background(Od.Accent))
            }
            Spacer(Modifier.height(10.dp))
            T(app.label, 14.sp, Od.Text, modifier = Modifier.padding(horizontal = 8.dp))
        }
        androidx.compose.material3.DropdownMenu(menu, { menu = false }, Modifier.background(Od.CardHi)) {
            MenuRow(Icons.AutoMirrored.Outlined.AddToHomeScreen, "Add to home") { menu = false; a.addAppToHome(app) }
            MenuRow(Icons.Outlined.PushPin, if (pinned) "Remove from dock" else "Pin to dock") { menu = false; a.togglePin(app) }
            MenuRow(Icons.Outlined.VerticalSplit, "Open in split screen") { menu = false; onSplit() }
            MenuRow(Icons.Outlined.Info, "App info") { menu = false; a.appInfo(app) }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) =
    androidx.compose.material3.DropdownMenuItem(
        text = { T(label, 17.sp) },
        leadingIcon = { Icon(icon, null, tint = Od.Accent, modifier = Modifier.size(24.dp)) },
        onClick = onClick,
    )

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BigEntry(icon: ImageVector, title: String, sub: String, modifier: Modifier, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Panel(
        modifier.fillMaxHeight().then(if (onLong != null) Modifier.clip(Od.Shape).combinedClickable(onClick = onClick, onLongClick = onLong) else Modifier),
        onClick = if (onLong != null) null else onClick, pad = 22.dp,
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Od.Accent, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                T(title, 21.sp, weight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                T(sub, 15.sp, Od.Dim, lines = 2)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Od.Faint, modifier = Modifier.size(28.dp))
        }
    }
}
