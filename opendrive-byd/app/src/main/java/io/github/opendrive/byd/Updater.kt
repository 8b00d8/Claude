package io.github.opendrive.byd

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Finds newer versions of OpenDrive on its GitHub release. Installing goes through the browser
 * (the same way as the first install), so OpenDrive needs no permission to install apps.
 * CI writes "versionCode: N" into each release's notes.
 */
object Updater {
    private const val RELEASE = "https://api.github.com/repos/8b00d8/Claude/releases/tags/opendrive-byd-claude-wizardly-galileo-4hb0tz"
    private const val APK = "OpenDriveBYD.apk"
    /** The download page, short enough to type into the car's browser. */
    const val PAGE = "github.com/8b00d8/Claude/releases/latest"
    /** The newest OpenDrive itself: Chrome downloads it straight away, no page to look through. */
    const val APK_URL = "https://github.com/8b00d8/Claude/releases/latest/download/OpenDriveBYD.apk"

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data class UpToDate(val version: Int) : State
        data class Available(val version: Int, val url: String) : State
        data object Opened : State
        /** Downloading inside OpenDrive, [pct] done (-1 = size unknown). */
        data class Downloading(val pct: Int) : State
        /** Handed to the car to install; OpenDrive restarts on the new version by itself. */
        data object Installing : State
        data class Failed(val why: String) : State
    }

    fun installedVersion(c: Context): Int = runCatching {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }.getOrDefault(0)

    suspend fun check(c: Context): State = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(RELEASE).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 30_000
                setRequestProperty("User-Agent", "OpenDrive-Updater")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (conn.responseCode != 200) return@withContext State.Failed("GitHub answered ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val version = Regex("versionCode: (\\d+)").find(json.optString("body"))?.groupValues?.get(1)?.toIntOrNull()
                ?: return@withContext State.Failed("The release has no version number yet")
            val assets = json.getJSONArray("assets")
            val url = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name") == APK }?.optString("browser_download_url")
                ?: return@withContext State.Failed("The release has no APK")
            val mine = installedVersion(c)
            if (version > mine) State.Available(version, url) else State.UpToDate(mine)
        } catch (t: Throwable) {
            State.Failed("No connection to GitHub")
        }
    }

    /** The update is in: its download (some 10 MB) is not needed any more. */
    fun clean(c: Context) {
        val dir = c.getExternalFilesDir(null) ?: return
        listOf(APK, "$APK.part").forEach { java.io.File(dir, it).delete() }
    }

    /** Where the car's connection reads the download from, and copies it to before installing. */
    private const val STAGED = "/data/local/tmp/opendrive-update.apk"
    const val LOG = "/data/local/tmp/opendrive-update.log"

    /**
     * Downloads the newest OpenDrive into OpenDrive's own folder, reporting progress, and checks it
     * really is OpenDrive. Returns the file, or null with [onError] told why.
     */
    suspend fun download(c: Context, url: String, onProgress: (Int) -> Unit, onError: (String) -> Unit): java.io.File? = withContext(Dispatchers.IO) {
        val dir = c.getExternalFilesDir(null) ?: return@withContext null.also { onError("No storage for the download") }
        val part = java.io.File(dir, "$APK.part"); val file = java.io.File(dir, APK)
        try {
            // GitHub sends the file from another address: follow it by hand (a few hops at most)
            var at = url
            var conn: HttpURLConnection
            var hops = 0
            while (true) {
                conn = (URL(at).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000; readTimeout = 30_000
                    setRequestProperty("User-Agent", "OpenDrive-Updater")
                }
                val code = conn.responseCode
                if (code !in 300..399 || ++hops > 6) break
                at = URL(URL(at), conn.getHeaderField("Location")).toString()
                conn.disconnect()
            }
            if (conn.responseCode != 200) { onError("GitHub answered ${conn.responseCode}"); return@withContext null }
            val total = conn.contentLengthLong
            var done = 0L; var last = -2
            conn.inputStream.use { ins -> part.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = ins.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    val pct = if (total > 0) (done * 100 / total).toInt() else -1
                    if (pct != last) { last = pct; withContext(Dispatchers.Main) { onProgress(pct) } }
                }
            } }
            file.delete(); part.renameTo(file)
            val info = c.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            if (info?.packageName != c.packageName) { onError("The download is not OpenDrive"); return@withContext null }
            file
        } catch (t: Throwable) {
            android.util.Log.w("OpenDriveCar", "update download failed", t)
            onError("The download stopped: no connection to GitHub"); null
        }
    }

    /**
     * Installs [apk] through the car's own connection: no Chrome, no install screens. The install runs
     * on its own in the car (OpenDrive is closed while it is replaced) and opens OpenDrive again after.
     */
    fun installCommands(c: Context, apk: java.io.File): List<String> {
        return listOf(
            "cp '${apk.absolutePath}' $STAGED && chmod 644 $STAGED && echo staged 2>&1",
            // installed right here, while OpenDrive waits: a job left running in the background is stopped by the
            // car when this connection closes. Once installed, Android closes OpenDrive and its "replaced"
            // signal opens the new version (see BootReceiver); if OpenDrive is still here, the answer says why not
            "pm install -r $STAGED > $LOG 2>&1; cat $LOG; rm -f $STAGED",
        )
    }

    /**
     * Opens [url] in the car's browser: Chrome first (it is what installs apps on the car), then any
     * other browser, then whatever answers web links. Tapping the finished download installs it.
     */
    fun openDownload(c: Context, url: String): Boolean {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val browsers = c.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), 0)
            .map { it.activityInfo.packageName }.distinct()
            .sortedBy { if (it == "com.android.chrome") 0 else if ("chrome" in it || "browser" in it) 1 else 2 }
        for (p in browsers) {
            if (runCatching { c.startActivity(Intent(view).setPackage(p)) }.isSuccess) return true
        }
        return runCatching { c.startActivity(view) }.isSuccess
    }
}
