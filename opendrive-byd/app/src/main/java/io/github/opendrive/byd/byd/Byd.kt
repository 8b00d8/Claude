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
    /** Words looked for in the names of the car's hidden windows (no icon in the app list). */
    val hidden: List<String> = emptyList(),
) {
    SETTINGS("Settings", Settings.ACTION_SETTINGS, listOf("settings"), listOf("settings")),
    WIFI("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, listOf("settings"), listOf("settings"), listOf("wifi", "wlan")),
    BLUETOOTH("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, listOf("settings"), listOf("settings"), listOf("bluetooth", "btsetting", "btconnect", "btmain", "btdevice")),
    SOUND("Sound", Settings.ACTION_SOUND_SETTINGS, listOf("settings"), listOf("settings"), listOf("sound", "audio", "volume")),
    DISPLAY("Display", Settings.ACTION_DISPLAY_SETTINGS, listOf("settings"), listOf("settings"), listOf("display", "brightness")),
    PHONE("Phone", null, listOf("btphone", "bluetoothphone", "dialer", "phone", "contacts"), listOf("phone", "dialer", "telephone"), listOf("btphone", "dialer", "phone")),
    CLIMATE("Climate", null, listOf("hvac", "aircondition", "climate", "airconditioner", ".ac"), listOf("climate", "air condition", "a/c", "air"), listOf("hvac", "aircondition", "climate")),
    ENERGY("Energy", null, listOf("energy", "power", "charging"), listOf("energy", "charging"), listOf("energy")),
    VEHICLE("Vehicle", null, listOf("vehiclesetting", "carsetting", "vehicle", "carcontrol", "bodywork"), listOf("vehicle", "car settings", "car control"), listOf("vehiclesetting", "carsetting", "vehicle")),
    MUSIC("Music", null, listOf("music", "localmedia", "media"), listOf("music"), listOf("music", "localmedia")),
    RADIO("Radio", null, listOf("radio", ".fm"), listOf("radio", "fm"), listOf("radio")),
    NAVIGATION("Maps", null, listOf("navi", "maps", "map"), listOf("navigation", "maps", "map")),
    /** The car's own 360 / panoramic camera view (com.byd.avc on DiLink 3 and 4). Never a plain phone camera app. */
    CAMERA("360 camera", null, listOf(".avc", ".avm", "panorama", "bydcamera", "cameramanager", "auto_camera"),
        listOf("360", "panorama", "panoramic", "surround view", "avm")),
    ;
}

object Byd {

    /** What a shortcut opens: the first of [candidates]. */
    fun intentFor(c: Context, t: BydTarget, prefs: Prefs = Prefs(c)): Intent? = candidates(c, t, prefs).firstOrNull()

    /**
     * Everything that can open [t], best first: the driver's choice, Android's page for it (unless the
     * car answers with its "not supported" screen), the car's hidden window for it inside BYD's software,
     * the best-matching app, and for settings pages the car's settings themselves.
     */
    fun candidates(c: Context, t: BydTarget, prefs: Prefs = Prefs(c)): List<Intent> {
        val pm = c.packageManager
        val out = mutableListOf<Intent>()
        prefs.target(t.name)?.let { key -> componentIntent(c, key)?.let { out += it } }
        t.action?.let { a ->
            // a fresh task, so the car's settings open on this page and not on whatever was shown last
            val i = Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val info = runCatching { pm.resolveActivity(i, 0)?.activityInfo }.getOrNull()
            if (info != null && !fake(info.name)) out += i
        }
        // a settings page: its own hidden window beats the plain settings app; a car app: its icon first
        val app = findApp(c, t)?.let { componentIntent(c, it) }
        if (t.action == null) app?.let { out += it }
        hiddenWindow(c, t)?.let { out += it }
        if (t.action != null) app?.let { out += it }
        if (t.action != null) {
            val s = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (pm.resolveActivity(s, 0) != null) out += s
        }
        return out
    }

    /** Opens the car's own window for [t], trying each way until one opens. False only when none does. */
    fun open(c: Context, t: BydTarget): Boolean = candidates(c, t).any { i ->
        runCatching { c.startActivity(i); true }
            .onFailure { android.util.Log.w("OpenDriveByd", "${t.name}: ${i.component ?: i.action} refused (${it.javaClass.simpleName})") }
            .getOrDefault(false)
            .also { if (it) android.util.Log.i("OpenDriveByd", "${t.name}: opened ${i.component ?: i.action}") }
    }

    /** The car's "this is not supported" / "not found" screens, which answer pages the car does not have. */
    private fun fake(cls: String) = cls.lowercase().let { n -> listOf("unsupport", "notsupport", "notfound", "nofound", "notexist").any { it in n } }

    /** Found once per start: looking through the car's software takes a moment. */
    private val hiddenFound = java.util.concurrent.ConcurrentHashMap<BydTarget, String>()

    /**
     * The car's window for [t] that has no icon in the app list: an activity inside BYD's own software
     * (or Android's settings) whose name says what it is, and that other apps may open.
     */
    fun hiddenWindow(c: Context, t: BydTarget): Intent? {
        if (t.hidden.isEmpty()) return null
        val key = hiddenFound[t] ?: run {
            val pm = c.packageManager
            val pkgs = runCatching { pm.getInstalledPackages(0).map { it.packageName } }.getOrDefault(emptyList())
                .filter { p -> p != c.packageName && ("byd" in p || "dilink" in p || p == "com.android.settings" || p.startsWith("com.android.bluetooth")) }
            var best: String? = null
            var bestScore = 0
            for (p in pkgs) {
                @Suppress("DEPRECATION")
                val acts = runCatching { pm.getPackageInfo(p, PackageManager.GET_ACTIVITIES).activities }.getOrNull() ?: continue
                for (a in acts) {
                    if (!a.exported || !a.enabled || a.permission != null) continue
                    val n = a.name.substringAfterLast('.').lowercase()
                    if (fake(n) || t.hidden.none { it in n }) continue
                    var sc = 10
                    if ("byd" in p || "dilink" in p) sc += 6
                    if (t.hidden.first() in n) sc += 3
                    if (n.endsWith("activity")) sc += 2
                    if ("main" in n || "setting" in n || "home" in n) sc += 2
                    if (listOf("dialog", "test", "debug", "receiver", "service", "pair", "detail").any { it in n }) sc -= 8
                    sc -= n.length / 12
                    if (sc > bestScore) { bestScore = sc; best = "$p/${a.name}" }
                }
            }
            android.util.Log.i("OpenDriveByd", "${t.name}: hidden window ${best ?: "none"}")
            (best ?: "").also { hiddenFound[t] = it }
        }
        if (key.isEmpty()) return null
        val (p, cls) = key.split('/', limit = 2)
        return Intent().setClassName(p, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
