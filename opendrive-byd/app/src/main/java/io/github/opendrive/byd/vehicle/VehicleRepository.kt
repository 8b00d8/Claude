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
import kotlinx.coroutines.flow.update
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
        pending.clear()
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
    fun start() {
        users++
        if (job?.isActive == true) return
        // connecting to the car's services can take a while: never on the screen's thread, so the app opens at once
        job = own.launch {
            if (source == null) reloadSource()
            var tick = 0
            while (isActive) {
                refresh()
                // the car's data allowed later (Allow everything, or BYD's Advanced permissions):
                // try the car again every 30 seconds, so live data starts without a restart
                if (++tick % RETRY_TICKS == 0 && prefs.dataMode != Prefs.DataMode.DEMO && source !is BydAutoSource) {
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
        val trip = TripTracker.update(st)
        _state.update { withPending(st.copy(trip = trip)) }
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

    // ---- commands: shown at once, sent one after another, then the car's own answer takes over ----

    /** A value sent to the car and shown until the car has had time to apply it. */
    private class Pending(val show: (VehicleState) -> VehicleState) { @Volatile var until = Long.MAX_VALUE }
    private val pending = java.util.concurrent.ConcurrentHashMap<Any, Pending>()

    /** What the car reports, with the values still on their way laid over it (or they would jump back and forth). */
    private fun withPending(st: VehicleState): VehicleState {
        val now = android.os.SystemClock.elapsedRealtime()
        var out = st
        for ((key, p) in pending) if (now > p.until) pending.remove(key, p) else out = p.show(out)
        return out
    }

    /**
     * One at a time and off the screen's thread: the car rejects commands sent too close together, and a
     * temperature change takes about a second. Of several quick taps on the same thing ([key]) only the last is sent.
     */
    private fun send(key: Any, show: (VehicleState) -> VehicleState, block: VehicleSource.() -> Boolean) {
        val s = source ?: return
        val p = Pending(show)
        pending[key] = p
        _state.update(show)
        commands.execute {
            if (pending[key] !== p) return@execute
            val ok = try { s.block() } catch (_: Throwable) { false }
            // refused: back to what the car says
            if (ok) p.until = android.os.SystemClock.elapsedRealtime() + HOLD_MS else pending.remove(key, p)
            Thread.sleep(250)
        }
    }

    fun toggleClimate() {
        val on = !(state.value.climate.on ?: false)
        send("power", { it.copy(climate = it.climate.copy(on = on)) }) { setClimatePower(on); true }
    }

    /** The smallest temperature step: BYD's climate takes whole degrees only. */
    private val tempStep get() = if (source is BydAutoSource) 1f else .5f

    /** One tap on + or - ([steps] 1 or -1), for both seats together as the car does. */
    fun stepTemp(steps: Int) {
        val c = state.value.climate
        setTemps((c.driverTempC ?: c.passengerTempC ?: 22f) + steps * tempStep)
    }

    /** The same temperature on the left and on the right. */
    fun setTemps(celsius: Float) {
        setTemp(true, celsius)
        setTemp(false, celsius)
    }

    fun setTemp(driver: Boolean, celsius: Float) {
        val step = tempStep
        val t = (Math.round(celsius / step) * step).coerceIn(17f, 32f)
        send(if (driver) "driver" else "passenger", {
            it.copy(climate = if (driver) it.climate.copy(driverTempC = t) else it.climate.copy(passengerTempC = t))
        }) { setTemperature(driver, t); true }
    }

    /**
     * Sends a body/comfort/drive command. Returns null on success, otherwise why it was refused.
     */
    fun set(ctl: Ctl, value: Int): Refusal? {
        val st = state.value
        if (source == null || ctl !in st.writable) return Refusal.UNSUPPORTED
        if (!ctl.moving && !st.parked) return Refusal.MOVING
        val v = value.coerceIn(0, ctl.max)
        send(ctl, { it.copy(values = it.values + (ctl to v)) }) { set(ctl, v) }
        return null
    }

    /** Stops the sunroof or the blind where it is. */
    fun roofStop(ctl: Ctl) {
        val s = source ?: return
        pending.remove(ctl)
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
        // windows that do not say how far they are open are closed too, to be sure
        if (st.windowControl && Ctl.windows.any { (st[it] ?: 1) > 0 }) { window(null, WindowCmd.CLOSE); done += "windows closing" }
        if ((st[Ctl.SUNROOF] ?: 1) > 0 && set(Ctl.SUNROOF, 0) == null) done += "sunroof closing"
        if (st[Ctl.MIRROR_FOLD] != 1 && set(Ctl.MIRROR_FOLD, 1) == null) done += "mirrors folding"
        android.util.Log.i("OpenDriveCar", "leaving the car: $done (source ${s.kind})")
        return done
    }

    /** Opens, closes or stops one window ([index] 0..3) or all of them (null). */
    fun window(index: Int?, cmd: Int) {
        val s = source ?: return
        commands.execute { try { s.window(index, cmd) } catch (_: Throwable) {}; Thread.sleep(250) }
    }

    enum class Refusal { UNSUPPORTED, MOVING }

    companion object {
        const val POLL_MS = 500L
        private const val RETRY_TICKS = 60
        /** How long a value just sent is shown while the car takes it on. */
        private const val HOLD_MS = 3_000L
        @Volatile private var shared: VehicleRepository? = null

        /** The one reader of the car for the whole app. */
        fun shared(c: Context): VehicleRepository = shared ?: synchronized(this) {
            shared ?: VehicleRepository(c.applicationContext, Prefs(c.applicationContext)).also { shared = it }
        }
    }
}
