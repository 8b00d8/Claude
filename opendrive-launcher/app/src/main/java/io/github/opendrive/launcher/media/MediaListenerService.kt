package io.github.opendrive.launcher.media

import android.service.notification.NotificationListenerService

/**
 * Empty notification listener. Android only lets apps read other apps' media sessions
 * (title, artwork, play/pause) once the user grants notification access to such a service.
 */
class MediaListenerService : NotificationListenerService()
