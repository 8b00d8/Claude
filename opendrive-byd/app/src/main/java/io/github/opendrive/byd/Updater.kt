package io.github.opendrive.byd

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates OpenDrive from its own GitHub releases, so a new version can be installed in the car
 * without Chrome or a USB stick. CI writes "versionCode: N" into each release's notes.
 */
object Updater {
    private const val RELEASE = "https://api.github.com/repos/8b00d8/Claude/releases/tags/opendrive-byd-claude-wizardly-galileo-4hb0tz"
    private const val APK = "OpenDriveBYD.apk"

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data class UpToDate(val version: Int) : State
        data class Available(val version: Int, val url: String) : State
        data class Downloading(val pct: Int) : State
        data object Installing : State
        data class Failed(val why: String) : State
    }

    fun installedVersion(c: Context): Int = runCatching {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }.getOrDefault(0)

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000
        setRequestProperty("User-Agent", "OpenDrive-Updater")
        instanceFollowRedirects = true
    }

    suspend fun check(c: Context): State = withContext(Dispatchers.IO) {
        try {
            val conn = open(RELEASE).apply { setRequestProperty("Accept", "application/vnd.github+json") }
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

    /** Downloads the APK into the app's cache; [progress] gets 0..100. */
    suspend fun download(c: Context, url: String, progress: (Int) -> Unit): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(c.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, APK)
            val conn = open(url)
            val total = conn.contentLengthLong.takeIf { it > 0 }
            conn.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = -1
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        val pct = total?.let { (done * 100 / it).toInt() } ?: 0
                        if (pct != last) { last = pct; progress(pct) }
                    }
                }
            }
            out
        }.getOrNull()
    }

    /** Android asks once whether OpenDrive may install apps; true if it already may. */
    fun canInstall(c: Context): Boolean = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    fun askInstallPermission(c: Context) {
        runCatching {
            c.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** Hands the APK to Android's installer, which asks the driver to confirm. */
    fun install(c: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.updates", apk)
        c.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)
}
