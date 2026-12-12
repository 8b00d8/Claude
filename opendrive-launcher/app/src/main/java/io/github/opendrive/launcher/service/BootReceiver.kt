package io.github.opendrive.launcher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.opendrive.launcher.MainActivity
import io.github.opendrive.launcher.Prefs

/** Starts OpenDrive and its home button as soon as the head unit has booted. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HubService.sync(context)
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && Prefs(context).autostart) {
            MainActivity.open(context, MainActivity.PAGE_DASH, welcome = true)
        }
    }
}
