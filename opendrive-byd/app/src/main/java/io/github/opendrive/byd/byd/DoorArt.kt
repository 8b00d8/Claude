package io.github.opendrive.byd.byd

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.opendrive.byd.vehicle.Ctl

/**
 * The car pictures the door alert uses come from the car itself: the BYD apps on the head unit
 * carry their own drawings of the car (the top view with each door, the boot and the bonnet
 * drawn open) for their door-status screens. OpenDrive reads them from those apps at run time.
 * Nothing is copied into OpenDrive or drawn by OpenDrive.
 *
 * Resource names are not documented and differ between firmware versions, so every drawable in
 * the BYD apps is listed and matched by name. [names] keeps what matched, so a driver can report
 * it if the pictures on their car are not picked up.
 */
class DoorArt(
    val pkg: String?,
    val body: ImageBitmap?,
    val parts: Map<Ctl, ImageBitmap>,
    val names: List<String>,
) {
    val found: Boolean get() = body != null

    companion object {
        private const val TAG = "OpenDriveDoorArt"
        val NONE = DoorArt(null, null, emptyMap(), emptyList())

        fun find(c: Context): DoorArt = runCatching { search(c) }.onFailure { Log.w(TAG, "search failed", it) }.getOrDefault(NONE)

        private fun carPackages(c: Context): List<ApplicationInfo> =
            c.packageManager.getInstalledApplications(PackageManager.GET_META_DATA).filter {
                val p = it.packageName.lowercase()
                "byd" in p || "dilink" in p
            }

        private fun search(c: Context): DoorArt {
            var best = NONE
            var bestScore = 0
            for (ai in carPackages(c)) {
                val res = runCatching { c.packageManager.getResourcesForApplication(ai) }.getOrNull() ?: continue
                val art = fromPackage(ai.packageName, res) ?: continue
                val score = (if (art.body != null) 10 else 0) + art.parts.size
                Log.i(TAG, "${ai.packageName}: body=${art.body != null} parts=${art.parts.keys}")
                if (score > bestScore) { best = art; bestScore = score }
            }
            return if (best.found) best else NONE
        }

        /** Every drawable and mipmap name in a package, with its id. Resource ids are numbered in order, so they can be walked. */
        private fun drawables(pkgId: Int, res: Resources): List<Pair<Int, String>> {
            val out = ArrayList<Pair<Int, String>>()
            var emptyTypes = 0
            for (type in 1..0x60) {
                val first = (pkgId shl 24) or (type shl 16)
                val typeName = runCatching { res.getResourceTypeName(first) }.getOrNull()
                if (typeName == null) { if (++emptyTypes > 6) break else continue }
                emptyTypes = 0
                if (typeName != "drawable" && typeName != "mipmap") continue
                var e = 0
                while (e < 0x8000) {
                    val id = first or e
                    val name = runCatching { res.getResourceEntryName(id) }.getOrNull() ?: break
                    out += id to name.lowercase()
                    e++
                }
            }
            return out
        }

        private fun part(n: String): Ctl? {
            val t = n.split('_', '-')
            fun has(vararg w: String) = w.any { it in t }
            fun inName(vararg w: String) = w.any { it in n }
            return when {
                inName("trunk", "tailgate", "backdoor", "back_door", "hatch", "boot") -> Ctl.TRUNK
                inName("hood", "bonnet", "engine_cover", "enginecover", "front_cover", "frontcover") -> Ctl.HOOD
                "door" !in n -> null
                has("lf", "fl") || inName("left_front", "front_left", "leftfront", "frontleft") -> Ctl.DOOR_FL
                has("rf", "fr") || inName("right_front", "front_right", "rightfront", "frontright") -> Ctl.DOOR_FR
                has("lr", "rl", "lb", "bl") || inName("left_rear", "rear_left", "leftrear", "rearleft", "left_back", "back_left") -> Ctl.DOOR_RL
                has("rr", "rb", "br") || inName("right_rear", "rear_right", "rightrear", "rearright", "right_back", "back_right") -> Ctl.DOOR_RR
                else -> null
            }
        }

        private fun isBody(n: String): Boolean {
            if (part(n) != null || "open" in n || "ic_launcher" in n || "icon" in n) return false
            val car = "car" in n || "vehicle" in n || "auto" in n
            val view = "top" in n || "overlook" in n || "bird" in n || "body" in n || "model" in n || "status" in n
            return car && view
        }

        private fun load(res: Resources, id: Int): ImageBitmap? = runCatching {
            @Suppress("DEPRECATION")
            val d = res.getDrawable(id)
            val w = d.intrinsicWidth; val h = d.intrinsicHeight
            if (w < 120 || h < 120) return null // icons and dots, not a picture of the car
            val scale = minOf(1f, 900f / maxOf(w, h))
            d.toBitmap((w * scale).toInt(), (h * scale).toInt()).asImageBitmap()
        }.getOrNull()

        private fun fromPackage(pkg: String, res: Resources): DoorArt? {
            val pkgId = runCatching { res.getIdentifier("app_name", "string", pkg) }.getOrDefault(0)
                .takeIf { it != 0 }?.ushr(24) ?: 0x7f
            val all = drawables(pkgId, res)
            val bodies = all.filter { isBody(it.second) }
            val parts = all.mapNotNull { (id, n) -> part(n)?.let { Triple(it, id, n) } }
            if (bodies.isEmpty() && parts.isEmpty()) return null
            // the car seen from above is portrait; take the biggest such picture
            val body = bodies.take(40).mapNotNull { (id, n) -> load(res, id)?.let { Triple(it, id, n) } }
                .filter { it.first.height > it.first.width }
                .maxByOrNull { it.first.width * it.first.height }
            val chosen = HashMap<Ctl, ImageBitmap>()
            for (ctl in Ctl.openings) {
                // "open" pictures first; prefer ones the same size as the body so they line up
                val cands = parts.filter { it.first == ctl }.sortedByDescending { if ("open" in it.third) 1 else 0 }.take(12)
                val loaded = cands.mapNotNull { (_, id, _) -> load(res, id) }
                val pick = loaded.firstOrNull { b -> body != null && b.width == body.first.width && b.height == body.first.height }
                    ?: loaded.firstOrNull()
                if (pick != null) chosen[ctl] = pick
            }
            val names = (listOfNotNull(body?.third) + parts.map { it.third }).distinct().take(40)
            return DoorArt(pkg, body?.first, chosen, names)
        }
    }
}
