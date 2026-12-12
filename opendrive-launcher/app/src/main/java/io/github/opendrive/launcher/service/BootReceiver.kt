package io.github.opendrive.launcher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.opendrive.launcher.MainActivity
import io.github.opendrive.launcher.Prefs

/** Starts the floating button and (optionally) the launcher itself when the head unit boots. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FloatingHomeService.sync(context)
        val boot = intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        if (boot && Prefs(context).autostart) {
            runCatching {
                context.startActivity(
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
