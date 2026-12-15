package io.github.opendrive.byd.vehicle

import android.content.Context

/**
 * Reads BYD DiLink's built-in vehicle API (android.hardware.bydauto.*), the same interface
 * third-party car launchers use for speed, battery and climate.
 *
 * The API is undocumented. Class, method and constant names below come from public community
 * reverse engineering and can differ between firmware versions, so every value is looked up
 * through several candidate names and is allowed to be missing. Use Settings → Vehicle
 * diagnostics in the app to see exactly what your car exposes.
 */
class BydAutoSource private constructor(app: Context) : VehicleSource {

    /** Passes BYD's in-process permission checks; see [BydPermissionContext]. */
    private val context: Context = BydPermissionContext(app)

    override val kind = VehicleState.Source.BYD

    private val speed = device(SPEED)
    private val stats = device(STATISTIC)
    private val ac = device(AC)
    private val gearbox = device(GEARBOX)
    private val tyre = device(TYRE)
    private val sensor = device(SENSOR)
    private val radarDev = device(RADAR)

    private val acClass = Reflect.findClass(AC)
    private val areaMain = acClass?.let { Reflect.intConst(it, "AC_TEMPERATURE_MAIN", "AC_TEMP_MAIN") } ?: 1
    private val areaDeputy = acClass?.let { Reflect.intConst(it, "AC_TEMPERATURE_DEPUTY", "AC_TEMP_DEPUTY") } ?: 2
    private val areaOut = acClass?.let { Reflect.intConst(it, "AC_TEMPERATURE_OUT", "AC_TEMP_OUT") } ?: 4
    /** Who is asking: 0 = the screen buttons, the value BYD's climate accepts (measured on a car). */
    private val ctrlSource = 0

    private val gearNames: Map<Int, String> = Reflect.findClass(GEARBOX)?.let {
        Reflect.constantsWithPrefix(it, "GEARBOX_AUTO_MODE_")
    } ?: emptyMap()

    private fun device(name: String): Any? =
        Reflect.findClass(name)?.let { Reflect.instance(it, context) }

    /** Every BYD device object present on this car. */
    val devices: Map<String, Any> = ALL.mapNotNull { n -> device(n)?.let { n to it } }.toMap()

    /** Body, comfort and drive functions found on this firmware. */
    val controls: Map<Ctl, Bound> = Ctl.entries.mapNotNull { c ->
        SPECS[c]?.let { spec -> runCatching { ControlResolver.resolve(spec, devices, c.readOnly) }.getOrNull()?.let { c to it } }
    }.toMap()

    /** BYD's general signal bus: the indicators and the steering angle (as Dudu reads them). */
    private val bus: BydBus? = BydBus.create(context)
    private var leftAt = 0L
    private var rightAt = 0L

    private val writable = controls.filterValues { it.setter != null }.keys +
        (if (ac != null) setOf(Ctl.AC_AUTO, Ctl.DEFROST_FRONT, Ctl.DEFROST_REAR) else emptySet())

    val isAvailable: Boolean get() = devices.isNotEmpty()

    override fun read(): VehicleState {
        val spd = speed?.let { Reflect.number(it, listOf("getCurrentSpeed", "getSpeed", "getVehicleSpeed")) }

        val soc = stats?.let { Reflect.number(it, listOf("getElecPercentageValue", "getSOCValue", "getElecPercentage")) }
        val evRange = stats?.let { Reflect.number(it, listOf("getElecDrivingRangeValue", "getEVDrivingRangeValue", "getElecDrivingRange")) }
        val fuel = stats?.let { Reflect.number(it, listOf("getFuelPercentageValue", "getFuelPercentage")) }
        val fuelRange = stats?.let { Reflect.number(it, listOf("getFuelDrivingRangeValue", "getFuelDrivingRange")) }
        val odo = stats?.let { Reflect.number(it, listOf("getTotalMileageValue", "getTotalMileage", "getMileageValue")) }

        val gearRaw = gearbox?.let { Reflect.number(it, listOf("getGearboxAutoModeType", "getGearboxMode", "getGear")) }?.toInt()

        val outside = ac?.let { Reflect.number(it, listOf("getTemprature", "getTemperature"), areaOut) }
            ?: sensor?.let { Reflect.number(it, listOf("getTemperatureValue", "getOutCarTemperature", "getOutsideTemperature")) }

        val tyres = tyre?.let { t ->
            val cls = t.javaClass
            listOf(
                Reflect.intConst(cls, "TYRE_LEFT_FRONT", "TYRE_POSITION_LEFT_FRONT", "LEFT_FRONT") ?: 1,
                Reflect.intConst(cls, "TYRE_RIGHT_FRONT", "TYRE_POSITION_RIGHT_FRONT", "RIGHT_FRONT") ?: 2,
                Reflect.intConst(cls, "TYRE_LEFT_REAR", "TYRE_POSITION_LEFT_REAR", "LEFT_REAR") ?: 3,
                Reflect.intConst(cls, "TYRE_RIGHT_REAR", "TYRE_POSITION_RIGHT_REAR", "RIGHT_REAR") ?: 4,
            ).map { area ->
                Reflect.number(t, listOf("getTyrePressureValue", "getTyrePressure"), area)
                    ?.toFloat()?.takeIf { it in 50f..450f }
            }
        } ?: emptyList()

        return VehicleState(
            source = kind,
            speedKmh = spd?.toFloat()?.takeIf { it in 0f..300f },
            gear = gearRaw?.let(::gearLabel),
            batteryPct = soc?.toFloat()?.takeIf { it in 0f..100f },
            evRangeKm = evRange?.toInt()?.takeIf { it in 0..2000 },
            fuelPct = fuel?.toFloat()?.takeIf { it in 0f..100f },
            fuelRangeKm = fuelRange?.toInt()?.takeIf { it in 0..2000 },
            odometerKm = odo?.toInt()?.takeIf { it in 0..2_000_000 },
            outsideTempC = outside?.toFloat()?.takeIf { it in -50f..70f },
            tyresKpa = tyres,
            climate = readClimate(),
            values = readControls(),
            writable = writable + (bus?.supported?.toSet() ?: emptySet()),
            windowControl = windowsSeen,
            radar = readRadar(),
        )
    }

    // ---- doors, boot and bonnet ----
    // BYD's devices share a generic get(deviceType, featureId). The feature numbers below are the
    // ones the open-source BYDMate project reads on real BYD cars (DiLink 3 and 5):
    // doors and bonnet 0 = closed, 1 = open; boot 2 = closed, 1 = open, 3 = moving.
    private val bodywork = device(BODYWORK)
    private val featureGet: java.lang.reflect.Method? = (bodywork ?: ac)?.let { d ->
        generateSequence<Class<*>>(d.javaClass) { it.superclass }.flatMap { it.declaredMethods.asSequence() }
            .firstOrNull { m ->
                m.name == "get" && m.parameterTypes.size == 2 &&
                    m.parameterTypes.all { it == Int::class.javaPrimitiveType } &&
                    (m.returnType == Int::class.javaPrimitiveType || m.returnType == Integer::class.java)
            }?.apply { runCatching { isAccessible = true } }
    }

    private fun feature(fid: Int): Int? {
        val m = featureGet ?: return null
        val d = bodywork ?: ac ?: return null
        return (runCatching { m.invoke(d, BODYWORK_TYPE, fid) }.getOrNull() as? Number)?.toInt()
    }

    private fun readOpenings(): Map<Ctl, Int> {
        val out = HashMap<Ctl, Int>()
        for ((c, fid) in DOOR_FEATURES) {
            when (val v = feature(fid)) {
                0 -> out[c] = 0
                1 -> out[c] = 1
                else -> if (c == Ctl.TRUNK && v == 2) out[c] = 0 else if (c == Ctl.TRUNK && v == 3) out[c] = 1
            }
        }
        return out
    }

    private fun readControls(): Map<Ctl, Int> {
        val out = HashMap<Ctl, Int>()
        val openings = readOpenings()
        // AUTO: BYD's control mode is 0 = auto, 1 = manual
        ac?.let { a -> Reflect.number(a, listOf("getAcControlMode"))?.let { out[Ctl.AC_AUTO] = if (it.toInt() == 0) 1 else 0 } }
        for ((c, b) in controls) {
            val v = ControlResolver.read(b) ?: continue
            out[c] = when {
                c == Ctl.AC_AUTO && Ctl.AC_AUTO in out -> continue
                // doors, boot, bonnet: only 1 means open; closed, moving and "no answer" are not
                c in Ctl.openings -> openings[c] ?: if (v == 1) 1 else 0
                c.max == 1 && !c.readOnly -> if (v == 1) 1 else 0
                c.max in 2..3 -> v.coerceIn(0, c.max)
                c.max == 100 -> v.coerceIn(0, 100)
                else -> v
            }
        }
        out.putAll(openings)
        bus?.let { b ->
            Ctl.windows.forEachIndexed { i, w -> b.windowPercent(i)?.let { out[w] = it; if (b.hasWindows) windowsSeen = true } }
            b.readComfort(out)
            b.steering()?.let { out[Ctl.STEERING] = it }
            b.turnSignals()?.let { t ->
                // the signal follows the lamp, which flashes: an indicator counts as on until it has been dark for a moment
                val now = android.os.SystemClock.elapsedRealtime()
                if (t and 1 != 0) leftAt = now
                if (t and 2 != 0) rightAt = now
                out[Ctl.TURN_LEFT] = if (now - leftAt < 1200) 1 else 0
                out[Ctl.TURN_RIGHT] = if (now - rightAt < 1200) 1 else 0
            }
        }
        return out
    }

    override fun window(index: Int?, cmd: Int): Boolean = bus?.window(index, cmd) ?: false

    /** The windows answered with a position at least once: they can be driven from the screen. */
    @Volatile private var windowsSeen = false

    /**
     * The parking sensors, as BYD's radar reports them: for each of 8 places (front left, front right, rear left,
     * rear right, left, right, front left middle, front right middle) 1 clear, 2 green, 3 yellow, 4 red.
     * Null when this car has no sensors that answer.
     */
    private fun readRadar(): List<Int>? {
        val d = radarDev ?: return null
        val all = runCatching { d.javaClass.getMethod("getAllRadarProbeStates").invoke(d) as? IntArray }.getOrNull()?.toList()
        val list = all?.takeIf { it.size >= 4 } ?: (1..8).map { a -> Reflect.number(d, listOf("getRadarProbeState"), a)?.toInt() ?: 0 }
        return list.map { if (it in 1..4) it else 0 }.takeIf { l -> l.any { it in 1..4 } }
    }

    override fun set(ctl: Ctl, value: Int): Boolean {
        // the comfort and body controls this car answered for on BYD's signal bus
        bus?.let { b -> if (ctl in b.supported) return b.set(ctl, value) }
        val a = ac
        if (a != null) when (ctl) {
            // (source, mode): 0 = auto, 1 = manual
            Ctl.AC_AUTO -> return Reflect.call(a, "setAcControlMode", intArrayOf(ctrlSource, if (value == 1) 0 else 1))
            // (source, state, area): area 0 = front windscreen, 1 = rear window
            Ctl.DEFROST_FRONT -> if (Reflect.call(a, "setAcDefrostState", intArrayOf(ctrlSource, value, 0))) return true
            Ctl.DEFROST_REAR -> if (Reflect.call(a, "setAcDefrostState", intArrayOf(ctrlSource, value, 1))) return true
            else -> {}
        }
        val b = controls[ctl] ?: return false
        return ControlResolver.write(b, value, ctrlSource)
    }

    private fun gearLabel(raw: Int): String? {
        gearNames[raw]?.let { return it.removePrefix("GEARBOX_AUTO_MODE_").take(2) }
        return when (raw) { // fallback guess
            1 -> "P"; 2 -> "R"; 3 -> "N"; 4 -> "D"; 5 -> "S"
            else -> null
        }
    }

    private fun readClimate(): ClimateState {
        val a = ac ?: return ClimateState()
        val on = Reflect.number(a, listOf("getAcStartState", "getAcPowerState"))
        val drv = Reflect.number(a, listOf("getTemprature", "getTemperature"), areaMain)
        val pas = Reflect.number(a, listOf("getTemprature", "getTemperature"), areaDeputy)
        val fan = Reflect.number(a, listOf("getAcWindLevel", "getWindLevel"))
        val comp = Reflect.number(a, listOf("getAcCompressorMode", "getCompressorMode"))
        val cycle = Reflect.number(a, listOf("getAcCycleMode", "getCycleMode"))
        val wind = Reflect.number(a, listOf("getAcWindMode", "getWindMode"))
        return ClimateState(
            on = on?.let { it.toInt() == 1 },
            driverTempC = drv?.toFloat()?.takeIf { it in 10f..40f },
            passengerTempC = pas?.toFloat()?.takeIf { it in 10f..40f },
            fanLevel = fan?.toInt()?.takeIf { it in 0..10 },
            compressorOn = comp?.let { it.toInt() == 1 },
            // BYD: cycle mode 0 = fresh air, 1 = recirculation (community notes)
            recirculation = cycle?.let { it.toInt() == 1 },
            windMode = wind?.toInt()?.takeIf { it in 1..7 },
        )
    }

    override fun setClimatePower(on: Boolean) {
        val a = ac ?: return
        if (on) Reflect.call(a, "start", intArrayOf(ctrlSource), intArrayOf())
        else Reflect.call(a, "stop", intArrayOf(ctrlSource), intArrayOf())
    }

    override fun setTemperature(driver: Boolean, celsius: Float) {
        val a = ac ?: return
        val area = if (driver) areaMain else areaDeputy
        val v = celsius.toInt().coerceIn(17, 32)
        // BYD takes a temperature in two steps: (zone, °C, source, 1) to arm it, then the same with 2
        // half a second later to commit it. Measured on a car by the byd-thaivoice project.
        if (Reflect.call(a, "setAcTemperature", intArrayOf(area, v, ctrlSource, 1))) {
            Thread.sleep(500)
            Reflect.call(a, "setAcTemperature", intArrayOf(area, v, ctrlSource, 2))
        } else {
            Reflect.call(a, "setAcTemperature", intArrayOf(ctrlSource, area, v), intArrayOf(area, v))
        }
    }

    override fun setFanLevel(level: Int) {
        val a = ac ?: return
        // (source, level 1..7); level 0 means switch the fan off, which BYD does by stopping the climate
        if (level <= 0) Reflect.call(a, "stop", intArrayOf(ctrlSource), intArrayOf())
        else Reflect.call(a, "setAcWindLevel", intArrayOf(ctrlSource, level.coerceAtMost(7)), intArrayOf(level))
    }

    override fun setCompressor(on: Boolean) {
        val a = ac ?: return
        val v = if (on) 1 else 0
        Reflect.call(a, "setAcCompressorMode", intArrayOf(ctrlSource, v), intArrayOf(v))
    }

    override fun setWindMode(mode: Int) {
        val a = ac ?: return
        // (source, mode), measured on a car by the byd-thaivoice project
        Reflect.call(a, "setAcWindMode", intArrayOf(ctrlSource, mode), intArrayOf(mode))
    }

    override fun setRecirculation(on: Boolean) {
        val a = ac ?: return
        val v = if (on) 1 else 0
        Reflect.call(a, "setAcCycleMode", intArrayOf(ctrlSource, v), intArrayOf(v))
    }

    companion object {
        const val PKG = "android.hardware.bydauto"

        /** BYD device type of the body functions in get(type, feature). */
        private const val BODYWORK_TYPE = 1001
        private val DOOR_FEATURES = mapOf(
            Ctl.DOOR_FL to 692060168, Ctl.DOOR_FR to 692060170,
            Ctl.DOOR_RL to 692060172, Ctl.DOOR_RR to 692060174,
            Ctl.HOOD to 692060188, Ctl.TRUNK to 1074790416,
        )
        const val SPEED = "$PKG.speed.BYDAutoSpeedDevice"
        const val STATISTIC = "$PKG.statistic.BYDAutoStatisticDevice"
        const val AC = "$PKG.ac.BYDAutoAcDevice"
        const val GEARBOX = "$PKG.gearbox.BYDAutoGearboxDevice"
        const val TYRE = "$PKG.tyre.BYDAutoTyreDevice"
        const val SENSOR = "$PKG.sensor.BYDAutoSensorDevice"
        const val ENERGY = "$PKG.energy.BYDAutoEnergyDevice"
        const val BODYWORK = "$PKG.bodywork.BYDAutoBodyworkDevice"
        const val CHARGING = "$PKG.charging.BYDAutoChargingDevice"
        const val INSTRUMENT = "$PKG.instrument.BYDAutoInstrumentDevice"
        const val DOORLOCK = "$PKG.doorlock.BYDAutoDoorLockDevice"
        const val LIGHT = "$PKG.light.BYDAutoLightDevice"
        const val SETTING = "$PKG.setting.BYDAutoSettingDevice"
        const val ENGINE = "$PKG.engine.BYDAutoEngineDevice"
        const val SAFETYBELT = "$PKG.safetybelt.BYDAutoSafetyBeltDevice"
        const val RADAR = "$PKG.radar.BYDAutoRadarDevice"
        const val PANORAMA = "$PKG.panorama.BYDAutoPanoramaDevice"
        const val MULTIMEDIA = "$PKG.multimedia.BYDAutoMultimediaDevice"

        /** Every interface the launcher and the diagnostics screen probe. */
        val ALL = listOf(
            SPEED, STATISTIC, AC, GEARBOX, TYRE, SENSOR, ENERGY, BODYWORK, CHARGING, INSTRUMENT,
            DOORLOCK, LIGHT, SETTING, ENGINE, SAFETYBELT, RADAR, PANORAMA, MULTIMEDIA,
        )

        fun createIfAvailable(context: Context): BydAutoSource? =
            try {
                BydAutoSource(context.applicationContext).takeIf { it.isAvailable }
            } catch (t: Throwable) {
                null
            }
    }
}
