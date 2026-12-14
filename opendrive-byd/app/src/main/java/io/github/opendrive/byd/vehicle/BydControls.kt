package io.github.opendrive.byd.vehicle

import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.AC
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.BODYWORK
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.CHARGING
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.DOORLOCK
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.ENERGY
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.ENGINE
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.INSTRUMENT
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.LIGHT
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.RADAR
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.SENSOR
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.SETTING
import io.github.opendrive.byd.vehicle.BydAutoSource.Companion.STATISTIC
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * How to find each body/comfort/drive function in BYD's vehicle API.
 *
 * BYD does not publish this API and method names change between firmware versions, so each
 * function is matched in three steps: exact names reported by the community, then any method
 * whose name contains all the [keys] of one group (best match by [prefer]), and the zone
 * ("area") argument from the class's own constants. Settings -> Vehicle diagnostics shows
 * what was matched on your car.
 */
data class Spec(
    val devices: List<String>,
    val get: List<String> = emptyList(),
    val set: List<String> = emptyList(),
    val keys: List<List<String>>,
    val prefer: List<String> = emptyList(),
    val area: List<String> = emptyList(),
    val areaDomain: String? = null,
    val areaFallback: Int? = null,
)

private val FL = listOf("LEFT_FRONT", "FRONT_LEFT", "_LF", "DRIVER", "MAIN")
private val FR = listOf("RIGHT_FRONT", "FRONT_RIGHT", "_RF", "PASSENGER", "DEPUTY")
private val RL = listOf("LEFT_REAR", "REAR_LEFT", "LEFT_BACK", "_LR")
private val RR = listOf("RIGHT_REAR", "REAR_RIGHT", "RIGHT_BACK", "_RR")

private fun window(area: List<String>, fb: Int) = Spec(
    listOf(BODYWORK, SETTING),
    get = listOf("getWindowOpenPercent", "getWindowPosition", "getWindowState"),
    set = listOf("setWindowOpenPercent", "setWindowPosition", "setWindowState", "setWindow"),
    keys = listOf(listOf("window")), prefer = listOf("percent", "position", "open"),
    area = area, areaDomain = "WINDOW", areaFallback = fb,
)

private fun door(area: List<String>, fb: Int) = Spec(
    listOf(BODYWORK, DOORLOCK),
    get = listOf("getDoorState", "getDoorStatus"),
    keys = listOf(listOf("door", "state"), listOf("door", "status")),
    area = area, areaDomain = "DOOR", areaFallback = fb,
)

private val SEATS = listOf(AC, SETTING, BODYWORK)

private fun radar(area: List<String>, fb: Int) = Spec(
    listOf(RADAR),
    get = listOf("getRadarProbeDistance", "getRadarDistance", "getProbeDistance", "getRadarProbeState"),
    keys = listOf(listOf("radar", "distance"), listOf("probe", "distance"), listOf("radar", "probe"), listOf("radar")),
    prefer = listOf("distance", "rear", "back"),
    area = area, areaDomain = "RADAR", areaFallback = fb,
)

val SPECS: Map<Ctl, Spec> = mapOf(
    Ctl.WINDOW_FL to window(FL, 1), Ctl.WINDOW_FR to window(FR, 2),
    Ctl.WINDOW_RL to window(RL, 3), Ctl.WINDOW_RR to window(RR, 4),
    Ctl.SUNROOF to Spec(listOf(BODYWORK, SETTING), keys = listOf(listOf("sunroof"), listOf("skylight")), prefer = listOf("percent", "position", "open")),
    Ctl.SUNSHADE to Spec(listOf(BODYWORK, SETTING), keys = listOf(listOf("sunshade"), listOf("shade")), prefer = listOf("percent", "position", "open")),
    Ctl.LOCK to Spec(
        listOf(DOORLOCK, BODYWORK),
        get = listOf("getDoorLockStatus", "getDoorLockState", "getLockState"),
        set = listOf("setDoorLockState", "setDoorLock", "setLockState", "setDoorLockStatus"),
        keys = listOf(listOf("door", "lock"), listOf("lock")), prefer = listOf("door", "state", "status"),
    ),
    Ctl.TRUNK to Spec(listOf(BODYWORK, DOORLOCK), keys = listOf(listOf("trunk"), listOf("backdoor"), listOf("tailgate"), listOf("back", "door")), prefer = listOf("state", "open")),
    Ctl.MIRROR_FOLD to Spec(listOf(BODYWORK, SETTING), keys = listOf(listOf("mirror", "fold"), listOf("rearview", "fold"), listOf("mirror")), prefer = listOf("fold")),
    Ctl.DOOR_FL to door(FL, 1), Ctl.DOOR_FR to door(FR, 2), Ctl.DOOR_RL to door(RL, 3), Ctl.DOOR_RR to door(RR, 4),
    Ctl.RADAR_RL to radar(listOf("REAR_LEFT", "LEFT_REAR", "BACK_LEFT"), 5),
    Ctl.RADAR_RML to radar(listOf("REAR_LEFT_MID", "REAR_MID_LEFT", "BACK_LEFT_MID"), 6),
    Ctl.RADAR_RMR to radar(listOf("REAR_RIGHT_MID", "REAR_MID_RIGHT", "BACK_RIGHT_MID"), 7),
    Ctl.RADAR_RR to radar(listOf("REAR_RIGHT", "RIGHT_REAR", "BACK_RIGHT"), 8),
    Ctl.HOOD to Spec(listOf(BODYWORK), keys = listOf(listOf("hood"), listOf("bonnet"), listOf("engine", "cover"))),
    Ctl.SEAT_HEAT_DRIVER to Spec(SEATS, keys = listOf(listOf("seat", "heat")), area = FL, areaDomain = "SEAT", areaFallback = 1),
    Ctl.SEAT_HEAT_PASS to Spec(SEATS, keys = listOf(listOf("seat", "heat")), area = FR, areaDomain = "SEAT", areaFallback = 2),
    Ctl.SEAT_VENT_DRIVER to Spec(SEATS, keys = listOf(listOf("seat", "vent"), listOf("seat", "wind"), listOf("seat", "blow")), area = FL, areaDomain = "SEAT", areaFallback = 1),
    Ctl.SEAT_VENT_PASS to Spec(SEATS, keys = listOf(listOf("seat", "vent"), listOf("seat", "wind"), listOf("seat", "blow")), area = FR, areaDomain = "SEAT", areaFallback = 2),
    Ctl.WHEEL_HEAT to Spec(SEATS, keys = listOf(listOf("steer", "heat"), listOf("wheel", "heat"))),
    Ctl.DEFROST_FRONT to Spec(listOf(AC), keys = listOf(listOf("defrost", "front"), listOf("front", "defog"), listOf("defrost")), area = listOf("FRONT"), areaDomain = "DEFROST"),
    Ctl.DEFROST_REAR to Spec(listOf(AC, BODYWORK), keys = listOf(listOf("defrost", "rear"), listOf("rear", "defog"), listOf("defog")), area = listOf("REAR"), areaDomain = "DEFROST"),
    Ctl.AC_AUTO to Spec(listOf(AC), get = listOf("getAcAutoState", "getAcControlMode"), set = listOf("setAcAutoState", "setAcControlMode"), keys = listOf(listOf("ac", "auto"))),
    Ctl.ENERGY_MODE to Spec(listOf(ENERGY), get = listOf("getEnergyMode"), set = listOf("setEnergyMode"), keys = listOf(listOf("energy", "mode"))),
    Ctl.DRIVE_MODE to Spec(listOf(ENERGY, SETTING), get = listOf("getOperationMode"), set = listOf("setOperationMode"), keys = listOf(listOf("operation", "mode"), listOf("drive", "mode"), listOf("driving", "mode"))),
    Ctl.REGEN to Spec(listOf(ENERGY, SETTING), keys = listOf(listOf("feedback"), listOf("regen"), listOf("recover"))),
    Ctl.HEADLIGHTS to Spec(listOf(LIGHT), keys = listOf(listOf("low", "beam"), listOf("headlight"), listOf("light", "status"))),
    Ctl.INSIDE_TEMP to Spec(listOf(AC, SENSOR), get = listOf("getTemprature", "getTemperature"), keys = listOf(listOf("temp")), area = listOf("_IN", "INNER", "INSIDE"), areaDomain = "TEMP"),
    Ctl.VOLTAGE_12V to Spec(listOf(BODYWORK, ENERGY, STATISTIC), keys = listOf(listOf("battery", "voltage"), listOf("voltage"))),
    Ctl.CONSUMPTION to Spec(listOf(STATISTIC), keys = listOf(listOf("elec", "con"), listOf("consumption")), prefer = listOf("average", "hundred", "100")),
    Ctl.CHARGING to Spec(listOf(CHARGING), keys = listOf(listOf("charging", "state"), listOf("charge", "state"), listOf("charging", "status"))),
    Ctl.CHARGE_POWER to Spec(listOf(CHARGING), keys = listOf(listOf("charging", "power"), listOf("charge", "power"))),
    Ctl.CHARGE_LIMIT to Spec(listOf(CHARGING, ENERGY, SETTING), keys = listOf(listOf("soc", "target"), listOf("charge", "target"), listOf("charging", "limit"), listOf("charge", "limit"), listOf("soc", "limit"))),
    Ctl.DISCHARGE to Spec(listOf(CHARGING, ENERGY), keys = listOf(listOf("discharge"), listOf("vtol"), listOf("v2l"))),
    Ctl.CHARGE_PORT to Spec(listOf(CHARGING, BODYWORK), keys = listOf(listOf("charge", "port"), listOf("charging", "port"), listOf("charge", "cover"), listOf("charging", "cap"))),
    Ctl.AMBIENT to Spec(listOf(LIGHT, SETTING), keys = listOf(listOf("ambient", "switch"), listOf("atmosphere", "switch"), listOf("ambient"), listOf("atmosphere")), prefer = listOf("switch", "state", "onoff")),
    Ctl.AMBIENT_LEVEL to Spec(listOf(LIGHT, SETTING), keys = listOf(listOf("ambient", "bright"), listOf("atmosphere", "bright"), listOf("ambient", "level"), listOf("atmosphere", "level"))),
    Ctl.AMBIENT_COLOR to Spec(listOf(LIGHT, SETTING), keys = listOf(listOf("ambient", "color"), listOf("atmosphere", "color"), listOf("ambient", "colour"))),
    Ctl.FOLLOW_HOME to Spec(listOf(LIGHT, SETTING), keys = listOf(listOf("follow", "home"), listOf("home", "light"), listOf("light", "delay"))),
    Ctl.MIRROR_AUTO_FOLD to Spec(listOf(BODYWORK, SETTING), keys = listOf(listOf("mirror", "auto", "fold"), listOf("auto", "fold"), listOf("lock", "fold"))),
    Ctl.AUTO_LOCK to Spec(listOf(DOORLOCK, SETTING, BODYWORK), keys = listOf(listOf("speed", "lock"), listOf("auto", "lock"), listOf("drive", "lock"))),
    Ctl.STEERING to Spec(listOf(SENSOR, INSTRUMENT, BODYWORK), get = listOf("getSteeringWheelAngle", "getSteerWheelAngle", "getSteeringAngle"),
        keys = listOf(listOf("steer", "angle"), listOf("wheel", "angle")), prefer = listOf("steer", "angle")),
    Ctl.TURN_LEFT to Spec(listOf(LIGHT, INSTRUMENT), keys = listOf(listOf("left", "turn"), listOf("left", "indicator")), prefer = listOf("light", "state", "status")),
    Ctl.TURN_RIGHT to Spec(listOf(LIGHT, INSTRUMENT), keys = listOf(listOf("right", "turn"), listOf("right", "indicator")), prefer = listOf("light", "state", "status")),
    Ctl.ENGINE_POWER to Spec(listOf(ENGINE, ENERGY, STATISTIC), keys = listOf(listOf("engine", "power")), prefer = listOf("value", "kw", "output")),
    Ctl.MOTOR_POWER to Spec(listOf(ENERGY, ENGINE, STATISTIC, INSTRUMENT), keys = listOf(listOf("motor", "power"), listOf("drive", "power")), prefer = listOf("front", "value", "kw")),
    Ctl.CHARGE_MINUTES to Spec(listOf(CHARGING, ENERGY), keys = listOf(listOf("charg", "rest", "time"), listOf("charg", "remain"), listOf("charg", "left"), listOf("full", "time"))),
    Ctl.ENGINE_RPM to Spec(listOf(ENGINE), get = listOf("getEngineSpeed"), keys = listOf(listOf("engine", "speed"), listOf("rpm"))),
)

/** A function found on this car: the device object, its getter/setter and zone argument. */
class Bound(val target: Any, val getter: Method?, val setter: Method?, val area: Int?) {
    fun describe(): String = buildString {
        append(target.javaClass.simpleName)
        getter?.let { append(" · ").append(it.name).append(sig(it)) }
        setter?.let { append(" · ").append(it.name).append(sig(it)) }
        area?.let { append(" · area ").append(it) }
    }

    private fun sig(m: Method) = "(" + m.parameterTypes.joinToString { it.simpleName } + ")"
}

object ControlResolver {

    private fun isInt(c: Class<*>) = c == Int::class.javaPrimitiveType
    private fun intParams(m: Method) = m.parameterTypes.all(::isInt)
    private fun returnsValue(m: Method) = m.returnType == Int::class.javaPrimitiveType ||
        m.returnType == Boolean::class.javaPrimitiveType || m.returnType == Float::class.javaPrimitiveType ||
        m.returnType == Double::class.javaPrimitiveType || m.returnType == Long::class.javaPrimitiveType

    fun resolve(spec: Spec, devices: Map<String, Any>, readOnly: Boolean): Bound? {
        for (name in spec.devices) {
            val target = devices[name] ?: continue
            val methods = target.javaClass.methods.filter { !Modifier.isStatic(it.modifiers) && intParams(it) }
            val area = areaFor(target.javaClass, spec)
            val maxGetArgs = if (area != null) 1 else 0

            val getter = pick(methods, spec.get, spec, "get", 0..maxGetArgs) { returnsValue(it) }
                ?: pick(methods, emptyList(), spec, "is", 0..maxGetArgs) { returnsValue(it) }
            val setter = if (readOnly) null else pick(methods, spec.set, spec, "set", 1..3) { true }
            if (getter != null || setter != null) return Bound(target, getter, setter, area)
        }
        return null
    }

    private fun pick(
        methods: List<Method>, exact: List<String>, spec: Spec, prefix: String,
        argc: IntRange, ok: (Method) -> Boolean,
    ): Method? {
        for (n in exact) methods.firstOrNull { it.name == n && it.parameterTypes.size in argc && ok(it) }?.let { return it }
        for (group in spec.keys) {
            val hits = methods.filter { m ->
                val l = m.name.lowercase()
                l.startsWith(prefix) && group.all { it in l } && m.parameterTypes.size in argc && ok(m)
            }
            if (hits.isNotEmpty()) {
                return hits.maxWith(compareBy<Method> { m -> spec.prefer.count { it in m.name.lowercase() } }
                    .thenByDescending { it.name.length })
            }
        }
        return null
    }

    private fun areaFor(cls: Class<*>, spec: Spec): Int? {
        if (spec.area.isEmpty()) return spec.areaFallback
        val fields = try { cls.fields.toList() } catch (_: Throwable) { emptyList() }
        for (frag in spec.area) {
            val f = fields.firstOrNull { f ->
                Modifier.isStatic(f.modifiers) && f.type == Int::class.javaPrimitiveType &&
                    (spec.areaDomain == null || f.name.contains(spec.areaDomain)) && f.name.contains(frag)
            }
            if (f != null) return runCatching { f.getInt(null) }.getOrNull()
        }
        return spec.areaFallback
    }

    fun read(b: Bound): Int? {
        val m = b.getter ?: return null
        val r = try {
            if (m.parameterTypes.isEmpty()) m.invoke(b.target) else m.invoke(b.target, b.area ?: return null)
        } catch (_: Throwable) {
            return null
        }
        return when (r) {
            is Boolean -> if (r) 1 else 0
            is Number -> r.toDouble().let { if (it.isNaN()) null else Math.round(it).toInt() }
            else -> null
        }
    }

    fun write(b: Bound, value: Int, ctrlSource: Int): Boolean {
        val m = b.setter ?: return false
        val args: Array<Any> = when (m.parameterTypes.size) {
            1 -> arrayOf(value)
            2 -> if (b.area != null) arrayOf(b.area, value) else arrayOf(ctrlSource, value)
            else -> if (b.area != null) arrayOf(ctrlSource, b.area, value) else arrayOf(ctrlSource, value, 0)
        }
        return try { m.invoke(b.target, *args); true } catch (_: Throwable) { false }
    }
}
