package io.github.opendrive.byd.vehicle

import android.content.Context
import android.util.Log

/**
 * BYD's general signal bus (BYDAutoDeviceManager), the way Dudu and other tested DiLink launchers
 * read what the per-device classes do not give: the turn indicators and the steering angle.
 * Every signal has an id in BYDAutoFeatureIds, looked up by name once.
 */
class BydBus private constructor(private val manager: Any, private val getInt: java.lang.reflect.Method, private val getDouble: java.lang.reflect.Method?) {

    private val ids = HashMap<String, Int?>()

    private fun id(group: String, field: String): Int? = ids.getOrPut("$group.$field") {
        runCatching { Class.forName("android.hardware.bydauto.BYDAutoFeatureIds\$$group").getField(field).getInt(null) }.getOrNull()
    }

    private fun int(id: Int): Int? = runCatching { getInt.invoke(manager, 0, id) as? Int }.getOrNull()
        ?.takeIf { it != UNAVAILABLE && it != NOT_FITTED }

    private fun double(id: Int): Double? = runCatching { getDouble?.invoke(manager, 0, id) as? Double }.getOrNull()
        ?.takeIf { !it.isNaN() && it != UNAVAILABLE.toDouble() && it != NOT_FITTED.toDouble() }

    fun read(group: String, field: String): Int? = id(group, field)?.let(::int)

    /** The steering signal on this car: any field named with STEER and ANGLE, found once. */
    private val steerField: Pair<String, Int>? by lazy {
        val found = runCatching {
            Class.forName("android.hardware.bydauto.BYDAutoFeatureIds").declaredClasses.flatMap { g ->
                g.fields.filter { f -> f.type == Int::class.javaPrimitiveType && f.name.contains("STEER") && f.name.contains("ANGLE") && !f.name.endsWith("_SET") }
                    .map { f -> "${g.simpleName}.${f.name}" to f.getInt(null) }
            }
        }.getOrDefault(emptyList())
        Log.i(TAG, "steering signals on this car: ${found.joinToString { it.first }.ifEmpty { "none" }}")
        // the plain wheel angle first, not a speed or a sensor's calibration
        found.sortedBy { (n, _) -> listOf("SPEED", "CALI", "VALID", "SENSOR", "RATE").count { it in n } }.firstOrNull()
    }

    /** Steering wheel angle in degrees (positive = left), or null when the car does not say. */
    fun steering(): Int? {
        val (name, id) = steerField ?: return null
        val raw = double(id)?.takeIf { it != 0.0 || int(id) == null } ?: int(id)?.toDouble() ?: return null
        var v = raw
        if (v > 32767 && v <= 65535) v -= 65536          // a signed 16-bit value read as unsigned
        if (kotlin.math.abs(v) > 900) v /= 10            // tenths of a degree
        if (kotlin.math.abs(v) > 900) return null
        if (logged++ < 3) Log.i(TAG, "steering $name raw=$raw -> ${v.toInt()}")
        return Math.round(v).toInt()
    }
    private var logged = 0

    /** The indicators: bit 1 left, bit 2 right (both = hazards), or null when the car does not say. */
    fun turnSignals(): Int? {
        read("Light", "LIGHT_TURN_SIGNAL_LIGHT")?.let { raw ->
            // measured on a DiLink car: 1 nothing, 2 left lamp lit, 4 right lamp lit
            return (if (raw and 2 != 0) 1 else 0) or (if (raw and 4 != 0) 2 else 0)
        }
        val l = read("Light", "LIGHT_LEFT_TURN_SIGNAL_LIGHT")
        val r = read("Light", "LIGHT_RIGHT_TURN_SIGNAL_LIGHT")
        if (l == null && r == null) return null
        return (if ((l ?: 0) > 0) 1 else 0) or (if ((r ?: 0) > 0) 2 else 0)
    }

    companion object {
        private const val TAG = "OpenDriveCar"
        private const val UNAVAILABLE = 65535
        private const val NOT_FITTED = 65534

        fun create(c: Context): BydBus? = runCatching {
            val cls = Class.forName("android.hardware.bydauto.BYDAutoDeviceManager")
            val m = cls.getMethod("getInstance", Context::class.java).invoke(null, c) ?: return@runCatching null
            val gi = cls.getMethod("getInt", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            val gd = runCatching { cls.getMethod("getDouble", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType) }.getOrNull()
            BydBus(m, gi, gd)
        }.onFailure { Log.i(TAG, "no BYD signal bus: ${it.cause ?: it}") }.getOrNull()
    }
}
