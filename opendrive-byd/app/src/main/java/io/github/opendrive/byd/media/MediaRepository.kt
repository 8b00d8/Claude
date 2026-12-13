package io.github.opendrive.byd.media

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NowPlaying(
    val hasAccess: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val appPackage: String? = null,
    val art: Bitmap? = null,
    val playing: Boolean = false,
)

class MediaRepository(private val context: Context) {

    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state

    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, io.github.opendrive.byd.phone.NotificationListener::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var listening = false

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = pickController(null)
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pickController(list) }

    fun hasAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    // ---- without notification access (cars often hide that switch) ----
    // Buttons press the media keys, exactly like the steering-wheel buttons; no permission is needed.
    // Song names come from the "now playing" broadcasts many music apps send.
    private val audio = context.getSystemService(AudioManager::class.java)
    private var heard: NowPlaying? = null
    private var basicOn = false

    private val metaReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val title = i.getStringExtra("track") ?: i.getStringExtra("title") ?: heard?.title
            val artist = i.getStringExtra("artist") ?: heard?.artist
            val playing = if (i.hasExtra("playing")) i.getBooleanExtra("playing", false) else (heard?.playing ?: false)
            heard = NowPlaying(hasAccess = false, title = title, artist = artist, playing = playing)
            if (controller == null) publishBasic()
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            if (controller == null) publishBasic()
            main.postDelayed(this, 1500)
        }
    }

    private fun publishBasic() {
        val h = heard
        val active = runCatching { audio.isMusicActive }.getOrDefault(false)
        _state.value = NowPlaying(hasAccess = false, title = h?.title, artist = h?.artist, playing = active)
    }

    private fun startBasic() {
        if (basicOn) return
        basicOn = true
        val f = IntentFilter().apply {
            listOf(
                "com.android.music.metachanged", "com.android.music.playstatechanged",
                "com.spotify.music.metadatachanged", "com.spotify.music.playbackstatechanged",
                "com.sec.android.app.music.metachanged", "com.miui.player.metachanged",
                "com.htc.music.metachanged", "com.amazon.mp3.metachanged", "fm.last.android.metachanged",
                "com.byd.music.metachanged", "com.byd.mediacenter.metachanged",
            ).forEach(::addAction)
        }
        runCatching { context.registerReceiver(metaReceiver, f) }
        main.post(poll)
    }

    private fun stopBasic() {
        if (!basicOn) return
        basicOn = false
        runCatching { context.unregisterReceiver(metaReceiver) }
        main.removeCallbacks(poll)
    }

    private fun key(code: Int) {
        val t = SystemClock.uptimeMillis()
        runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
            audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
        }
        main.postDelayed({ if (controller == null) publishBasic() }, 600)
    }

    fun start() {
        startBasic()
        if (!hasAccess()) {
            publishBasic()
            return
        }
        try {
            if (!listening) {
                msm.addOnActiveSessionsChangedListener(sessionsListener, component, main)
                listening = true
            }
            pickController(msm.getActiveSessions(component))
        } catch (t: SecurityException) {
            publishBasic()
        }
    }

    fun stop() {
        stopBasic()
        if (listening) runCatching { msm.removeOnActiveSessionsChangedListener(sessionsListener) }
        listening = false
        controller?.unregisterCallback(controllerCallback)
        controller = null
    }

    private fun pickController(list: List<MediaController>?) {
        val sessions = list ?: runCatching { msm.getActiveSessions(component) }.getOrNull() ?: emptyList()
        val best = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(controllerCallback)
            controller = best
            best?.registerCallback(controllerCallback, main)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) { publishBasic(); return }
        val md = c?.metadata
        _state.value = NowPlaying(
            hasAccess = true,
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            appPackage = c?.packageName,
            art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART),
            playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING,
        )
    }

    fun playPause() {
        val c = controller ?: return key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun next() { controller?.transportControls?.skipToNext() ?: key(KeyEvent.KEYCODE_MEDIA_NEXT) }
    fun previous() { controller?.transportControls?.skipToPrevious() ?: key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
}
