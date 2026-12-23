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
import android.media.browse.MediaBrowser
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
        override fun onSessionDestroyed() { controller = null; pickController(null) }
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pickController(list) }

    fun hasAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    // ---- music apps' own media service (no permission needed) ----
    // Music apps made for cars offer a MediaBrowserService; connecting to it gives the same controls
    // and song details as notification access. Tried for BYD's media apps first, then a few others.
    private val browsers = HashMap<String, MediaBrowser>()
    private val browsed = HashMap<String, MediaController>()

    private val browsedCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = pickController(null)
        override fun onPlaybackStateChanged(state: PlaybackState?) = pickController(null)
    }

    private fun connectBrowsers() {
        val services = runCatching {
            context.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0)
        }.getOrDefault(emptyList())
            .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
            .filter { it.packageName != context.packageName }
            .sortedBy { c ->
                val p = c.packageName
                when {
                    p == MEDIACENTER -> 0
                    "byd" in p || "dilink" in p -> 1
                    else -> 2
                }
            }
            .distinctBy { it.packageName }
            .take(5)
        for (cn in services) {
            if (cn.packageName in browsers) continue
            lateinit var b: MediaBrowser
            b = MediaBrowser(context, cn, object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() {
                    runCatching {
                        val c = MediaController(context, b.sessionToken)
                        browsed[cn.packageName]?.unregisterCallback(browsedCallback)
                        browsed[cn.packageName] = c
                        c.registerCallback(browsedCallback, main)
                    }
                    pickController(null)
                }
                override fun onConnectionFailed() { browsers.remove(cn.packageName) }
                override fun onConnectionSuspended() {
                    browsed.remove(cn.packageName)?.unregisterCallback(browsedCallback)
                    browsers.remove(cn.packageName)
                    pickController(null)
                }
            }, null)
            browsers[cn.packageName] = b
            runCatching { b.connect() }.onFailure { browsers.remove(cn.packageName) }
        }
    }

    private fun disconnectBrowsers() {
        browsed.values.forEach { runCatching { it.unregisterCallback(browsedCallback) } }
        browsed.clear()
        browsers.values.forEach { runCatching { it.disconnect() } }
        browsers.clear()
    }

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
        val byd = bydNow()
        _state.value = if (byd != null && (byd.playing || h?.title == null)) byd
            else NowPlaying(hasAccess = false, title = h?.title, artist = h?.artist, playing = active)
    }

    // ---- BYD's own media player (USB, Bluetooth music, radio), with no permission at all ----
    // DiLink adds these calls to Android's audio service; Dudu's BYD edition reads song names the same
    // way. Looked up once: on screens without them OpenDrive simply never asks again.
    private var bydCalls: Triple<java.lang.reflect.Method, java.lang.reflect.Method, java.lang.reflect.Method?>? = null
    private var bydChecked = false

    private fun bydNow(): NowPlaying? {
        if (!bydChecked) {
            bydChecked = true
            bydCalls = runCatching {
                val c = AudioManager::class.java
                Triple(c.getMethod("getPlayMediaInfo"), c.getMethod("getMediaType"), runCatching { c.getMethod("getPlayState") }.getOrNull())
            }.getOrNull()
            android.util.Log.i("OpenDriveMedia", "BYD media player calls: ${bydCalls != null}")
        }
        val (infoCall, typeCall, stateCall) = bydCalls ?: return null
        return runCatching {
            val info = infoCall.invoke(audio) ?: return null
            val type = (typeCall.invoke(audio) as? Int) ?: return null
            fun field(n: String) = runCatching { info.javaClass.getField(n).get(info) as? String }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            val name = field("fileName") ?: return null
            val playing = stateCall?.let { (it.invoke(audio) as? Int) == 0 } ?: runCatching { audio.isMusicActive }.getOrDefault(false)
            val title = name.replace(Regex("\\.(mp3|flac|wav|m4a|aac|ogg|wma|ape|mp4|mkv|avi)$", RegexOption.IGNORE_CASE), "")
            NowPlaying(hasAccess = false, title = title, artist = if (type == 1) "Radio" else field("artistName") ?: field("albumName"),
                appPackage = MEDIACENTER, playing = playing)
        }.getOrNull()
    }

    private fun startBasic() {
        main.removeCallbacks(poll)
        main.post(poll)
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
    }

    /** OpenDrive is not on screen: song changes are still heard, but nothing is asked for in the meantime. */
    fun pause() = main.removeCallbacks(poll)

    private fun stopBasic() {
        main.removeCallbacks(poll)
        if (!basicOn) return
        basicOn = false
        runCatching { context.unregisterReceiver(metaReceiver) }
    }

    private fun key(code: Int) {
        connectBrowsers() // a music app may have started since: next time the buttons go straight to it
        val t = SystemClock.uptimeMillis()
        val down = KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0)
        val up = KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0)
        // BYD's media app, if it takes media buttons directly; otherwise Android routes the key
        val receivers = runCatching {
            context.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(MEDIACENTER), 0)
        }.getOrDefault(emptyList())
        if (receivers.isNotEmpty()) {
            val r = receivers.first().activityInfo
            for (e in listOf(down, up)) runCatching {
                context.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setClassName(r.packageName, r.name).putExtra(Intent.EXTRA_KEY_EVENT, e))
            }
        } else runCatching {
            audio.dispatchMediaKeyEvent(down)
            audio.dispatchMediaKeyEvent(up)
        }
        main.postDelayed({ if (controller == null) publishBasic() }, 600)
    }

    fun start() {
        startBasic()
        connectBrowsers()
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
        disconnectBrowsers()
        if (listening) runCatching { msm.removeOnActiveSessionsChangedListener(sessionsListener) }
        listening = false
        controller?.unregisterCallback(controllerCallback)
        controller = null
    }

    private fun pickController(list: List<MediaController>?) {
        val fromAccess = if (listening) list ?: runCatching { msm.getActiveSessions(component) }.getOrNull() ?: emptyList() else emptyList()
        val sessions = fromAccess + browsed.values.filter { b -> fromAccess.none { it.packageName == b.packageName } }
        val best = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull { it.packageName == controller?.packageName && it.playbackState != null }
            ?: sessions.firstOrNull { it.packageName == MEDIACENTER }
            ?: sessions.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.let { c -> if (c !in browsed.values) c.unregisterCallback(controllerCallback) }
            controller = best
            if (best != null && best !in browsed.values) best.registerCallback(controllerCallback, main)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) { publishBasic(); return }
        val md = c.metadata
        _state.value = NowPlaying(
            hasAccess = listening,
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            appPackage = c.packageName,
            art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART),
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
        )
    }

    fun playPause() {
        val c = controller ?: return key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun next() { controller?.transportControls?.skipToNext() ?: key(KeyEvent.KEYCODE_MEDIA_NEXT) }
    fun previous() { controller?.transportControls?.skipToPrevious() ?: key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }

    private companion object {
        /** BYD's own media app (music, USB, Bluetooth audio), as named by other BYD projects. */
        const val MEDIACENTER = "com.byd.mediacenter"
    }
}
