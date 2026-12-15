package io.github.opendrive.byd.vehicle

import android.content.Context
import io.github.opendrive.byd.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Polls the active [VehicleSource] and publishes the latest [VehicleState]. */
class VehicleRepository private constructor(private val context: Context, private val prefs: Prefs) {

    private val _state = MutableStateFlow(VehicleState())
    val state: StateFlow<VehicleState> = _state.asStateFlow()

    @Volatile private var source: VehicleSource? = null
    private val commands = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var job: Job? = null

    fun reloadSource() {
        source = when (prefs.dataMode) {
            Prefs.DataMode.AUTO -> BydAutoSource.createIfAvailable(context) ?: DemoSource()
            Prefs.DataMode.BYD -> BydAutoSource.createIfAvailable(context)
            Prefs.DataMode.DEMO -> DemoSource()
        }
        refresh()
    }

    /** Runs the polling for everyone (the screen and the background service share one reader). */
    private val own = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)
    private var users = 0

    /** Starts reading the car, once for all users; [stop] once per [start]. */
    @Synchronized
    fun start(@Suppress("UNUSED_PARAMETER") scope: CoroutineScope? = null) {
        users++
        if (job?.isActive == true) return
        // connecting to the car's services can take a while: never on the screen's thread, so the app opens at once
        job = own.launch {
            if (source == null) reloadSource()
            var tick = 0
            while (isActive) {
                refresh()
                // the car's data allowed later (Allow everything, or BYD's Advanced permissions):
                // in Auto, try the car again every 30 seconds, so live data starts without a restart
                if (++tick % RETRY_TICKS == 0 && prefs.dataMode == Prefs.DataMode.AUTO && source !is BydAutoSource) {
                    BydAutoSource.createIfAvailable(context)?.let { source = it; android.util.Log.i("OpenDriveCar", "car data now live") }
                }
                delay(POLL_MS)
            }
        }
    }

    @Synchronized
    fun stop() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) { job?.cancel(); job = null }
    }

    init {
        TripTracker.init(context)
        Achievements.init(context)
        // a newly earned achievement appears as a banner on the home
        Achievements.onEarned = { a ->
            // outside OpenDrive (Chrome, Maps, the car's screens): a card at the top and a notification
            if (!io.github.opendrive.byd.service.HubService.appShown) io.github.opendrive.byd.service.AwardPopup.show(context, a.title, a.text)
            io.github.opendrive.byd.phone.NoticeHub.post(
                io.github.opendrive.byd.phone.Notice(
                    id = "award:" + a.id, source = io.github.opendrive.byd.phone.Notice.Source.CAR,
                    app = context.packageName, appName = "Achievement earned",
                    title = a.title, text = a.text, time = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun refresh() {
        val s = source
        val st = try {
            s?.read() ?: VehicleState()
        } catch (t: Throwable) {
            VehicleState()
        }
        _state.value = st.copy(trip = TripTracker.update(st))
        tyreWatch(st)
    }

    private var tyreWarnedAt = 0L

    /** A tyre losing pressure: a banner on the screen, at most once every half hour. */
    private fun tyreWatch(st: VehicleState) {
        if (st.source != VehicleState.Source.BYD) return
        val names = listOf("Front left", "Front right", "Rear left", "Rear right")
        val low = st.tyresKpa.withIndex().filter { (_, k) -> k != null && k in 50f..185f }
        if (low.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - tyreWarnedAt < 30 * 60_000L) return
        tyreWarnedAt = now
        io.github.opendrive.byd.phone.NoticeHub.post(
            io.github.opendrive.byd.phone.Notice(
                id = "tyre", source = io.github.opendrive.byd.phone.Notice.Source.CAR, app = context.packageName,
                appName = "Tyre pressure low",
                title = low.joinToString(", ") { (i, k) -> "${names[i]} %.0f kPa".format(k) },
                text = "Check the tyres when it is safe to stop", time = now,
            ),
        )
    }

    // ---- climate commands: optimistic update, then the next poll confirms ----

    private fun command(block: VehicleSource.() -> Unit, optimistic: (ClimateState) -> ClimateState) {
        val s = source ?: return
        _state.value = _state.value.copy(climate = optimistic(_state.value.climate))
        // one at a time and off the screen's thread: the car rejects commands sent too close together,
        // and a temperature change takes about a second
        commands.execute {
            try { s.block() } catch (_: Throwable) {}
            Thread.sleep(250)
        }
    }

    fun toggleClimate() {
        val on = !(state.value.climate.on ?: false)
        command({ setClimatePower(on) }) { it.copy(on = on) }
    }

    fun changeTemp(driver: Boolean, delta: Float) {
        val c = state.value.climate
        val cur = (if (driver) c.driverTempC else c.passengerTempC) ?: 22f
        val next = (cur + delta).coerceIn(17f, 32f)
        command({ setTemperature(driver, next) }) {
            if (driver) it.copy(driverTempC = next) else it.copy(passengerTempC = next)
        }
    }

    /** Both seats together, as the car does: the same temperature on the left and on the right. */
    fun changeBothTemps(delta: Float) {
        val c = state.value.climate
        val cur = c.driverTempC ?: c.passengerTempC ?: 22f
        val next = (cur + delta).coerceIn(17f, 32f)
        command({ setTemperature(true, next) }) { it.copy(driverTempC = next, passengerTempC = next) }
        command({ setTemperature(false, next) }) { it.copy(driverTempC = next, passengerTempC = next) }
    }

    fun changeFan(delta: Int) {
        val c = state.value.climate
        val next = ((c.fanLevel ?: 0) + delta).coerceIn(1, c.fanMax)
        command({ setFanLevel(next) }) { it.copy(fanLevel = next) }
    }

    fun toggleCompressor() {
        val on = !(state.value.climate.compressorOn ?: false)
        command({ setCompressor(on) }) { it.copy(compressorOn = on) }
    }

    fun setWindMode(mode: Int) {
        command({ setWindMode(mode) }) { it.copy(windMode = mode) }
    }

    fun toggleRecirculation() {
        val on = !(state.value.climate.recirculation ?: false)
        command({ setRecirculation(on) }) { it.copy(recirculation = on) }
    }

    enum class Scene { COOL, WARM, CLEAR }

    /**
     * One tap, several settings, sent one after another:
     * cool down = coldest, A/C on, recirculating, full fan to the face;
     * warm up = 28 °C, recirculating, strong fan to the feet (warm air rises);
     * clear view = front demist, A/C on to dry the air, fresh air, strong fan to the windscreen.
     */
    fun scene(sc: Scene) {
        val c = state.value.climate
        if (c.on != true) {
            command({ setClimatePower(true) }) { it.copy(on = true) }
            commands.execute { Thread.sleep(800) } // let the unit wake before the rest
        }
        fun temps(t: Float) {
            command({ setTemperature(true, t) }) { it.copy(driverTempC = t) }
            command({ setTemperature(false, t) }) { it.copy(passengerTempC = t) }
        }
        fun compressor(on: Boolean) = command({ setCompressor(on) }) { it.copy(compressorOn = on) }
        fun recirc(on: Boolean) = command({ setRecirculation(on) }) { it.copy(recirculation = on) }
        fun fan(level: Int) { val l = level.coerceIn(1, c.fanMax); command({ setFanLevel(l) }) { it.copy(fanLevel = l) } }
        when (sc) {
            Scene.COOL -> { temps(17f); compressor(true); recirc(true); setWindMode(1); fan(c.fanMax) }
            Scene.WARM -> { temps(28f); recirc(true); setWindMode(3); fan(c.fanMax - 2) }
            Scene.CLEAR -> {
                if (Ctl.DEFROST_FRONT in state.value.writable) set(Ctl.DEFROST_FRONT, 1)
                compressor(true); recirc(false); setWindMode(5); fan(c.fanMax - 1)
            }
        }
    }

    /**
     * Sends a body/comfort/drive command. Returns null on success, otherwise why it was refused.
     */
    fun set(ctl: Ctl, value: Int): Refusal? {
        val s = source ?: return Refusal.UNSUPPORTED
        val st = state.value
        if (ctl !in st.writable) return Refusal.UNSUPPORTED
        if (!ctl.moving && !st.parked) return Refusal.MOVING
        val v = value.coerceIn(0, ctl.max)
        _state.value = st.copy(values = st.values + (ctl to v))
        commands.execute { try { s.set(ctl, v) } catch (_: Throwable) {}; Thread.sleep(250) }
        return null
    }

    /** Stops the sunroof or the blind where it is. */
    fun roofStop(ctl: Ctl) {
        val s = source ?: return
        commands.execute { try { s.set(ctl, BydBus.ROOF_STOP) } catch (_: Throwable) {} }
    }

    /**
     * Leaving the car: every window and the sunroof closed and the mirrors folded, each only where this car has it.
     * Returns what was done, in words.
     */
    fun leaveCar(): List<String> {
        val st = state.value
        val s = source ?: return emptyList()
        val done = mutableListOf<String>()
        if (st.windowControl) { window(null, WindowCmd.CLOSE); done += "windows closing" }
        if (Ctl.SUNROOF in st.writable) { set(Ctl.SUNROOF, 0); done += "sunroof closing" }
        if (Ctl.MIRROR_FOLD in st.writable) { set(Ctl.MIRROR_FOLD, 1); done += "mirrors folding" }
        android.util.Log.i("OpenDriveCar", "leaving the car: $done (source ${s.kind})")
        return done
    }

    /** Opens, closes or stops one window ([index] 0..3) or all of them (null). */
    fun window(index: Int?, cmd: Int) {
        val s = source ?: return
        commands.execute { try { s.window(index, cmd) } catch (_: Throwable) {}; Thread.sleep(250) }
    }

    enum class Refusal { UNSUPPORTED, MOVING, FAILED }

    /** The BYD source, for the diagnostics screen (null in demo mode). */
    val byd: BydAutoSource? get() = source as? BydAutoSource

    companion object {
        const val POLL_MS = 500L
        private const val RETRY_TICKS = 60
        @Volatile private var shared: VehicleRepository? = null

        /** The one reader of the car for the whole app. */
        fun shared(c: Context): VehicleRepository = shared ?: synchronized(this) {
            shared ?: VehicleRepository(c.applicationContext, Prefs(c.applicationContext)).also { shared = it }
        }
    }
}
