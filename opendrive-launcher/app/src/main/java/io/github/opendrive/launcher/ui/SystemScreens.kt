package io.github.opendrive.launcher.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.CallLog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.phone.Calls
import io.github.opendrive.launcher.system.Bt
import io.github.opendrive.launcher.system.Display
import io.github.opendrive.launcher.system.Sound
import io.github.opendrive.launcher.system.Wifi
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

private fun Context.granted(perms: Array<String>) = perms.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

/** Listens to system broadcasts while the composable is on screen. */
@Composable
private fun Broadcasts(vararg actions: String, onReceive: (Intent) -> Unit) {
    val ctx = LocalContext.current
    val cb by rememberUpdatedState(onReceive)
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = cb(i) }
        val f = IntentFilter().apply { actions.forEach { addAction(it) } }
        ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(r) } }
    }
}

@Composable
private fun SwitchRow(title: String, desc: String?, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { set(!on) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = C.Text)
            if (desc != null) Text(desc, style = MaterialTheme.typography.bodyMedium, color = C.Dim)
        }
        Switch(
            on, { set(it) }, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.Accent, checkedThumbColor = C.OnAccent, uncheckedTrackColor = C.Button, uncheckedBorderColor = C.Line,
                // Wi-Fi on Android 10+: shown as it is, but only the system can change it
                disabledCheckedTrackColor = C.Accent.copy(alpha = .6f), disabledCheckedThumbColor = C.OnAccent,
            ),
        )
    }
}

@Composable
private fun AskPanel(text: String, button: String, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Warn, null, tint = C.Warm)
            Spacer(Modifier.width(12.dp))
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = C.Text)
            Spacer(Modifier.width(12.dp))
            Pill(button, Modifier.clickable(onClick = onClick), C.OnAccent, C.Accent)
        }
    }
}

@Composable
private fun ListRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String?, iconAlpha: Float = 1f, trailing: @Composable RowScope.() -> Unit = {}, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(C.Small).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.alpha(iconAlpha), tint = C.Accent)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = C.Dim)
        }
        trailing()
    }
}

// ---------------------------------------------------------------- Wi-Fi

private val WIFI_PERMS: Array<String>
    // network names (SSIDs) are only given to apps with location access, on every Android version
    get() = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.ACCESS_FINE_LOCATION)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

@Composable
fun WifiScreen(a: Actions) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val granted = remember(tick) { ctx.granted(WIFI_PERMS) }
    var on by remember { mutableStateOf(Wifi.enabled(ctx)) }
    var current by remember { mutableStateOf(Wifi.connectedSsid(ctx)) }
    var online by remember { mutableStateOf(Wifi.isConnected(ctx)) }
    var nets by remember { mutableStateOf(emptyList<Wifi.Net>()) }
    var ask by remember { mutableStateOf<Wifi.Net?>(null) }
    fun reload() { on = Wifi.enabled(ctx); current = Wifi.connectedSsid(ctx); online = Wifi.isConnected(ctx); nets = Wifi.results(ctx) }
    Broadcasts(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION, WifiManager.WIFI_STATE_CHANGED_ACTION, WifiManager.NETWORK_STATE_CHANGED_ACTION) { reload() }
    LaunchedEffect(granted, on) {
        while (true) {
            if (granted && on) Wifi.scan(ctx)
            reload(); delay(12_000)
        }
    }
    LaunchedEffect(Unit) { while (true) { delay(2_000); tick++ } } // pick up a permission given meanwhile

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader(stringResource(R.string.wifi), onBack = { a.go(Page.SETTINGS) })
        Panel(Modifier.fillMaxWidth()) {
            Column {
                SwitchRow(stringResource(R.string.wifi), if (Wifi.canToggle) null else stringResource(R.string.wifi_toggle_note), on, enabled = Wifi.canToggle) {
                    Wifi.setEnabled(ctx, it); on = it
                }
                ListRow(
                    Ic.Wifi,
                    current ?: stringResource(if (online) R.string.wifi_connected_hidden else R.string.not_connected),
                    stringResource(if (current != null || online) R.string.connected else R.string.wifi_pick), onClick = null,
                )
            }
        }
        if (!granted) AskPanel(stringResource(R.string.wifi_need_permission), stringResource(R.string.allow)) { a.ask(*WIFI_PERMS) }
        if (on && granted) Panel(Modifier.fillMaxWidth()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(stringResource(R.string.wifi_networks), Modifier.weight(1f))
                    Pill(stringResource(R.string.refresh), Modifier.clickable { Wifi.scan(ctx) })
                }
                if (nets.isEmpty()) Text(stringResource(R.string.searching), color = C.Dim, style = MaterialTheme.typography.bodyLarge)
                nets.filter { it.ssid != current }.forEach { n ->
                    ListRow(
                        Ic.Wifi, n.ssid,
                        if (n.saved) stringResource(R.string.saved) else null,
                        iconAlpha = .35f + .65f * n.level / 3f,
                        trailing = { if (n.secure) Icon(Ic.Lock, null, Modifier.size(18.dp), tint = C.Dim) },
                    ) {
                        if (n.secure && !n.saved) ask = n else Wifi.connect(ctx, n.ssid, null)?.let(a::open)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    ask?.let { n ->
        var pw by remember(n.ssid) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { ask = null },
            containerColor = if (C.skin.light) C.Bg else C.Bg.copy(alpha = 1f),
            title = { Text(n.ssid, color = C.Text) },
            text = {
                Column {
                    Label(stringResource(R.string.password))
                    Spacer(Modifier.height(8.dp))
                    BasicTextField(
                        pw, { pw = it }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        textStyle = MaterialTheme.typography.titleLarge.copy(color = C.Text),
                        cursorBrush = SolidColor(C.Accent),
                        modifier = Modifier.fillMaxWidth().clip(C.Small).background(C.Button).padding(14.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { Wifi.connect(ctx, n.ssid, pw)?.let(a::open); ask = null }) { Text(stringResource(R.string.connect), color = C.Accent) }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(stringResource(R.string.cancel), color = C.Dim) } },
        )
    }
}

// ---------------------------------------------------------------- Bluetooth

private val BT_PERMS: Array<String>
    get() = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

@Composable
fun BluetoothScreen(a: Actions) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val granted = remember(tick) { ctx.granted(BT_PERMS) }
    var on by remember { mutableStateOf(Bt.enabled(ctx)) }
    var paired by remember { mutableStateOf(emptyList<Bt.Dev>()) }
    var found by remember { mutableStateOf(emptyList<Bt.Dev>()) }
    var scanning by remember { mutableStateOf(false) }
    fun reload() { on = Bt.enabled(ctx); paired = if (granted) Bt.paired(ctx) else emptyList() }
    Broadcasts(
        BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothDevice.ACTION_BOND_STATE_CHANGED, BluetoothDevice.ACTION_FOUND,
        BluetoothAdapter.ACTION_DISCOVERY_FINISHED, BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED,
    ) { i ->
        when (i.action) {
            BluetoothDevice.ACTION_FOUND -> {
                @Suppress("DEPRECATION")
                val d: BluetoothDevice? = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                val name = runCatching { d?.name }.getOrNull()
                if (d != null && name != null && found.none { it.address == d.address }) found = found + Bt.Dev(d.address, name, false, false)
            }
            BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> scanning = false
        }
        reload()
    }
    LaunchedEffect(granted) { while (true) { reload(); delay(5_000) } }
    LaunchedEffect(Unit) { while (true) { delay(2_000); tick++ } }
    DisposableEffect(Unit) { onDispose { Bt.stopScan(ctx) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader(stringResource(R.string.bluetooth), onBack = { a.go(Page.SETTINGS) })
        Panel(Modifier.fillMaxWidth()) {
            SwitchRow(stringResource(R.string.bluetooth), stringResource(R.string.bt_desc), on) { want ->
                Bt.setEnabled(ctx, want)?.let(a::open)
                on = want
            }
        }
        if (!granted) AskPanel(stringResource(R.string.bt_need_permission), stringResource(R.string.allow)) { a.ask(*BT_PERMS) }
        if (granted && on) {
            Panel(Modifier.fillMaxWidth()) {
                Column {
                    SectionTitle(stringResource(R.string.bt_paired))
                    if (paired.isEmpty()) Text(stringResource(R.string.bt_none), color = C.Dim, style = MaterialTheme.typography.bodyLarge)
                    paired.forEach { d ->
                        ListRow(
                            Ic.Bluetooth, d.name, stringResource(if (d.connected) R.string.connected else R.string.saved),
                            iconAlpha = if (d.connected) 1f else .45f,
                            trailing = {
                                val forget = stringResource(R.string.bt_forget)
                                Pill(forget, Modifier.clickable { Bt.unpair(ctx, d.address); reload() }.semantics { contentDescription = forget })
                            },
                            onClick = null,
                        )
                    }
                }
            }
            Panel(Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(stringResource(R.string.bt_new), Modifier.weight(1f))
                        Pill(
                            stringResource(if (scanning) R.string.searching else R.string.bt_search),
                            Modifier.clickable { found = emptyList(); scanning = true; Bt.startScan(ctx) },
                            C.OnAccent, C.Accent,
                        )
                    }
                    val shown = found.filter { f -> paired.none { it.address == f.address } }
                    if (shown.isEmpty()) Text(stringResource(R.string.bt_hint), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                    shown.forEach { d -> ListRow(Ic.Bluetooth, d.name, stringResource(R.string.bt_tap_pair)) { Bt.pair(ctx, d.address) } }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

// ---------------------------------------------------------------- sound & display

private val STREAMS = listOf(
    Sound.Stream(AudioManager.STREAM_MUSIC, R.string.vol_media),
    Sound.Stream(AudioManager.STREAM_VOICE_CALL, R.string.vol_calls),
    Sound.Stream(AudioManager.STREAM_RING, R.string.vol_ring),
    Sound.Stream(AudioManager.STREAM_NOTIFICATION, R.string.vol_alerts),
)

@Composable
private fun LevelSlider(value: Float, max: Float, onChange: (Float) -> Unit) {
    Slider(
        value, onChange, valueRange = 0f..max,
        colors = SliderDefaults.colors(thumbColor = C.Accent, activeTrackColor = C.Accent, inactiveTrackColor = C.Button),
    )
}

@Composable
fun SoundScreen(a: Actions) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2_000); tick++ } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader(stringResource(R.string.sound_display), onBack = { a.go(Page.SETTINGS) })
        TwoColumns(
            left = {
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        SectionTitle(stringResource(R.string.volume))
                        STREAMS.forEach { st ->
                            val max = Sound.max(ctx, st.type)
                            var v by remember(tick) { mutableFloatStateOf(Sound.get(ctx, st.type).toFloat()) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Ic.Volume, null, tint = C.Accent)
                                Spacer(Modifier.width(12.dp))
                                Text(stringResource(st.label), Modifier.width(150.dp), style = MaterialTheme.typography.titleMedium, color = C.Text)
                                Box(Modifier.weight(1f)) { LevelSlider(v, max.toFloat()) { v = it; Sound.set(ctx, st.type, it.toInt()) } }
                                Text("${v.toInt()}", Modifier.width(36.dp), textAlign = TextAlign.End, color = C.Dim)
                            }
                        }
                    }
                }
            },
            right = {
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        SectionTitle(stringResource(R.string.display))
                        val canWrite = remember(tick) { Display.canWrite(ctx) }
                        if (!canWrite) {
                            Text(stringResource(R.string.display_need_permission), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
                            Spacer(Modifier.height(8.dp))
                            Pill(stringResource(R.string.allow), Modifier.clickable { a.fix("write_settings") }, C.OnAccent, C.Accent)
                        } else {
                            var auto by remember(tick) { mutableStateOf(Display.auto(ctx)) }
                            var b by remember(tick) { mutableFloatStateOf(Display.brightness(ctx).toFloat()) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Ic.Brightness, null, tint = C.Accent)
                                Spacer(Modifier.width(12.dp))
                                Box(Modifier.weight(1f)) { LevelSlider(b, 255f) { b = it; auto = false; Display.setBrightness(ctx, it.toInt()) } }
                            }
                            SwitchRow(stringResource(R.string.auto_brightness), null, auto) { auto = it; Display.setAuto(ctx, it) }
                        }
                    }
                }
            },
        )
        Spacer(Modifier.height(20.dp))
    }
}

// ---------------------------------------------------------------- phone keypad, recents, contacts

private val CALL_PERMS = arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG)

@Composable
fun Dialer(a: Actions, modifier: Modifier) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var number by rememberSaveable { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3_000); tick++ } }
    val granted = remember(tick) { ctx.granted(CALL_PERMS) }
    fun call(n: String) { if (n.isNotBlank() && !Calls.call(ctx, n)) a.toast(R.string.no_phone_app) }

    Panel(modifier, padding = 18.dp) {
        Column(Modifier.fillMaxSize()) {
            Segmented(
                listOf(stringResource(R.string.keypad), stringResource(R.string.recents), stringResource(R.string.contacts)), tab,
            ) { tab = it }
            Spacer(Modifier.height(12.dp))
            if (!granted) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                    Text(stringResource(R.string.calls_need_permission), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
                    Pill(stringResource(R.string.allow), Modifier.clickable { a.ask(*CALL_PERMS) }, C.OnAccent, C.Accent)
                }
            }
            when (tab) {
                0 -> Keypad(number, { number = it }) { call(number) }
                1 -> {
                    val list = remember(tick) { Calls.recents(ctx) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        if (list.isEmpty()) Text(stringResource(R.string.no_recents), color = C.Dim, style = MaterialTheme.typography.bodyLarge)
                        list.forEach { r ->
                            val missed = r.type == CallLog.Calls.MISSED_TYPE
                            ListRow(
                                Ic.History, r.name ?: r.number,
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(r.time)),
                                trailing = { if (missed) Pill(stringResource(R.string.missed), color = C.Warm) },
                            ) { call(r.number) }
                        }
                    }
                }
                else -> {
                    var q by rememberSaveable { mutableStateOf("") }
                    BasicTextField(
                        q, { q = it }, singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = C.Text), cursorBrush = SolidColor(C.Accent),
                        modifier = Modifier.fillMaxWidth().clip(C.Small).background(C.Button).padding(12.dp),
                        decorationBox = { inner -> Box { if (q.isEmpty()) Text(stringResource(R.string.search_contacts), color = C.Dim); inner() } },
                    )
                    Spacer(Modifier.height(8.dp))
                    val list = remember(q, tick) { Calls.contacts(ctx, q) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        if (list.isEmpty()) Text(stringResource(R.string.no_contacts), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                        list.forEach { c -> ListRow(Ic.Person, c.name, c.number) { call(c.number) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Keypad(number: String, set: (String) -> Unit, onCall: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            number.ifEmpty { " " }, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp),
            color = C.Text, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (number.isNotEmpty()) RoundButton(Ic.Backspace, "Delete", { set(number.dropLast(1)) }, size = 48.dp)
    }
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.chunked(3).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().chip(C.Small).clickable { set(number + k) }.semantics { contentDescription = k },
                        contentAlignment = Alignment.Center,
                    ) { Text(k, style = MaterialTheme.typography.headlineMedium, color = C.Text, fontWeight = FontWeight.Medium) }
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    val callText = stringResource(R.string.call)
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(BtnShape).background(C.Ok).clickable(onClick = onCall).semantics { contentDescription = callText },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Call, null, tint = androidx.compose.ui.graphics.Color.White)
            Spacer(Modifier.width(10.dp))
            Text(callText, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}
