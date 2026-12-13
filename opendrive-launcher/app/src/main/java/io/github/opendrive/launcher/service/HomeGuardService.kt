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
            else -> carAppPage(pkg)?.takeIf {
                prefs.replaceSettings && System.currentTimeMillis() >= prefs.allowSystemUntil &&
                    // never cover a ringing or active call, or a call screen: the driver must be able to answer and hang up
                    !inCall() && "call" !in event.className?.toString().orEmpty().lowercase()
            } ?: return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - last < 800) return
        last = now
        android.util.Log.i("OpenDriveGuard", "$pkg/${event.className} -> $target")
        MainActivity.open(this, target)
    }

    private fun inCall(): Boolean = runCatching {
        val m = getSystemService(android.media.AudioManager::class.java).mode
        m == android.media.AudioManager.MODE_RINGTONE || m == android.media.AudioManager.MODE_IN_CALL || m == android.media.AudioManager.MODE_IN_COMMUNICATION
    }.getOrDefault(true)

    override fun onInterrupt() {}

    companion object {
        /** Android's and the car's settings apps (BYD names vary by firmware, so match loosely). */
        fun isSettingsApp(pkg: String): Boolean {
            val p = pkg.lowercase()
            return p == "com.android.settings" || p.endsWith(".settings") || (p.contains("setting") && !p.contains("provider"))
        }

        /**
         * The car's own phone, climate and energy apps open OpenDrive's page instead. Names vary by
         * firmware, so they are matched loosely. The car's camera app is left alone on purpose: if
         * OpenDrive cannot get the camera picture, taking it over would leave the driver without one.
         */
        fun carAppPage(pkg: String): String? {
            val p = pkg.lowercase()
            if (p.startsWith("io.github.opendrive") || p == "com.android.phone" || p == "com.android.server.telecom") return null
            return when {
                "btphone" in p || "bluetoothphone" in p || p.endsWith(".dialer") || p.endsWith(".phone") || "contacts" in p -> MainActivity.PAGE_PHONE
                "hvac" in p || "aircondition" in p || "climate" in p || p.endsWith(".ac") || ".ac." in p -> MainActivity.PAGE_CLIMATE
                "energy" in p || "charging" in p -> MainActivity.PAGE_ENERGY
                "vehicle" in p && "setting" !in p -> MainActivity.PAGE_CAR
                else -> null
            }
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
