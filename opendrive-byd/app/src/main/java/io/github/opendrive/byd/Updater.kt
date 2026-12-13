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
    const val PAGE_URL = "https://$PAGE"
    /** The newest OpenDrive itself: Chrome downloads it straight away, no page to look through. */
    const val APK_URL = "https://github.com/8b00d8/Claude/releases/latest/download/OpenDriveBYD.apk"
    const val HOME_APK_URL = "https://github.com/8b00d8/Claude/releases/latest/download/OpenDriveHome.apk"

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
