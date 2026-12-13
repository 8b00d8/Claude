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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.byd.BydTarget

/** The main menu: the two settings (the car's own BYD settings and OpenDrive's), the car's apps, then every app. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(ui: Ui, a: Actions) {
    LazyVerticalGrid(
        GridCells.Adaptive(132.dp),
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
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(top = 22.dp, bottom = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Caption("All apps", Modifier.padding(end = 16.dp))
                T("Press and hold anything to pin it to the dock", 13.sp, Od.Faint, modifier = Modifier.weight(1f), lines = 2)
            }
        }
        items(ui.apps, key = { it.key }) { app ->
            val pinned = app.key in ui.pinned
            Column(
                Modifier.clip(RoundedCornerShape(22.dp))
                    .combinedClickable(onClick = { a.launch(app) }, onLongClick = { a.togglePin(app) })
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Image(app.icon, null, Modifier.size(64.dp))
                    if (pinned) Box(
                        Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(14.dp).clip(CircleShape)
                            .background(Od.Accent),
                    )
                }
                Spacer(Modifier.height(10.dp))
                T(app.label, 14.sp, Od.Text, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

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
