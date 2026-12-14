package io.github.opendrive.byd.ui

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Where the car is, kept up to date while the card is on screen (GPS, else the network). */
@SuppressLint("MissingPermission")
@Composable
private fun rememberPosition(allowed: Boolean): State<Location?> {
    val c = LocalContext.current
    val pos = remember { mutableStateOf<Location?>(null) }
    DisposableEffect(allowed) {
        val lm = c.getSystemService(LocationManager::class.java)
        val l = object : LocationListener {
            override fun onLocationChanged(loc: Location) { pos.value = loc }
            override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
        }
        if (allowed && lm != null) {
            pos.value = runCatching { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } }.getOrNull()
            lm.getProviders(true).filter { it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER }.forEach { p ->
                runCatching { lm.requestLocationUpdates(p, 5_000L, 15f, l, android.os.Looper.getMainLooper()) }
            }
        }
        onDispose { runCatching { lm?.removeUpdates(l) } }
    }
    return pos
}

/** Map pictures (256 px squares, shown at 2x), kept in memory once downloaded. */
private object Tiles {
    private val cache = object : android.util.LruCache<String, android.graphics.Bitmap>(80) {}
    private val loading = java.util.Collections.synchronizedSet(HashSet<String>())
    /** OpenStreetMap's own map (free, no key; it asks apps to name themselves and to credit it). */
    fun url(z: Int, x: Int, y: Int) = "https://tile.openstreetmap.org/$z/$x/$y.png"
    /** At night the light map is turned dark (colours inverted, hues kept). */
    val night = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
        0.4879f, -1.2155f, -0.1224f, 0f, 216.75f,
        -0.3621f, -0.3655f, -0.1224f, 0f, 216.75f,
        -0.3621f, -1.2155f, 0.7276f, 0f, 216.75f,
        0f, 0f, 0f, 1f, 0f,
    )))
    fun get(key: String) = cache.get(key)
    /** Downloads in the background; [done] runs when a new picture is in. */
    fun fetch(key: String, url: String, done: () -> Unit) {
        if (cache.get(key) != null || !loading.add(key)) return
        Thread {
            runCatching {
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                c.setRequestProperty("User-Agent", "OpenDrive/1.0 (car launcher; https://github.com/8b00d8/Claude)")
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }?.let { cache.put(key, it) }
            }.onFailure { android.util.Log.w("OpenDriveMap", "tile $url: $it") }
            loading.remove(key)
            android.os.Handler(android.os.Looper.getMainLooper()).post(done)
        }.start()
    }
}

/**
 * A live map of where the car is, drawn by OpenDrive itself from map pictures (OpenStreetMap data),
 * so it needs no key and no app. It follows the car and turns dark at night with the theme.
 * Open Maps opens Google Maps for directions.
 */
@Composable
fun MapCard(ui: Ui, a: Actions, modifier: Modifier, editing: Boolean) {
    val c = LocalContext.current
    fun granted() = c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(life) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = granted() }
        life.lifecycle.addObserver(o); onDispose { life.lifecycle.removeObserver(o) }
    }
    val pos by rememberPosition(allowed)
    val dark = !Od.light
    val shape = RoundedCornerShape(Od.Radius)
    LaunchedEffect(pos) { pos?.let { android.util.Log.i("OpenDriveMap", "position %.5f, %.5f".format(java.util.Locale.US, it.latitude, it.longitude)) } }
    // Google Maps' own live map, when the car has it
    if (ui.mapWidget != 0) Box(modifier.clip(shape)) {
        WidgetPiece(ui.mapWidget, Modifier.fillMaxSize())
        if (editing) Box(Modifier.fillMaxSize().pointerInput(Unit) {})
        RouteBanner(ui, Modifier.align(Alignment.TopStart).padding(12.dp))
        if (!editing) Row(Modifier.align(Alignment.BottomStart).padding(12.dp)) { Chip(Icons.Outlined.Navigation, "Open Maps") { a.maps(null) } }
    } else {
        // Google's map, as websites show it (no key needed); OpenStreetMap only if Google's will not load
        // Google's embedded map stays blank inside Android's web view (seen in the test): until that is
        // solved, OpenDrive's own map is shown, so the card is never empty
        var failed by remember { mutableStateOf(true) }
        if (!failed) Box(modifier.clip(shape).background(Color(0xFFE8EAED))) {
            GoogleWebMap(pos, Modifier.fillMaxSize()) { failed = true }
            if (editing) Box(Modifier.fillMaxSize().pointerInput(Unit) {})
            RouteBanner(ui, Modifier.align(Alignment.TopStart).padding(12.dp))
            Row(Modifier.align(Alignment.BottomStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!allowed) Chip(Icons.Outlined.MyLocation, "Allow location") {
                    (c as? android.app.Activity)?.requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 77)
                }
                if (!editing) Chip(Icons.Outlined.Navigation, "Open Maps") { a.maps(null) }
            }
        } else OwnMap(ui, a, modifier, editing, allowed, pos, dark)
    }
}

/**
 * Google's embedded map centred on the car, in a small page of OpenDrive's own (Google only shows
 * it inside a frame of another site). It moves with the car once it has gone a little way.
 */
@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GoogleWebMap(pos: Location?, modifier: Modifier, onFail: () -> Unit) {
    var shown by remember { mutableStateOf<Location?>(null) }
    LaunchedEffect(pos) { val p = pos; if (p != null && (shown == null || shown!!.distanceTo(p) > 150f)) shown = p }
    val q = shown?.let { "%.6f,%.6f".format(java.util.Locale.US, it.latitude, it.longitude) }
    val src = if (q != null) "https://maps.google.com/maps?q=$q&z=15&output=embed" else "https://maps.google.com/maps?z=3&output=embed"
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            android.webkit.WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                setBackgroundColor(android.graphics.Color.rgb(232, 234, 237))
                // Google's map in a frame needs its own cookies, which Android's web view blocks in frames by default
                android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: android.webkit.WebView, r: android.webkit.WebResourceRequest) = true
                    override fun onPageFinished(v: android.webkit.WebView, u: String) { android.util.Log.i("OpenDriveMap", "google map page ready") }
                    override fun onReceivedError(v: android.webkit.WebView, r: android.webkit.WebResourceRequest, e: android.webkit.WebResourceError) {
                        android.util.Log.w("OpenDriveMap", "google map: ${e.errorCode} ${e.description} ${r.url}")
                        if (r.isForMainFrame || r.url.host?.contains("google") == true && r.url.path?.startsWith("/maps") == true) onFail()
                    }
                }
                webChromeClient = object : android.webkit.WebChromeClient() {
                    override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean { android.util.Log.i("OpenDriveMap", "page: ${m.message()}"); return true }
                }
            }
        },
        update = { w ->
            if (w.tag != src) {
                w.tag = src
                val html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>" +
                    "<style>html,body{margin:0;height:100%;overflow:hidden;background:#e8eaed}iframe{border:0;width:100%;height:100%;display:block}</style></head>" +
                    "<body><iframe src='" + src.replace("&", "&amp;") + "' loading='eager' referrerpolicy='no-referrer-when-downgrade' allowfullscreen></iframe></body></html>"
                w.loadDataWithBaseURL("https://opendrive.app/map", html, "text/html", "utf-8", null)
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun OwnMap(ui: Ui, a: Actions, modifier: Modifier, editing: Boolean, allowed: Boolean, pos: Location?, dark: Boolean) {
    val c = LocalContext.current
    var zoom by remember { mutableStateOf(16) }
    var tick by remember { mutableStateOf(0) }
    val shape = RoundedCornerShape(Od.Radius)
    val hasGoogle = ui.apps.any { it.packageName == "com.google.android.apps.maps" }
    Box(modifier.clip(shape).background(if (dark) Color(0xFF1B1F24) else Color(0xFFEDEAE3))) {
        val p = pos
        if (p != null) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            tick // redraw when a picture arrives
            val n = 1 shl zoom
            val lat = Math.toRadians(p.latitude)
            val fx = (p.longitude + 180.0) / 360.0 * n
            val fy = (1.0 - Math.log(Math.tan(lat) + 1.0 / Math.cos(lat)) / Math.PI) / 2.0 * n
            val tile = 256.dp.toPx() * .66f
            val cx = size.width / 2f; val cy = size.height / 2f
            val x0 = Math.floor(fx - cx / tile).toInt(); val x1 = Math.floor(fx + cx / tile).toInt()
            val y0 = Math.floor(fy - cy / tile).toInt(); val y1 = Math.floor(fy + cy / tile).toInt()
            for (tx in x0..x1) for (ty in y0..y1) {
                if (ty < 0 || ty >= n) continue
                val wx = ((tx % n) + n) % n
                val key = "$zoom/$wx/$ty"
                val left = cx + ((tx - fx) * tile).toFloat(); val top = cy + ((ty - fy) * tile).toFloat()
                val bmp = Tiles.get(key)
                if (bmp != null) drawImage(bmp.asImageBitmap(), dstOffset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(tile.toInt() + 1, tile.toInt() + 1), colorFilter = if (dark) Tiles.night else null)
                else Tiles.fetch(key, Tiles.url(zoom, wx, ty)) { tick++ }
            }
            // the car: a soft halo and a bright dot
            val accent = Color(0xFF3B8BFF)
            drawCircle(accent.copy(alpha = .18f), 34.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, cy))
            drawCircle(Color.White, 13.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, cy))
            drawCircle(accent, 9.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, cy))
        } else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.MyLocation, null, tint = Od.Dim, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(10.dp))
            T(if (allowed) "Finding where the car is…" else "Allow location to see the map", 18.sp, Od.Dim)
        }
        if (editing) Box(Modifier.fillMaxSize().pointerInput(Unit) {})
        Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!editing) {
                Round(Icons.Outlined.Add) { zoom = (zoom + 1).coerceAtMost(19) }
                Round(Icons.Outlined.Remove) { zoom = (zoom - 1).coerceAtLeast(3) }
            }
        }
        Row(Modifier.align(Alignment.BottomStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!allowed) Chip(Icons.Outlined.MyLocation, "Allow location") {
                (c as? android.app.Activity)?.requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 77)
            }
            if (!editing) Chip(Icons.Outlined.Navigation, "Open Maps") { a.maps(null) }
            if (!editing && hasGoogle) Chip(Icons.Outlined.Map, "Use Google map") { a.fix("googlemap") }
        }
        RouteBanner(ui, Modifier.align(Alignment.TopStart).padding(12.dp))
        T("© OpenStreetMap contributors", 10.sp, if (dark) Color.White.copy(alpha = .5f) else Color.Black.copy(alpha = .45f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 6.dp))
    }
}

/** While a route runs in Google Maps (or another map app): the next turn and the arrival, over the map. */
@Composable
private fun RouteBanner(ui: Ui, modifier: Modifier) {
    val nav = ui.nav ?: return
    Row(
        modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0E7C4A)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val arrow = remember(nav.arrow) { nav.arrow?.asImageBitmap() }
        if (arrow != null) androidx.compose.foundation.Image(arrow, null, Modifier.size(44.dp))
        else Icon(Icons.Outlined.Navigation, null, tint = Color.White, modifier = Modifier.size(36.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            T(nav.title, 22.sp, Color.White, FontWeight.Medium, lines = 2)
            if (nav.text.isNotBlank()) T(nav.text, 15.sp, Color.White.copy(alpha = .85f))
            if (nav.sub.isNotBlank()) T(nav.sub, 15.sp, Color.White, FontWeight.Medium)
        }
    }
}

@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(Color(0xE6101418)).clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp)) }

@Composable
private fun Chip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(50)).background(Color(0xE6101418)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    T(text, 16.sp, Color.White, FontWeight.Medium)
}
