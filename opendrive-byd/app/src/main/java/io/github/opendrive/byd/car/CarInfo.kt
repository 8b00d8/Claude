package io.github.opendrive.byd.car

import android.os.Build

/**
 * What this car is, read from the head unit itself: the model and the software version from its
 * system properties (BYD keeps them there under various names, so every property whose name
 * mentions the car, the model or the version is looked at). The features come from what the car's
 * vehicle service answers (see VehicleState.values / writable), not from a list per model.
 */
data class CarInfo(
    val model: String,
    val software: String,
    val android: String,
    /** The properties the model and version came from, for the details line. */
    val details: List<Pair<String, String>>,
) {
    companion object {
        fun read(): CarInfo {
            val props = getprop()
            fun first(vararg keys: String) = keys.firstNotNullOfOrNull { k -> props[k]?.takeIf { it.isNotBlank() } }
            val carKeys = props.filterKeys { k ->
                val l = k.lowercase()
                (("byd" in l || "car" in l || "vehicle" in l || "dilink" in l) &&
                    ("model" in l || "type" in l || "series" in l || "name" in l || "ver" in l)) &&
                    !l.startsWith("ro.boot.") && "carrier" !in l && "sim" !in l
            }.filterValues { it.isNotBlank() && it.length < 60 }
            val model = carKeys.entries.firstOrNull { (k, _) -> val l = k.lowercase(); "model" in l || "series" in l || "type" in l }?.value
                ?: first("ro.product.model", "ro.product.name")
                ?: Build.MODEL
            val software = carKeys.entries.firstOrNull { (k, _) -> "ver" in k.lowercase() }?.value
                ?: first("ro.build.display.id", "ro.build.version.incremental")
                ?: Build.DISPLAY
            return CarInfo(
                model = model,
                software = software,
                android = "Android ${Build.VERSION.RELEASE}",
                details = carKeys.entries.take(8).map { it.key to it.value },
            )
        }

        /** All system properties, as the `getprop` command lists them. */
        private fun getprop(): Map<String, String> = runCatching {
            val p = Runtime.getRuntime().exec("getprop")
            val re = Regex("""^\[(.+?)]: \[(.*)]$""")
            p.inputStream.bufferedReader().readLines().mapNotNull { line ->
                re.find(line)?.let { it.groupValues[1] to it.groupValues[2] }
            }.toMap().also { p.waitFor() }
        }.getOrDefault(emptyMap())
    }
}
