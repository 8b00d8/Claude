package io.github.opendrive.byd.byd

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import io.github.opendrive.byd.Prefs

/**
 * Everything OpenDrive opens is the car's own software. Settings pages are opened with Android's
 * standard settings actions, which the head unit answers with its own (BYD) settings app. The
 * car's apps (phone, climate, energy...) have different package names on different
 * DiLink versions, so they are found by name; the driver can also pick the right app by hand in
 * Launcher settings, which always wins.
 */
enum class BydTarget(
    val title: String,
    val action: String?,
    /** Words looked for in the package name. */
    val pkgWords: List<String>,
    /** Words looked for in the app's name. */
    val labelWords: List<String>,
) {
    SETTINGS("Settings", Settings.ACTION_SETTINGS, listOf("settings"), listOf("settings")),
    WIFI("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, listOf("settings"), listOf("settings")),
    BLUETOOTH("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, listOf("settings"), listOf("settings")),
    SOUND("Sound", Settings.ACTION_SOUND_SETTINGS, listOf("settings"), listOf("settings")),
    DISPLAY("Display", Settings.ACTION_DISPLAY_SETTINGS, listOf("settings"), listOf("settings")),
    PHONE("Phone", null, listOf("btphone", "bluetoothphone", "dialer", "phone", "contacts"), listOf("phone", "dialer", "telephone")),
    CLIMATE("Climate", null, listOf("hvac", "aircondition", "climate", "airconditioner", ".ac"), listOf("climate", "air condition", "a/c", "air")),
    ENERGY("Energy", null, listOf("energy", "power", "charging"), listOf("energy", "charging")),
    VEHICLE("Vehicle", null, listOf("vehiclesetting", "carsetting", "vehicle", "carcontrol", "bodywork"), listOf("vehicle", "car settings", "car control")),
    MUSIC("Music", null, listOf("music", "localmedia", "media"), listOf("music")),
    RADIO("Radio", null, listOf("radio", ".fm"), listOf("radio", "fm")),
    NAVIGATION("Maps", null, listOf("navi", "maps", "map"), listOf("navigation", "maps", "map")),
    /** The car's own 360 / panoramic camera view (com.byd.avc on DiLink 3 and 4). Never a plain phone camera app. */
    CAMERA("360 camera", null, listOf(".avc", ".avm", "panorama", "bydcamera", "cameramanager", "auto_camera"),
        listOf("360", "panorama", "panoramic", "surround view", "avm")),
    ;
}

object Byd {

    /** What a shortcut opens: the driver's choice, else the car's settings page, else the best-matching car app. */
    fun intentFor(c: Context, t: BydTarget, prefs: Prefs = Prefs(c)): Intent? {
        prefs.target(t.name)?.let { key -> componentIntent(c, key)?.let { return it } }
        t.action?.let { a ->
            // a fresh task, so the car's settings open on this page and not on whatever was shown last
            val i = Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (c.packageManager.resolveActivity(i, 0) != null) return i
        }
        return findApp(c, t)?.let { componentIntent(c, it) }
    }

    /** Opens the car's own window for [t]. Returns false when nothing on this car matches. */
    fun open(c: Context, t: BydTarget): Boolean {
        val i = intentFor(c, t) ?: return false
        return runCatching { c.startActivity(i); true }.getOrDefault(false)
    }

    /** "BYD Settings", "Air conditioner"...: the name of what [t] opens, for Launcher settings. */
    fun describe(c: Context, t: BydTarget): String? {
        val i = intentFor(c, t) ?: return null
        val pm = c.packageManager
        val ri = pm.resolveActivity(i, 0) ?: return null
        return ri.loadLabel(pm).toString()
    }

    /** The best-scoring launchable app for [t]: car (BYD/DiLink) apps first, then by package and app name. */
    fun findApp(c: Context, t: BydTarget): String? {
        val pm = c.packageManager
        val all = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
        var best: String? = null
        var bestScore = 0
        for (ri in all) {
            val pkg = ri.activityInfo.packageName
            if (pkg == c.packageName) continue
            val p = pkg.lowercase()
            val label = ri.loadLabel(pm).toString().lowercase()
            var s = 0
            if (t.pkgWords.any { w -> if (w.startsWith('.')) p.endsWith(w) else w in p }) s += 5
            if (t.labelWords.any { w -> label == w || label.startsWith("$w ") || " $w" in " $label" }) s += 4
            if (s == 0) continue
            if ("byd" in p || "dilink" in p) s += 6
            if (s > bestScore) { bestScore = s; best = "$pkg/${ri.activityInfo.name}" }
        }
        return best
    }

    fun componentIntent(c: Context, key: String): Intent? {
        val (pkg, cls) = key.split('/', limit = 2).takeIf { it.size == 2 } ?: return null
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(pkg, cls))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return if (c.packageManager.resolveActivity(i, 0) != null) i
        else c.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
