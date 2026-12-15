package io.github.opendrive.byd.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A picture found on the web: a small preview, the screen-sized picture and who made it. */
data class WebPicture(val title: String, val thumb: String, val full: String, val author: String?)

/**
 * Wallpapers from Wikimedia Commons: free pictures anyone may use. The search looks at Commons'
 * featured pictures first (the best ones), then at everything, and keeps only landscape pictures.
 */
object Wallpapers {
    private const val API = "https://commons.wikimedia.org/w/api.php"
    private const val UA = "OpenDriveLauncher/1.0 (open-source car launcher; wallpaper search)"
    const val FILE = "wallpaper.jpg"

    /** Searches the web for [query]. Call off the screen's thread. */
    fun search(query: String): List<WebPicture> {
        val featured = runCatching { query("$query incategory:Featured_pictures_on_Wikimedia_Commons") }.getOrElse { emptyList() }
        if (featured.size >= 8) return featured
        val all = runCatching { query(query) }.getOrElse { emptyList() }
        return (featured + all).distinctBy { it.full }
    }

    private fun query(q: String): List<WebPicture> {
        val url = API + "?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit=40" +
            "&gsrsearch=" + URLEncoder.encode("filetype:bitmap $q", "UTF-8") +
            "&prop=imageinfo&iiprop=url%7Csize%7Cextmetadata&iiextmetadatafilter=Artist&iiurlwidth=500"
        val pages = JSONObject(text(url)).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = mutableListOf<Pair<Int, WebPicture>>()
        for (k in pages.keys()) {
            val p = pages.getJSONObject(k)
            val ii = p.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val w = ii.optInt("width"); val h = ii.optInt("height")
            val thumb = ii.optString("thumburl").takeIf { it.isNotBlank() } ?: continue
            if (w < 1600 || h <= 0 || w < h * 1.2) continue // landscape and large enough for the screen
            // the same picture at the screen's width (1920 is one of Commons' standard sizes)
            val full = if ("/500px-" in thumb && w > 1920) thumb.replace("/500px-", "/1920px-") else ii.optString("url")
            val artist = ii.optJSONObject("extmetadata")?.optJSONObject("Artist")?.optString("value")
                ?.replace(Regex("<[^>]*>"), "")?.trim()?.take(60)
            val title = p.optString("title").removePrefix("File:").substringBeforeLast('.')
            out += p.optInt("index", 999) to WebPicture(title, thumb, full, artist?.takeIf { it.isNotBlank() })
        }
        return out.sortedBy { it.first }.map { it.second }
    }

    /** Downloads [p] and keeps it as the wallpaper. Returns the saved file, or null. */
    fun download(c: Context, p: WebPicture): File? = runCatching {
        val tmp = File(c.filesDir, "$FILE.part")
        open(p.full).use { input -> tmp.outputStream().use { input.copyTo(it) } }
        // make sure it really is a picture before replacing the old one
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.path, o)
        if (o.outWidth <= 0) { tmp.delete(); return null }
        val f = File(c.filesDir, FILE)
        tmp.renameTo(f)
        f
    }.onFailure { android.util.Log.i("OpenDriveWallpaper", "download failed: $it") }.getOrNull()

    /** The saved wallpaper, scaled to about the screen's size, or null. */
    fun load(c: Context, maxW: Int = 1920): Bitmap? = runCatching {
        val f = File(c.filesDir, FILE)
        if (!f.exists()) return null
        decode(f.readBytes(), maxW)
    }.getOrNull()

    fun remove(c: Context) { File(c.filesDir, FILE).delete() }

    /** One of OpenDrive's own pictures ("dusk" or "day") straight from the app. */
    fun builtIn(c: Context, name: String, maxW: Int = 1920): Bitmap? = runCatching {
        decode(c.assets.open("wallpapers/$name.jpg").use { it.readBytes() }, maxW)
    }.getOrNull()

    /** True when the saved wallpaper is OpenDrive's dusk picture (set by an older version). */
    fun savedIsDusk(c: Context): Boolean = runCatching {
        val f = File(c.filesDir, FILE)
        f.exists() && f.length() == c.assets.openFd("wallpapers/dusk.jpg").use { it.length }
    }.getOrDefault(false)

    private val thumbs = LruCache<String, Bitmap>(48)

    /** A preview picture, cached while OpenDrive runs. Call off the screen's thread. */
    fun thumb(url: String): Bitmap? {
        thumbs.get(url)?.let { return it }
        return runCatching { decode(open(url).use { it.readBytes() }, 520) }.getOrNull()?.also { thumbs.put(url, it) }
    }

    private fun decode(bytes: ByteArray, maxW: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= maxW) sample *= 2
        // 16-bit colour: half the memory the screen has to read for every frame (no visible difference on a photo)
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565
        }) ?: return null
        // exactly the screen's width: no larger picture than the screen to scale on every frame
        if (b.width <= maxW) return b
        val s = Bitmap.createScaledBitmap(b, maxW, (b.height.toLong() * maxW / b.width).toInt(), true)
        if (s !== b) b.recycle()
        return s
    }

    private fun open(url: String): java.io.InputStream {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000; conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", UA)
        if (conn.responseCode != 200) { conn.disconnect(); error("HTTP ${conn.responseCode} for $url") }
        return conn.inputStream
    }

    private fun text(url: String) = open(url).use { it.bufferedReader().readText() }
}
