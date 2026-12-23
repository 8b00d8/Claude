package io.github.opendrive.byd.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.opendrive.byd.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

data class AppEntry(
    val key: String, // "package/activity"
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
    /** The same icon filling a whole square, so every app can be cut to one shape (the Clean look). */
    val tile: ImageBitmap = icon,
    /** Came with the car (not installed by the driver). */
    val system: Boolean = false,
)

class AppRepository(private val context: Context, private val prefs: Prefs) {

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    private val _pinned = MutableStateFlow<List<String>>(emptyList())
    val pinned: StateFlow<List<String>> = _pinned

    suspend fun load() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != context.packageName }
            .mapNotNull { ri ->
                try {
                    val ai = ri.activityInfo
                    val drawable = ri.loadIcon(pm)
                    AppEntry(
                        key = "${ai.packageName}/${ai.name}",
                        packageName = ai.packageName,
                        label = ri.loadLabel(pm).toString(),
                        icon = drawable.toBitmap(192, 192).asImageBitmap(),
                        tile = square(drawable, 192).asImageBitmap(),
                        system = (ai.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                    )
                } catch (t: Throwable) {
                    null
                }
            }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase() }
        _apps.value = list
        _pinned.value = prefs.pinned ?: defaultPins(list).also { prefs.pinned = it }
    }

    /**
     * An icon that fills the square to its corners. Android's layered icons are drawn without their
     * mask; an older icon with its own outline sits on a plain light tile instead.
     */
    private fun square(d: android.graphics.drawable.Drawable, size: Int): android.graphics.Bitmap {
        val out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        if (d is android.graphics.drawable.AdaptiveIconDrawable) {
            // the layers are 108 wide with the middle 72 on show
            val over = size / 4
            listOfNotNull(d.background, d.foreground).forEach { it.setBounds(-over, -over, size + over, size + over); it.draw(canvas) }
            return out
        }
        val own = d.toBitmap(size, size)
        val inset = size / 16
        val full = listOf(inset to inset, size - 1 - inset to inset, inset to size - 1 - inset, size - 1 - inset to size - 1 - inset)
            .all { (x, y) -> android.graphics.Color.alpha(own.getPixel(x, y)) > 250 }
        if (full) return own
        canvas.drawColor(android.graphics.Color.WHITE)
        val m = size / 9f
        canvas.drawBitmap(own, null, android.graphics.RectF(m, m, size - m, size - m), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun defaultPins(list: List<AppEntry>): List<String> {
        val preferred = listOf(
            "com.google.android.apps.maps", "com.waze", "com.spotify.music",
            "com.google.android.apps.youtube.music", "com.google.android.youtube",
            "com.joox.android", "com.android.chrome", "org.videolan.vlc",
            "com.android.settings", "com.android.vending",
        )
        val byPkg = list.groupBy { it.packageName }
        val picks = preferred.mapNotNull { byPkg[it]?.firstOrNull()?.key }.toMutableList()
        for (a in list) {
            if (picks.size >= 4) break
            if (a.key !in picks) picks += a.key
        }
        return picks.take(4)
    }

    /** The dock again from the settings (after a driver profile is picked). */
    fun reloadPins() { prefs.pinned?.let { _pinned.value = it } }

    /** Returns true if the app is now pinned. */
    fun togglePin(key: String): Boolean {
        val cur = _pinned.value.toMutableList()
        val nowPinned = if (key in cur) { cur.remove(key); false } else { cur.add(key); true }
        _pinned.value = cur
        prefs.pinned = cur
        return nowPinned
    }

    /** Moves a pinned item one place left (-1) or right (+1) in the dock. */
    fun movePin(key: String, dir: Int) {
        val cur = _pinned.value.toMutableList()
        val i = cur.indexOf(key); val j = i + dir
        if (i < 0 || j !in cur.indices) return
        cur[i] = cur[j].also { cur[j] = cur[i] }
        _pinned.value = cur
        prefs.pinned = cur
    }

    fun launch(entry: AppEntry) {
        val (pkg, cls) = entry.key.split('/', limit = 2)
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(pkg, cls))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            context.startActivity(i)
        } catch (t: Throwable) {
            context.packageManager.getLaunchIntentForPackage(pkg)?.let {
                runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}
