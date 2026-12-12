package io.github.opendrive.launcher.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.Prefs
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.apps.AppEntry
import io.github.opendrive.launcher.vehicle.BydAutoSource
import io.github.opendrive.launcher.vehicle.Reflect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun ScreenScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Backdrop).systemBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onClick = onBack)
            Spacer(Modifier.width(16.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = C.Text)
        }
        content()
    }
}

// ---------------------------------------------------------------- app drawer

@Composable
fun AppDrawer(
    apps: List<AppEntry>,
    pinned: List<String>,
    onBack: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onTogglePin: (AppEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    ScreenScaffold(stringResource(R.string.all_apps), onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(stringResource(R.string.search_apps)) },
                shape = CircleShape,
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            )
            Spacer(Modifier.width(20.dp))
            Text(stringResource(R.string.pin_hint), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(132.dp),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shown, key = { it.key }) { app ->
                Box(contentAlignment = Alignment.TopEnd) {
                    AppTile(app, 120.dp, { onLaunch(app) }, { onTogglePin(app) })
                    if (app.key in pinned) {
                        Box(Modifier.padding(10.dp).size(10.dp).clip(CircleShape).background(C.Accent))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- settings

class SettingsActions(
    val setDataMode: (Prefs.DataMode) -> Unit,
    val setFloating: (Boolean) -> Unit,
    val setAutostart: (Boolean) -> Unit,
    val setTheme: (AppTheme) -> Unit,
    val openHomeSettings: () -> Unit,
    val openMediaAccess: () -> Unit,
    val openDiagnostics: () -> Unit,
)

@Composable
fun SettingsScreen(prefs: Prefs, onBack: () -> Unit, actions: SettingsActions) {
    var mode by remember { mutableStateOf(prefs.dataMode) }
    var floating by remember { mutableStateOf(prefs.floatingButton) }
    var autostart by remember { mutableStateOf(prefs.autostart) }

    ScreenScaffold(stringResource(R.string.settings), onBack) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.widthIn(max = 900.dp)) {
            item {
                SettingRow(stringResource(R.string.data_source), stringResource(R.string.data_source_desc)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Prefs.DataMode.AUTO to R.string.mode_auto,
                            Prefs.DataMode.BYD to R.string.mode_byd,
                            Prefs.DataMode.DEMO to R.string.mode_demo,
                        ).forEach { (m, label) ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m; actions.setDataMode(m) },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                }
            }
            item { ThemePicker(actions.setTheme) }
            item {
                SettingRow(stringResource(R.string.floating_button), stringResource(R.string.floating_button_desc)) {
                    Switch(floating, { floating = it; actions.setFloating(it) })
                }
            }
            item {
                SettingRow(stringResource(R.string.autostart), stringResource(R.string.autostart_desc)) {
                    Switch(autostart, { autostart = it; actions.setAutostart(it) })
                }
            }
            item {
                SettingRow(stringResource(R.string.default_home), stringResource(R.string.default_home_desc)) {
                    OpenButton(actions.openHomeSettings)
                }
            }
            item {
                SettingRow(stringResource(R.string.media_access), stringResource(R.string.media_access_desc)) {
                    OpenButton(actions.openMediaAccess)
                }
            }
            item {
                SettingRow(stringResource(R.string.diagnostics), stringResource(R.string.diagnostics_desc)) {
                    OpenButton(actions.openDiagnostics)
                }
            }
            item {
                SettingRow(stringResource(R.string.about), stringResource(R.string.about_desc)) {}
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(onPick: (AppTheme) -> Unit) {
    Panel(Modifier.fillMaxWidth(), padding = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium, color = C.Text)
            listOf(true to R.string.theme_finishes, false to R.string.theme_bold).forEach { (finish, label) ->
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = C.Dim)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Themes.all.filter { it.finish == finish }.forEach { t -> ThemeSwatch(t, t.id == C.theme.id) { onPick(t) } }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatch(t: AppTheme, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(shape).clickable(onClick = onClick)) {
        Box(
            Modifier
                .size(width = 128.dp, height = 80.dp)
                .clip(shape)
                .background(
                    if (t.wall.size >= 2) androidx.compose.ui.graphics.Brush.linearGradient(t.wall)
                    else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(t.top, t.bg))
                )
                .border(if (selected) 3.dp else 1.dp, if (selected) C.Accent else C.Stroke, shape)
                .padding(10.dp)
        ) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape((t.radius / 3).dp)).background(t.hi).padding(8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 44.dp, height = 6.dp).clip(CircleShape).background(t.ink))
                    Box(Modifier.size(width = 70.dp, height = 6.dp).clip(CircleShape).background(t.line))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(t.acc))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(t.cool))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(t.warm))
                    }
                }
            }
        }
        Text(t.name, style = MaterialTheme.typography.bodyMedium, color = if (selected) C.Accent else C.Text,
            modifier = Modifier.padding(vertical = 6.dp))
    }
}

@Composable
private fun OpenButton(onClick: () -> Unit) {
    FilledTonalButton(onClick) { Text(stringResource(R.string.open)) }
}

@Composable
private fun SettingRow(title: String, desc: String, trailing: @Composable () -> Unit) {
    Panel(Modifier.fillMaxWidth(), padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = C.Text)
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = C.Dim)
            }
            Spacer(Modifier.width(16.dp))
            trailing()
        }
    }
}

// ---------------------------------------------------------------- diagnostics

private data class DeviceDump(val className: String, val found: Boolean, val values: List<Pair<String, String>>)

private suspend fun probe(context: Context): List<DeviceDump> = withContext(Dispatchers.Default) {
    BydAutoSource.ALL.map { name ->
        val cls = Reflect.findClass(name)
        val inst = cls?.let { Reflect.instance(it, context.applicationContext) }
        DeviceDump(name, inst != null, inst?.let { Reflect.dumpGetters(it) } ?: emptyList())
    }
}

@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var dumps by remember { mutableStateOf<List<DeviceDump>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { dumps = probe(ctx) }

    ScreenScaffold(stringResource(R.string.diagnostics), onBack) {
        FilledTonalButton({ tick++ }) { Text(stringResource(R.string.diag_refresh)) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(dumps ?: emptyList(), key = { it.className }) { d ->
                Panel(Modifier.fillMaxWidth(), padding = 16.dp) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(10.dp).clip(CircleShape)
                                    .background(if (d.found) C.Accent else C.Faint)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(d.className.removePrefix(BydAutoSource.PKG + "."), style = MaterialTheme.typography.titleMedium, color = C.Text)
                        }
                        if (!d.found) {
                            Text(stringResource(R.string.diag_not_found), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
                        }
                        d.values.forEach { (k, v) ->
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                Text(k, fontFamily = FontFamily.Monospace, color = C.Dim, modifier = Modifier.weight(1f))
                                Text(v, fontFamily = FontFamily.Monospace, color = C.Text, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}
