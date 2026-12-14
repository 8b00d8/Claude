package io.github.opendrive.byd.ui

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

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

/**
 * A live Google map of where the car is: Google's own embedded map page, so it needs no key and
 * no Google Maps app. The map follows the car; pinch and drag work inside it.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapCard(a: Actions, modifier: Modifier, editing: Boolean) {
    val c = LocalContext.current
    var allowed by remember { mutableStateOf(c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    // checked again when OpenDrive comes back (after Android's location question)
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(life) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME)
                allowed = c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
        life.lifecycle.addObserver(o); onDispose { life.lifecycle.removeObserver(o) }
    }
    val pos by rememberPosition(allowed)
    // the map moves only when the car has moved a little, so it does not reload all the time
    var shown by remember { mutableStateOf<Location?>(null) }
    LaunchedEffect(pos) { val p = pos; if (p != null && (shown == null || shown!!.distanceTo(p) > 60f)) shown = p }
    // Google Maps' own website, as Chrome shows it, centred on the car
    val url = shown?.let { "https://www.google.com/maps/@%.6f,%.6f,16z".format(java.util.Locale.US, it.latitude, it.longitude) }
        ?: "https://www.google.com/maps/"
    val shape = RoundedCornerShape(Od.Radius)
    Box(modifier.clip(shape).background(Od.Card)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.setGeolocationEnabled(true)
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    webViewClient = object : WebViewClient() {
                        // "Open in the app" links stay inside the card; only web pages load here
                        override fun shouldOverrideUrlLoading(v: WebView, r: android.webkit.WebResourceRequest): Boolean =
                            r.url.scheme != "https" && r.url.scheme != "http"
                        override fun onPageFinished(v: WebView, u: String) { android.util.Log.i("OpenDriveMap", "loaded $u  title=${v.title}") }
                        override fun onReceivedError(v: WebView, r: android.webkit.WebResourceRequest, e: android.webkit.WebResourceError) {
                            if (r.isForMainFrame) android.util.Log.w("OpenDriveMap", "error ${e.errorCode} ${e.description} for ${r.url}")
                        }
                    }
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onGeolocationPermissionsShowPrompt(origin: String, cb: android.webkit.GeolocationPermissions.Callback) = cb.invoke(origin, true, false)
                    }
                }
            },
            update = { w -> if (w.tag != url) { w.tag = url; w.loadUrl(url) } },
            modifier = Modifier.fillMaxSize(),
        )
        // while editing the home, the card is moved, not the map
        if (editing) Box(Modifier.fillMaxSize().pointerInput(Unit) {})
        Row(
            Modifier.align(Alignment.BottomStart).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!allowed) Chip(Icons.Outlined.MyLocation, "Allow location") {
                (c as? android.app.Activity)?.requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 77)
            }
            if (!editing) Chip(Icons.Outlined.Navigation, "Open Maps") { a.maps(null) }
        }
    }
}

@Composable
private fun Chip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(50)).background(Color(0xE6101418)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    T(text, 16.sp, Color.White, FontWeight.Medium)
}
