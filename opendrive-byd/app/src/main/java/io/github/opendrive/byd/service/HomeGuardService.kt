package io.github.opendrive.byd.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import io.github.opendrive.byd.MainActivity
import io.github.opendrive.byd.Prefs

/**
 * Replaces the stock DiLink home screen even on firmware that does not let you pick another home
 * app: when the stock launcher comes to the front, OpenDrive opens on top of it. Nothing else is
 * touched: the car's settings, phone, climate and camera apps always stay the car's own.
 * Only which app is in front is checked; no screen content is read.
 */
class HomeGuardService : AccessibilityService() {

    private var stockHomes: Set<String> = emptySet()
    private var last = 0L
    private val prefs by lazy { Prefs(this) }

    override fun onServiceConnected() {
        stockHomes = findStockHomes(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in stockHomes || !prefs.replaceHome || HubService.reversing || HubService.visitingStock) return
        val now = SystemClock.elapsedRealtime()
        if (now - last < 800) return
        last = now
        MainActivity.open(this, MainActivity.PAGE_HOME)
    }

    override fun onInterrupt() {}

    companion object {
        /** Every home-screen app on the device except OpenDrive and the boot-time placeholder. */
        fun findStockHomes(c: Context): Set<String> {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return c.packageManager.queryIntentActivities(i, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .filter { it != c.packageName && it != "com.android.settings" && !it.startsWith("io.github.opendrive") }
                .toSet()
        }

        fun isEnabled(c: Context): Boolean {
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.startsWith(c.packageName + "/") }
        }
    }
}
