package io.github.opendrive.byd.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context

/**
 * Readable names. Some car apps and widgets carry a technical name such as
 * "com.byd.p.net.widget" or "MusicWidgetProvider4x2": these become "Net" or "Music 4x2".
 */
object Names {
    private val packagey = Regex("^[A-Za-z0-9_$]+(\\.[A-Za-z0-9_$]+)+$")
    private val noise = setOf(
        "com", "cn", "net", "org", "android", "google", "apps", "app", "byd", "bydauto", "auto", "dilink", "hardware",
        "widget", "widgets", "appwidget", "provider", "providers", "receiver", "service", "ui", "activity", "main", "p", "x",
    )

    /** True for a name nobody would write: empty, a package or class name, or all lower-case code. */
    fun looksTechnical(s: String?): Boolean {
        val t = s?.trim().orEmpty()
        if (t.isEmpty()) return true
        if (packagey.matches(t)) return true
        if (' ' !in t && ('_' in t || t.count { it.isUpperCase() } >= 3 && t.any { it.isLowerCase() } && t.length > 14)) return true
        return false
    }

    /** "com.byd.p.net.stuff" -> "Stuff"; "MusicWidgetProvider4x2" -> "Music 4x2". */
    fun pretty(raw: String): String {
        val parts = raw.split('.', '_', '-', '$').filter { it.isNotBlank() }
        val words = parts.flatMap { split(it) }
            .filter { it.lowercase() !in noise }
        val picked = (if (words.isEmpty()) parts.takeLast(1).flatMap { split(it) } else words)
            .fold(listOf<String>()) { acc, w -> if (acc.lastOrNull().equals(w, true)) acc else acc + w }.takeLast(3)
        return picked.joinToString(" ") { w -> if (w.length <= 3 && w.any(Char::isDigit)) w else w.lowercase().replaceFirstChar(Char::uppercase) }
            .ifBlank { raw }
    }

    private fun split(s: String): List<String> =
        s.replace(Regex("([a-z])([A-Z])"), "$1 $2").replace(Regex("([A-Za-z])(\\d+x\\d+)"), "$1 $2")
            .split(' ').filter { it.isNotBlank() }

    /** An app's name, cleaned when the app only gives a technical one. */
    fun app(c: Context, pkg: String): String {
        val label = runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
        val clean = if (looksTechnical(label)) pretty(label?.takeIf { it.isNotBlank() } ?: pkg) else label!!.trim()
        return if (pkg.contains("byd", true) && !clean.contains("BYD", true) && looksTechnical(label)) "BYD $clean" else clean
    }

    /** A widget's name: its own label when it is readable, else one made from its class name. */
    fun widget(c: Context, info: AppWidgetProviderInfo): String {
        val label = runCatching { info.loadLabel(c.packageManager) }.getOrNull()?.trim()
        if (!looksTechnical(label)) return label!!
        val fromClass = pretty(info.provider.className.substringAfterLast('.'))
        return fromClass.takeIf { it.isNotBlank() && !looksTechnical(it) } ?: "Widget"
    }
}
