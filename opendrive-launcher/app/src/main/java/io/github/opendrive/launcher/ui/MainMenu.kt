package io.github.opendrive.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.R

/** The main menu behind the Home button: OpenDrive's own screens, then every app on the car. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainMenu(ui: Ui, a: Actions) {
    var query by remember { mutableStateOf("") }
    val apps = remember(ui.apps, query) {
        if (query.isBlank()) ui.apps else ui.apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val builtIn = listOf(
        Triple(Ic.Dashboard, R.string.dashboard, Page.DASH),
        Triple(Ic.Car, R.string.car, Page.CAR),
        Triple(Ic.Climate, R.string.climate, Page.CLIMATE),
        Triple(Ic.Battery, R.string.energy, Page.ENERGY),
        Triple(Ic.Phone, R.string.phone, Page.PHONE),
        Triple(Ic.Wifi, R.string.wifi, Page.WIFI),
        Triple(Ic.Bluetooth, R.string.bluetooth, Page.BLUETOOTH),
        Triple(Ic.Volume, R.string.sound_display, Page.SOUND),
        Triple(Ic.Palette, R.string.themes, Page.THEMES),
        Triple(Ic.Settings, R.string.settings, Page.SETTINGS),
    )
    Panel(Modifier.fillMaxSize(), padding = 18.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(C.label(stringResource(R.string.main_menu)), style = MaterialTheme.typography.headlineMedium, color = C.Text, modifier = Modifier.weight(1f))
                Row(
                    Modifier.widthIn(max = 360.dp).fillMaxWidth(.5f).chip(BtnShape).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.Search, null, Modifier.size(20.dp), tint = C.Dim)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(stringResource(R.string.search_apps), style = MaterialTheme.typography.bodyLarge, color = C.Dim)
                        BasicTextField(
                            query, { query = it }, singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = C.Text),
                            cursorBrush = SolidColor(C.Accent), modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            LazyVerticalGrid(
                GridCells.Adaptive(118.dp), Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (query.isBlank()) {
                    items(builtIn) { (icon, label, page) ->
                        MenuItem(stringResource(label), { a.go(page) }) {
                            Box(
                                Modifier.fillMaxSize().background(Brush.linearGradient(listOf(C.Accent, C.Cool))),
                                contentAlignment = Alignment.Center,
                            ) { Icon(icon, null, Modifier.size(36.dp), tint = C.OnAccent) }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Label(stringResource(R.string.all_apps) + " · " + stringResource(R.string.pin_hint), Modifier.padding(top = 6.dp))
                    }
                }
                items(apps, key = { it.key }) { app ->
                    MenuItem(app.label, { a.launch(app) }, { a.togglePin(app) }, pinned = app.key in ui.pinnedKeys) {
                        Image(app.icon, null, Modifier.fillMaxSize(), filterQuality = FilterQuality.Medium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MenuItem(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    pinned: Boolean = false,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier
            .clip(C.Small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(Modifier.size(76.dp).clip(squircle()).outlineIfBrutal()) { icon() }
            if (pinned) Icon(Ic.Star, null, Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(20.dp), tint = C.Accent)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}
