package io.github.opendrive.launcher.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import io.github.opendrive.launcher.MainActivity
import io.github.opendrive.launcher.Prefs

/**
 * Replaces the stock DiLink home screen even on firmware that does not let you pick another home
 * app: whenever the stock launcher comes to the front (Home key, car waking up, closing an app),
 * OpenDrive is opened on top of it straight away. Only window changes are watched; no screen
 * content is read.
 *
 * It does the same for the car's own settings app: Wi-Fi, Bluetooth, sound and display open in
 * OpenDrive's pages instead, unless OpenDrive itself just sent the driver there.
 */
class HomeGuardService : AccessibilityService() {

    private var stockHomes: Set<String> = emptySet()
    private var last = 0L

    override fun onServiceConnected() {
        android.util.Log.i("OpenDriveGuard", "connected")
        stockHomes = findStockHomes(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        val prefs = Prefs(this)
        val target = when {
            pkg in stockHomes -> if (prefs.replaceHome) MainActivity.PAGE_DASH else return
            isSettingsApp(pkg) -> {
                // a redirect screen (deep link / trampoline) comes first; the real page follows right after
                val cls = event.className?.toString().orEmpty().lowercase()
                if ("deeplink" in cls || "trampoline" in cls || cls.startsWith("android.widget.") || cls.startsWith("android.app.")) return
                if (!prefs.replaceSettings || System.currentTimeMillis() < prefs.allowSystemUntil) {
                    android.util.Log.i("OpenDriveGuard", "$pkg allowed (replace=${prefs.replaceSettings})")
                    return
                }
                settingsPage(event.className?.toString().orEmpty())
            }
            else -> return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - last < 800) return
        last = now
        android.util.Log.i("OpenDriveGuard", "$pkg/${event.className} -> $target")
        MainActivity.open(this, target)
    }

    override fun onInterrupt() {}

    companion object {
        /** Android's and the car's settings apps (BYD names vary by firmware, so match loosely). */
        fun isSettingsApp(pkg: String): Boolean {
            val p = pkg.lowercase()
            return p == "com.android.settings" || p.endsWith(".settings") || (p.contains("setting") && !p.contains("provider"))
        }

        /** Which OpenDrive page matches the settings screen that was opened. */
        fun settingsPage(cls: String): String {
            val c = cls.lowercase()
            return when {
                "wifi" in c || "wlan" in c || "network" in c || "hotspot" in c -> MainActivity.PAGE_WIFI
                "bluetooth" in c || "connecteddevice" in c || c.substringAfterLast('.').startsWith("bt") -> MainActivity.PAGE_BLUETOOTH
                "sound" in c || "volume" in c || "audio" in c || "display" in c || "bright" in c -> MainActivity.PAGE_SOUND
                else -> MainActivity.PAGE_SETTINGS
            }
        }

        /** Every home-screen app on the device except OpenDrive and the boot-time placeholder. */
        fun findStockHomes(c: Context): Set<String> {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return c.packageManager.queryIntentActivities(i, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .filter { it != c.packageName && it != "com.android.settings" }
                .toSet()
        }

        fun isEnabled(c: Context): Boolean {
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.startsWith(c.packageName + "/") }
        }
    }
}
