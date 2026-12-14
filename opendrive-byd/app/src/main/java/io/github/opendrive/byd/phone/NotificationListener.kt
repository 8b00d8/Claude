package io.github.opendrive.byd.phone

import android.app.Notification
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap

/**
 * Notification access does two jobs: Android only lets an app read other apps' media sessions
 * (title, artwork, play/pause) once this is granted, and it lets the launcher show messages and
 * calls that reach the head unit, including those the car's own Bluetooth phone app posts for
 * the connected phone.
 */
class NotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        runCatching { activeNotifications?.forEach { handle(it, banner = false) } }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn, banner = true)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        NoticeHub.remove(ID + sbn.key)
        NavHub.clear(sbn.key)
    }

    /** A navigation app's ongoing notification: the next turn, kept for the home's Navigation card. */
    private fun navigation(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName !in NavHub.APPS || !sbn.isOngoing) return false
        val n = sbn.notification ?: return true
        val ex = n.extras ?: return true
        fun s(k: String) = ex.getCharSequence(k)?.toString()?.trim().orEmpty()
        val title = s(Notification.EXTRA_TITLE)
        val text = s(Notification.EXTRA_BIG_TEXT).ifEmpty { s(Notification.EXTRA_TEXT) }
        val sub = s(Notification.EXTRA_SUB_TEXT).ifEmpty { s(Notification.EXTRA_INFO_TEXT) }
        if (title.isEmpty() && text.isEmpty()) return true
        val arrow = runCatching {
            n.getLargeIcon()?.loadDrawable(this)?.let { d ->
                d.toBitmap(160, 160)
            }
        }.getOrNull()
        NavHub.set(Nav(sbn.packageName, sbn.key, title, text, sub, arrow, n.contentIntent))
        android.util.Log.i("OpenDriveNav", "route: $title | $text | $sub")
        return true
    }

    private fun handle(sbn: StatusBarNotification, banner: Boolean) {
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName) return
        if (navigation(sbn)) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val call = n.category == Notification.CATEGORY_CALL
        if (sbn.isOngoing && !call) return // music players, navigation, downloads...
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS) return
        if (!call && sbn.packageName in SYSTEM) return
        val ex = n.extras ?: return
        if (ex.getInt(Notification.EXTRA_PROGRESS_MAX) > 0 || ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) return
        // quiet notifications (keyboard hints, sync status, "downloading"...) are not messages
        if (!call) {
            val r = NotificationListenerService.Ranking()
            if (currentRanking?.getRanking(sbn.key, r) == true && r.importance < NotificationManager.IMPORTANCE_DEFAULT) return
        }
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, PackageManager.GET_META_DATA)).toString()
        }.getOrDefault(sbn.packageName)

        val actions = n.actions.orEmpty().take(2).mapNotNull { a ->
            val label = a.title?.toString() ?: return@mapNotNull null
            NoticeAction(label) { runCatching { a.actionIntent.send() } }
        }
        NoticeHub.post(
            Notice(
                id = ID + sbn.key,
                source = Notice.Source.CAR,
                app = sbn.packageName,
                appName = appName,
                title = title,
                text = text,
                time = sbn.postTime,
                call = call,
                actions = actions,
                dismiss = { runCatching { instance?.cancelNotification(sbn.key) } },
            ),
            banner = banner,
        )
    }

    companion object {
        private const val ID = "a:"
        /** Android itself, the status bar and app stores: never messages. */
        private val SYSTEM = setOf("android", "com.android.systemui", "com.android.vending", "com.google.android.gms", "com.android.providers.downloads")
        @Volatile var instance: NotificationListener? = null
    }
}
