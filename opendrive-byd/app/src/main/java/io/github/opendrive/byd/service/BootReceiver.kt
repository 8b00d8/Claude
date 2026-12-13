package io.github.opendrive.byd.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.opendrive.byd.MainActivity
import io.github.opendrive.byd.Prefs

/** Starts OpenDrive and its Home button as soon as the head unit has booted. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HubService.sync(context)
        val p = Prefs(context)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // OpenDrive updated itself: open the new version right away
            if (p.updating) MainActivity.open(context, MainActivity.PAGE_LAUNCHER)
        } else if (p.autostart) {
            MainActivity.open(context, MainActivity.PAGE_HOME)
        }
    }
}
