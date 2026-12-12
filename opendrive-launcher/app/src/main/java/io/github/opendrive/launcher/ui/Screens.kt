package io.github.opendrive.launcher.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.Prefs
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.vehicle.BydAutoSource
import io.github.opendrive.launcher.vehicle.ControlResolver
import io.github.opendrive.launcher.vehicle.Ctl
import io.github.opendrive.launcher.vehicle.Reflect
import io.github.opendrive.launcher.vehicle.SPECS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.reflect.Method

// ---------------------------------------------------------------- settings

@Composable
fun SettingsScreen(ui: Ui, a: Actions, prefs: Prefs) {
    var tick by remember { mutableIntStateOf(0) } // re-read prefs after a toggle
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(stringResource(R.string.settings))
        TwoColumns(
            left = {
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        SectionTitle(stringResource(R.string.setup))
                        val s = ui.setup
                        Step(s.overlay, R.string.step_overlay, R.string.step_overlay_desc) { a.fix("overlay") }
                        Step(s.guard, R.string.step_guard, R.string.step_guard_desc) { a.fix("guard") }
                        Step(s.notifications, R.string.step_notifications, R.string.step_notifications_desc) { a.fix("notifications") }
                        Step(s.defaultHome, R.string.step_home, R.string.step_home_desc, optional = true) { a.fix("home") }
                        Step(s.iphone, R.string.step_iphone, R.string.step_iphone_desc, optional = true) { a.go(Page.PHONE) }
                    }
                }
                Panel(Modifier.fillMaxWidth(), padding = 12.dp) {
                    Column {
                        LinkRow(Ic.Wifi, R.string.wifi, R.string.wifi_sub) { a.go(Page.WIFI) }
                        LinkRow(Ic.Bluetooth, R.string.bluetooth, R.string.bt_sub) { a.go(Page.BLUETOOTH) }
                        LinkRow(Ic.Volume, R.string.sound_display, R.string.sound_sub) { a.go(Page.SOUND) }
                    }
                }
                Panel(Modifier.fillMaxWidth(), onClick = { a.go(Page.THEMES) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Palette, null, tint = C.Accent)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Label(stringResource(R.string.theme))
                            Text(C.skin.name, style = MaterialTheme.typography.titleMedium, color = C.Text)
                        }
                        Icon(Ic.Chevron, null, tint = C.Dim)
                    }
                }
                key(tick) { ScreensPanel(ui, a, prefs) { tick++ } }
            },
            right = {
                key(tick) {
                    Panel(Modifier.fillMaxWidth()) {
                        Column {
                            SectionTitle(stringResource(R.string.behaviour))
                            Toggle(R.string.floating_button, R.string.floating_button_desc, prefs.floatingButton) { a.toggle("floating", it); tick++ }
                            Toggle(R.string.replace_home, R.string.replace_home_desc, prefs.replaceHome) { a.toggle("replace", it); tick++ }
                            Toggle(R.string.autostart, R.string.autostart_desc, prefs.autostart) { a.toggle("autostart", it); tick++ }
                            Toggle(R.string.replace_settings, R.string.replace_settings_desc, prefs.replaceSettings) { a.toggle("settings", it); tick++ }
                            Spacer(Modifier.height(6.dp))
                            Pill(stringResource(R.string.open_system_settings), Modifier.clickable { a.fix("system_settings") })
                            Toggle(R.string.iphone_link, R.string.iphone_link_desc, prefs.iphoneLink) { a.toggle("iphone", it); tick++ }
                        }
                    }
                    Panel(Modifier.fillMaxWidth()) {
                        Column {
                            SectionTitle(stringResource(R.string.data_source))
                            Text(stringResource(R.string.data_source_desc), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
                            Spacer(Modifier.height(10.dp))
                            Segmented(
                                listOf(stringResource(R.string.mode_auto), stringResource(R.string.mode_byd), stringResource(R.string.mode_demo)),
                                prefs.dataMode.ordinal,
                            ) { a.setDataMode(Prefs.DataMode.entries[it]); tick++ }
                            Spacer(Modifier.height(12.dp))
                            Tile(Ic.Build, stringResource(R.string.diagnostics), Modifier.fillMaxWidth(), value = stringResource(R.string.diagnostics_desc)) { a.go(Page.DIAG) }
                        }
                    }
                }
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        Label(stringResource(R.string.about))
                        Text(stringResource(R.string.about_desc), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
                    }
                }
            },
        )
        Spacer(Modifier.height(20.dp))
    }
}

/** Welcome animation, door screen and rear camera: on/off, camera choice, and a button to see each one. */
@Composable
private fun ScreensPanel(ui: Ui, a: Actions, prefs: Prefs, changed: () -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Column {
            SectionTitle(stringResource(R.string.set_screens))
            Toggle(R.string.set_welcome, R.string.set_welcome_d, prefs.welcome) { a.toggle("welcome", it); changed() }
            TryButton(R.string.try_welcome) { a.preview("welcome") }
            Toggle(R.string.set_door, R.string.set_door_d, prefs.doorScreen) { a.toggle("door", it); changed() }
            TryButton(R.string.try_door) { a.preview("door") }
            Toggle(R.string.set_reverse, R.string.set_reverse_d, prefs.reverseCamera) { a.toggle("reverse", it); changed() }
            if (ui.cameras.isNotEmpty()) {
                Label(stringResource(R.string.set_camera), Modifier.padding(top = 6.dp, bottom = 6.dp))
                val ids = listOf<String?>(null) + ui.cameras.map { it.id }
                Segmented(
                    listOf(stringResource(R.string.set_camera_auto)) + ui.cameras.map { "${it.id} · ${it.facing}" },
                    ids.indexOf(prefs.cameraId).coerceAtLeast(0),
                ) { a.pickCamera(ids[it]); changed() }
                Toggle(R.string.set_mirror, R.string.set_mirror_d, prefs.cameraMirror) { a.toggle("mirror", it); changed() }
            }
            TryButton(R.string.try_reverse) { a.preview("reverse") }
        }
    }
}

@Composable
private fun TryButton(label: Int, onClick: () -> Unit) {
    val text = stringResource(label)
    Row(Modifier.padding(bottom = 10.dp)) {
        Pill(text, Modifier.clickable(onClick = onClick).semantics { contentDescription = text }, C.Accent, C.Accent.copy(alpha = .14f))
    }
}

@Composable
private fun Step(done: Boolean, title: Int, desc: Int, optional: Boolean = false, fix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (done) Ic.Check else Ic.Warn, null, tint = if (done) C.Ok else if (optional) C.Dim else C.Warm)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = C.Text)
            Text(stringResource(desc), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
        }
        if (!done) {
            Spacer(Modifier.width(10.dp))
            Pill(stringResource(R.string.fix), Modifier.clickable(onClick = fix), C.OnAccent, C.Accent)
        }
    }
}

@Composable
private fun Toggle(title: Int, desc: Int, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = C.Text)
            Text(stringResource(desc), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            on, set,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.Accent, checkedThumbColor = C.OnAccent,
                uncheckedTrackColor = C.Button, uncheckedThumbColor = C.Dim, uncheckedBorderColor = C.Line,
            ),
        )
    }
}

// ---------------------------------------------------------------- themes

@Composable
fun ThemesScreen(a: Actions) {
    val density = LocalContext.current.resources.displayMetrics.density
    val previews by produceState<Map<String, ImageBitmap>>(emptyMap()) {
        value = withContext(Dispatchers.Default) {
            Skins.all.associate { it.id to Wallpaper.render(it, (300 * density * .5f).toInt(), (170 * density * .5f).toInt(), density * .5f) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader(stringResource(R.string.themes), onBack = { a.go(Page.SETTINGS) })
        LazyVerticalGrid(
            GridCells.Adaptive(220.dp), Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.themes_apple), Modifier.padding(top = 4.dp)) }
            items(Skins.all.filter { it.apple }, key = { it.id }) { ThemeCard(it, previews[it.id], a) }
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.themes_unique), Modifier.padding(top = 12.dp)) }
            items(Skins.all.filter { !it.apple }, key = { it.id }) { ThemeCard(it, previews[it.id], a) }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun ThemeCard(s: Skin, wall: ImageBitmap?, a: Actions) {
    val selected = s.id == C.skin.id
    Column(
        Modifier
            .clip(C.Small)
            .clickable { a.setSkin(s) }
            .semantics { contentDescription = s.name },
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
                .border(if (selected) 3.dp else 1.dp, if (selected) C.Accent else C.Line, RoundedCornerShape(16.dp))
                .background(s.bg),
        ) {
            if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Canvas(Modifier.fillMaxSize()) { miniLayout(s) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            s.name, style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = when (s.font) { FontKind.SERIF -> FontFamily.Serif; FontKind.MONO -> FontFamily.Monospace; else -> FontFamily.SansSerif },
            ),
            color = C.Text, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/** A tiny sketch of the launcher in that theme: dock, speed card and two small cards. */
private fun DrawScope.miniLayout(s: Skin) {
    val W = size.width; val H = size.height; val p = W * .03f
    val r = (s.corner / 28f) * W * .035f
    val panels = listOf(
        Offset(p, p) to Size(W * .09f, H - 2 * p),
        Offset(p * 2 + W * .09f, p) to Size(W * .42f, H - 2 * p),
        Offset(p * 3 + W * .51f, p) to Size(W - (p * 4 + W * .51f), (H - 3 * p) / 2),
        Offset(p * 3 + W * .51f, p * 2 + (H - 3 * p) / 2) to Size(W - (p * 4 + W * .51f), (H - 3 * p) / 2),
    )
    for ((o, sz) in panels) {
        if (s.style == Style.BRUTAL) drawRoundRect(Color(0xFF111111), o + Offset(3f, 3f), sz, CornerRadius(r))
        val fill = if (s.isGlass) s.panel.copy(alpha = (s.panel.alpha + .12f).coerceAtMost(1f)) else s.panel
        drawRoundRect(fill, o, sz, CornerRadius(if (s.cut) r * .3f else r))
        val rim = if (s.isGlass) Color.White.copy(alpha = .55f) else s.line
        drawRoundRect(rim, o, sz, CornerRadius(if (s.cut) r * .3f else r), style = Stroke(if (s.style == Style.BRUTAL) 2.5f else 1.2f))
    }
    // the speed dial in the big card
    val c = panels[1].first + Offset(panels[1].second.width / 2, panels[1].second.height * .45f)
    val rad = panels[1].second.height * .28f
    val sw = rad * .16f
    when (s.gauge) {
        GaugeStyle.SEGMENT, GaugeStyle.DIGITAL -> {
            val n = 12; val bw = rad * 2 / n
            for (i in 0 until n) drawRect(if (i < 7) s.acc else s.ink.copy(alpha = .15f), Offset(c.x - rad + i * bw, c.y + rad * .55f), Size(bw * .7f, rad * .25f))
            drawRect(s.ink, Offset(c.x - rad * .45f, c.y - rad * .45f), Size(rad * .9f, rad * .55f), alpha = .85f)
        }
        else -> {
            drawArc(s.ink.copy(alpha = .15f), 135f, 270f, false, c - Offset(rad, rad), Size(rad * 2, rad * 2), style = Stroke(sw))
            drawArc(s.acc, 135f, if (s.gauge == GaugeStyle.NEEDLE) 0.1f else 170f, false, c - Offset(rad, rad), Size(rad * 2, rad * 2), style = Stroke(sw))
            if (s.gauge == GaugeStyle.NEEDLE) drawLine(s.warm, c, c + Offset(rad * .7f, -rad * .4f), sw * .6f)
        }
    }
    // dock buttons
    for (i in 0..3) drawCircle(if (i == 0) s.acc else s.ink.copy(alpha = .25f), W * .025f, Offset(p + W * .045f, p + H * (.16f + i * .17f)))
    // little bars on the side cards
    for ((k, pair) in panels.drop(2).withIndex()) {
        val (o, sz) = pair
        drawRoundRect(s.ink.copy(alpha = .7f), o + Offset(sz.width * .12f, sz.height * .3f), Size(sz.width * .5f, sz.height * .12f), CornerRadius(4f))
        drawRoundRect(if (k == 0) s.acc else s.ok, o + Offset(sz.width * .12f, sz.height * .6f), Size(sz.width * .7f, sz.height * .1f), CornerRadius(4f))
    }
}

// ---------------------------------------------------------------- diagnostics

private data class DeviceDump(
    val className: String,
    val found: Boolean,
    val getters: List<Pair<String, String>>,
    val commands: List<Method>,
    val target: Any?,
)

private suspend fun probe(context: Context): List<DeviceDump> = withContext(Dispatchers.Default) {
    BydAutoSource.ALL.map { name ->
        val cls = Reflect.findClass(name)
        val inst = cls?.let { Reflect.instance(it, context.applicationContext) }
        DeviceDump(name, inst != null, inst?.let { Reflect.dumpGetters(it) } ?: emptyList(), inst?.let { Reflect.listCommands(it) } ?: emptyList(), inst)
    }
}

private fun report(dumps: List<DeviceDump>, matched: List<Pair<String, String>>, firmware: List<String>): String = buildString {
    appendLine("OpenDrive vehicle report")
    appendLine("Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · ${android.os.Build.DISPLAY}")
    appendLine()
    appendLine("== Matched functions")
    matched.forEach { (k, v) -> appendLine("$k: $v") }
    for (d in dumps) {
        appendLine()
        appendLine("== ${d.className} ${if (d.found) "" else "(not found)"}")
        d.getters.forEach { (k, v) -> appendLine("  $k = $v") }
        d.commands.forEach { m -> appendLine("  > ${m.name}(${m.parameterTypes.joinToString { it.simpleName }})") }
    }
    if (firmware.isNotEmpty()) {
        appendLine(); appendLine("== Firmware classes")
        firmware.forEach { appendLine("  $it") }
    }
}

@Composable
fun DiagnosticsScreen(ui: Ui, a: Actions) {
    val context = LocalContext.current
    var dumps by remember { mutableStateOf<List<DeviceDump>?>(null) }
    var firmware by remember { mutableStateOf<List<String>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var command by remember { mutableStateOf<Pair<Any, Method>?>(null) }
    LaunchedEffect(refresh) { dumps = probe(context) }
    LaunchedEffect(Unit) { firmware = withContext(Dispatchers.IO) { runCatching { Reflect.scanFirmware(BydAutoSource.PKG) }.getOrDefault(emptyList()) } }

    val matched = remember(dumps) {
        val devs = dumps.orEmpty().filter { it.target != null }.associate { it.className to it.target!! }
        Ctl.entries.map { c ->
            val b = SPECS[c]?.let { runCatching { ControlResolver.resolve(it, devs, c.readOnly) }.getOrNull() }
            c.name to (b?.describe() ?: "-")
        }
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(stringResource(R.string.diagnostics), onBack = { a.go(Page.SETTINGS) }) {
            RoundButton(Ic.Share, stringResource(R.string.share_report), {
                val text = report(dumps.orEmpty(), matched, firmware)
                runCatching {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, size = 48.dp)
            Spacer(Modifier.width(10.dp))
            RoundButton(Ic.Recirc, stringResource(R.string.diag_refresh), { refresh++ }, size = 48.dp)
        }
        Panel(Modifier.fillMaxSize(), padding = 18.dp) {
            val list = dumps
            if (list == null) Text("…", color = C.Dim) else LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Text(stringResource(R.string.diag_intro), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
                    Spacer(Modifier.height(12.dp))
                    SectionTitle(stringResource(R.string.matched_functions))
                }
                items(matched) { (k, v) -> Mono("$k  →  $v", if (v == "-") C.Dim else C.Text) }
                for (d in list) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        Text(d.className.removePrefix(BydAutoSource.PKG + "."), style = MaterialTheme.typography.titleMedium, color = if (d.found) C.Text else C.Dim)
                        if (!d.found) Label(stringResource(R.string.diag_not_found))
                    }
                    items(d.getters) { (k, v) -> Mono("$k = $v", C.Text) }
                    items(d.commands) { m ->
                        Mono(
                            "▶ ${m.name}(${m.parameterTypes.joinToString { it.simpleName }})", C.Accent,
                            Modifier.clickable { d.target?.let { command = it to m } },
                        )
                    }
                }
                if (firmware.isNotEmpty()) {
                    item { Spacer(Modifier.height(14.dp)); SectionTitle(stringResource(R.string.firmware_classes)) }
                    items(firmware) { Mono(it, C.Dim) }
                }
            }
        }
    }

    command?.let { (target, m) ->
        CommandDialog(target, m, parked = ui.car.parked) { command = null }
    }
}

@Composable
private fun Mono(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Lets you try a command on the car by hand, to find out what an undocumented function does. Parked only. */
@Composable
private fun CommandDialog(target: Any, m: Method, parked: Boolean, close: () -> Unit) {
    var args by remember { mutableStateOf(List(m.parameterTypes.size) { "0" }.joinToString(", ")) }
    var result by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = close,
        containerColor = if (C.skin.light) Color.White else Color(0xFF1C1C1E),
        title = { Text("${m.name}(${m.parameterTypes.joinToString { it.simpleName }})", fontFamily = FontFamily.Monospace) },
        text = {
            Column {
                Text(stringResource(if (parked) R.string.lab_desc else R.string.lab_parked_only), color = C.Dim)
                Spacer(Modifier.height(12.dp))
                BasicTextField(
                    args, { args = it }, singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, color = C.Text),
                    cursorBrush = SolidColor(C.Accent),
                    modifier = Modifier.fillMaxWidth().chip(C.Small).padding(14.dp),
                )
                result?.let { Spacer(Modifier.height(10.dp)); Text(it, fontFamily = FontFamily.Monospace, color = C.Text) }
            }
        },
        confirmButton = {
            TextButton(enabled = parked, onClick = {
                val values = args.split(',').mapNotNull { it.trim().toIntOrNull() }
                result = if (values.size != m.parameterTypes.size) "Need ${m.parameterTypes.size} numbers"
                else runCatching { "→ " + m.invoke(target, *values.toTypedArray()) }.getOrElse { "⚠ " + (it.cause ?: it).toString() }
            }) { Text(stringResource(R.string.send)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun LinkRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, sub: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(C.Small).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = C.Accent)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = C.Text)
            Text(stringResource(sub), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
        }
        Icon(Ic.Chevron, null, tint = C.Dim)
    }
}
