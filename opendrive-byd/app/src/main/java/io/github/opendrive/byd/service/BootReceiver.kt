package io.github.opendrive.byd.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.opendrive.byd.MainActivity
import io.github.opendrive.byd.Prefs

/** Starts OpenDrive and its Home button as soon as the head unit has booted. */
class BootReceiver : BroadcastReceiver() {
    private fun isHome(c: Context) = runCatching {
        c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == c.packageName
    }.getOrDefault(false)

    override fun onReceive(context: Context, intent: Intent) {
        HubService.sync(context)
        val p = Prefs(context)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // OpenDrive updated itself: open the new version right away
            if (p.updating) MainActivity.open(context, MainActivity.PAGE_LAUNCHER)
        } else if (p.autostart && !isHome(context)) {
            // as the Home app Android opens OpenDrive by itself; only when another home is set
            MainActivity.open(context, MainActivity.PAGE_HOME)
        }
    }
}
