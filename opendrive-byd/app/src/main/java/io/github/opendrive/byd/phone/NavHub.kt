package io.github.opendrive.byd.phone

import android.app.PendingIntent
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The route being driven, read from the navigation app's own notification (Google Maps, Waze...):
 * the next turn, the distance to it and the time and arrival left. Null when nothing is navigating.
 */
data class Nav(
    val app: String,
    val key: String,
    /** e.g. "300 m" or "Turn right". */
    val title: String,
    /** e.g. "onto Main Street" or "Toward Airport". */
    val text: String,
    /** e.g. "12 min · 5.3 km · 10:45 arrival". */
    val sub: String,
    val arrow: Bitmap?,
    val open: PendingIntent?,
)

object NavHub {
    val APPS = setOf("com.google.android.apps.maps", "com.waze", "com.here.app.maps", "com.sygic.aura", "com.mapbox.navigation", "net.osmand", "net.osmand.plus")

    private val _now = MutableStateFlow<Nav?>(null)
    val now: StateFlow<Nav?> = _now.asStateFlow()

    fun set(n: Nav) { _now.value = n }
    fun clear(key: String) { if (_now.value?.key == key) _now.value = null }
}
