package io.github.opendrive.byd.vehicle

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.util.Log

/**
 * The driver's position (seat, outside mirrors and steering column) on BYD's body device, the way
 * BYD's own seat manager stores and applies a profile, as documented by the open-source Overdrive app:
 * thirteen axes read as doubles 0..127.5, applied as two batched float arrays — mirrors and steering
 * first, 50 ms later the seven seat axes. 127.5 means "leave this axis alone" (also what a car without
 * that motor gets).
 *
 * Nothing here moves anything on its own: [apply] is only called when the driver presses Move seat,
 * and only while parked in P.
 */
class SeatMemory private constructor(private val device: Any, private val context: Context) {

    private class Axis(val label: String, val read: Int, val write: Int, val group: Int)

    private val evClass by lazy { runCatching { Class.forName("android.hardware.bydauto.BYDAutoEventValue") }.getOrNull() }
    private val setM by lazy { evClass?.let { e -> runCatching { device.javaClass.getMethod("set", IntArray::class.java, e) }.getOrNull() } }
    private var permissive = false

    /** One axis now, or null when this car does not report it. */
    private fun read(id: Int): Float? {
        fun once(): Float? {
            for (m in device.javaClass.methods) {
                if (m.name != "get" || m.parameterTypes.size != 2) continue
                val p = m.parameterTypes
                val r = runCatching {
                    when {
                        p[0] == IntArray::class.java && p[1] == Class::class.java -> m.invoke(device, intArrayOf(id), java.lang.Double.TYPE)
                        p[0] == Int::class.javaPrimitiveType && p[1] == Class::class.java -> m.invoke(device, id, java.lang.Double.TYPE)
                        else -> null
                    }
                }.getOrNull() ?: continue
                number(r)?.let { return it }
            }
            return null
        }
        val v = once() ?: run { if (!permissive) { permissive = swapContext(); once() } else null }
        return v?.takeIf { it in 0f..127f }
    }

    /** A number out of whatever shape the car answers in (a Number, an array, or an event value). */
    private fun number(r: Any): Float? = when (r) {
        is Number -> r.toFloat()
        is DoubleArray -> r.firstOrNull()?.toFloat()
        is FloatArray -> r.firstOrNull()
        is IntArray -> r.firstOrNull()?.toFloat()
        is Array<*> -> r.firstOrNull()?.let { number(it) }
        else -> runCatching { (r.javaClass.getField("doubleValue").get(r) as Number).toFloat() }.getOrNull()
            ?: runCatching { (r.javaClass.getField("floatArrayValue").get(r) as FloatArray).first() }.getOrNull()
    }?.takeIf { !it.isNaN() }

    /** The whole position now: 13 values, 127.5 where this car has no such motor. Null when no seat axis reads. */
    fun current(): FloatArray? {
        val v = FloatArray(AXES.size) { read(AXES[it].read) ?: SKIP }
        val seatRead = AXES.indices.count { AXES[it].group == 2 && v[it] != SKIP }
        Log.i(TAG, "seat position: ${AXES.indices.joinToString { "${AXES[it].label}=${v[it]}" }}")
        return v.takeIf { seatRead > 0 }
    }

    /** Sends the stored position. True when the car accepted both batches (not yet a proof it moved). */
    fun apply(pos: FloatArray, stillParked: () -> Boolean): Boolean {
        val e = evClass ?: return false
        val m = setM ?: return false
        if (pos.size != AXES.size) return false
        if (!permissive) permissive = swapContext()
        fun batch(g: Int): Boolean {
            if (!stillParked()) return false
            val idx = AXES.indices.filter { AXES[it].group == g }
            val ev = e.getConstructor().newInstance()
            e.getField("floatArrayValue").set(ev, FloatArray(idx.size) { pos[idx[it]].takeIf { v -> v in 0f..127f } ?: SKIP })
            val r = runCatching { m.invoke(device, IntArray(idx.size) { AXES[idx[it]].write }, ev) }
                .onFailure { Log.w(TAG, "seat batch $g failed: ${it.cause ?: it}") }.getOrNull()
            val code = (r as? Number)?.toInt() ?: if (r is Boolean) (if (r) 0 else -1) else -1
            Log.i(TAG, "seat batch $g -> $code")
            return code == 0
        }
        val one = runCatching { batch(1) }.getOrDefault(false)
        Thread.sleep(50)
        val two = runCatching { batch(2) }.getOrDefault(false)
        return one && two
    }

    /** Stops the seat where it is: its present position becomes the target. */
    fun stop() { current()?.let { apply(it) { true } } }

    /** BYD's device checks a permission inside OpenDrive's own process; the body device is given a context that answers yes. */
    private fun swapContext(): Boolean {
        val wrap = object : ContextWrapper(context) {
            override fun enforceCallingOrSelfPermission(permission: String, message: String?) {}
            override fun enforceCallingPermission(permission: String, message: String?) {}
            override fun enforcePermission(permission: String, pid: Int, uid: Int, message: String?) {}
            override fun checkCallingOrSelfPermission(permission: String) = PackageManager.PERMISSION_GRANTED
            override fun checkCallingPermission(permission: String) = PackageManager.PERMISSION_GRANTED
            override fun checkPermission(permission: String, pid: Int, uid: Int) = PackageManager.PERMISSION_GRANTED
        }
        var c: Class<*>? = device.javaClass
        while (c != null) {
            val cc: Class<*> = c
            val f = runCatching { cc.getDeclaredField("mContext") }.getOrNull()
            if (f != null) return runCatching { f.isAccessible = true; f.set(device, wrap) }.isSuccess
            c = cc.superclass
        }
        return false
    }

    companion object {
        private const val TAG = "OpenDriveSeat"
        /** "Leave this axis alone". */
        const val SKIP = 127.5f

        private val AXES = listOf(
            Axis("LEFT_H", 0x4B300188, 0x4C116010, 1), Axis("LEFT_V", 0x4B300190, 0x4C116018, 1),
            Axis("RIGHT_H", 0x4BB00110, 0x4C116020, 1), Axis("RIGHT_V", 0x4BB00118, 0x4C116028, 1),
            Axis("ST_H", 0x4B300198, 0x4C116030, 1), Axis("ST_V", 0x4B3001A0, 0x4C116038, 1),
            Axis("HORIZONTAL", 0x3AF00008, 0x4C115010, 2), Axis("BACKREST", 0x3AF00010, 0x4C115018, 2),
            Axis("HEIGHT", 0x3AF00018, 0x4C115020, 2), Axis("SITPOINT", 0x3AF00020, 0x4C115028, 2),
            Axis("LEGHOLDER", 0x3AF00028, 0x4C115030, 2), Axis("HEADREST_H", 0x3AF00030, 0x4C115038, 2),
            Axis("HEADREST_V", 0x3AF00038, 0x4C115040, 2),
        )

        /** True when the seat moved toward [target] compared with [before]. */
        fun moved(before: FloatArray, now: FloatArray): Boolean =
            AXES.indices.any { AXES[it].group == 2 && before[it] != SKIP && now[it] != SKIP && kotlin.math.abs(before[it] - now[it]) >= 0.5f }

        fun encode(p: FloatArray) = p.joinToString(",")
        fun decode(s: String?): FloatArray? = s?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == AXES.size }?.toFloatArray()

        fun create(c: Context): SeatMemory? = runCatching {
            val cls = Class.forName("android.hardware.bydauto.bodywork.BYDAutoBodyworkDevice")
            val d = cls.getMethod("getInstance", Context::class.java).invoke(null, c.applicationContext) ?: return@runCatching null
            SeatMemory(d, c.applicationContext)
        }.onFailure { Log.i(TAG, "no body device: ${it.cause ?: it}") }.getOrNull()
    }
}
