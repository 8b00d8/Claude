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
 */
class HomeGuardService : AccessibilityService() {

    private var stockHomes: Set<String> = emptySet()
    private var last = 0L

    override fun onServiceConnected() {
        stockHomes = findStockHomes(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in stockHomes) return
        if (!Prefs(this).replaceHome) return
        val now = SystemClock.elapsedRealtime()
        if (now - last < 800) return
        last = now
        MainActivity.open(this, MainActivity.PAGE_DASH)
    }

    override fun onInterrupt() {}

    companion object {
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
