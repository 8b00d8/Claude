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

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data class UpToDate(val version: Int) : State
        data class Available(val version: Int, val url: String) : State
        data object Opened : State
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

    /** Opens the new APK in the browser; it downloads, and tapping it installs the update. */
    fun openDownload(c: Context, url: String): Boolean = runCatching {
        c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
