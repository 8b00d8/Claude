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
            Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                BigEntry(
                    Icons.Outlined.Settings, "Settings",
                    "The car's BYD settings: Wi-Fi, Bluetooth, display, sound and more",
                    Modifier.weight(1f),
                ) { a.byd(BydTarget.SETTINGS) }
                BigEntry(
                    Icons.Outlined.Tune, "Launcher settings",
                    "Home screen, Home button, door alert and shortcuts",
                    Modifier.weight(1f),
                ) { a.go(Page.LAUNCHER) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Caption("The car", Modifier.padding(top = 22.dp, bottom = 6.dp, start = 4.dp)) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    BydTarget.PHONE, BydTarget.CLIMATE, BydTarget.CAMERA, BydTarget.ENERGY,
                    BydTarget.VEHICLE, BydTarget.MUSIC, BydTarget.RADIO, BydTarget.NAVIGATION,
                ).forEach { t ->
                    val icon = bydIcon(t)
                    val shape = RoundedCornerShape(22.dp)
                    Box(
                        Modifier.weight(1f).height(104.dp).clip(shape).background(Od.Card).border(1.dp, Od.Line, shape)
                            .combinedClickable(onClick = { a.byd(t) }, onLongClick = { a.pinKey("byd:${t.name}") })
                            .padding(14.dp),
                    ) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(icon, null, tint = Od.Accent, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(10.dp))
                            T(t.title, 15.sp)
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(top = 22.dp, bottom = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Caption("All apps", Modifier.weight(1f))
                T("Press and hold anything to pin it to the side bar", 13.sp, Od.Faint)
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

@Composable
private fun BigEntry(icon: ImageVector, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier.fillMaxHeight(), onClick = onClick, pad = 26.dp) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Od.Accent, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                T(title, 24.sp, weight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                T(sub, 15.sp, Od.Dim, lines = 2)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Od.Faint, modifier = Modifier.size(28.dp))
        }
    }
}
