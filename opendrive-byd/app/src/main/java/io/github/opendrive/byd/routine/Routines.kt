package io.github.opendrive.byd.routine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import io.github.opendrive.byd.vehicle.VehicleRepository
import io.github.opendrive.byd.vehicle.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * One thing done after the car starts.
 * kind: "app" (value: "package/activity", label: its name), "music", "ac" (climate on),
 * "temp" (value: degrees), "nav" (value: the place searched in Maps).
 */
data class Act(val kind: String, val value: String = "", val label: String = "", val afterSec: Int = 0) {
    /** The same action, whatever the details of when it happened. */
    val sig: String get() = if (kind == "temp") "temp" else "$kind:$value"

    fun title(): String = when (kind) {
        "app" -> "Open ${label.ifBlank { value.substringBefore('/') }}"
        "music" -> "Play music"
        "ac" -> "Turn the AC on"
        "temp" -> "AC to ${value.toFloatOrNull()?.let { if (it % 1f == 0f) it.toInt().toString() else "%.1f".format(it) } ?: value}°"
        "nav" -> "Directions to $value"
        else -> kind
    }

    fun json() = JSONObject().put("k", kind).put("v", value).put("l", label).put("s", afterSec)

    companion object {
        fun from(j: JSONObject) = Act(j.getString("k"), j.optString("v"), j.optString("l"), j.optInt("s"))
    }
}

/** One car start and what was done in the minutes after it. */
data class Start(val at: Long, val acts: List<Act>) {
    fun json() = JSONObject().put("t", at).put("a", JSONArray().apply { acts.forEach { put(it.json()) } })

    companion object {
        fun from(j: JSONObject) = Start(j.getLong("t"), j.optJSONArray("a")?.let { a -> (0 until a.length()).map { Act.from(a.getJSONObject(it)) } } ?: emptyList())
    }
}

/**
 * A routine: on these [days] (Calendar.SUNDAY = 1 … SATURDAY = 7), when the car starts between
 * [from] and [to] (minutes after midnight), do [acts] in order.
 */
data class Routine(
    val id: Long,
    val name: String,
    val days: Set<Int>,
    val from: Int,
    val to: Int,
    val acts: List<Act>,
    val on: Boolean = true,
    /** Learned by OpenDrive (and not yet kept by the driver: a suggestion) or made by hand. */
    val learned: Boolean = false,
    val suggestion: Boolean = false,
) {
    /** Now is one of this routine's times. Past midnight (22:00 to 2:00) the early hours belong to the day before. */
    fun matches(day: Int, minute: Int): Boolean = on && !suggestion && when {
        from <= to -> day in days && minute in from..to
        minute >= from -> day in days
        minute <= to -> (if (day == 1) 7 else day - 1) in days
        else -> false
    }

    fun json() = JSONObject().put("id", id).put("n", name).put("d", JSONArray(days.sorted())).put("f", from).put("t", to)
        .put("a", JSONArray().apply { acts.forEach { put(it.json()) } }).put("on", on).put("l", learned).put("s", suggestion)

    /** The days in words: "Every day", "Weekdays", "Weekends" or "Mon, Wed, Fri". */
    fun daysText(): String = when (days) {
        (1..7).toSet() -> "Every day"
        WEEKDAYS -> "Weekdays"
        WEEKEND -> "Weekends"
        else -> ORDER.filter { it in days }.joinToString(", ") { DAY_NAMES[it] }
    }

    fun timeText() = "${clock(from)} – ${clock(to)}"

    companion object {
        val WEEKDAYS = setOf(2, 3, 4, 5, 6)
        val WEEKEND = setOf(1, 7)
        /** Monday first. */
        val ORDER = listOf(2, 3, 4, 5, 6, 7, 1)
        val DAY_NAMES = arrayOf("", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        fun clock(m: Int) = "%02d:%02d".format(m / 60, m % 60)

        fun from(j: JSONObject) = Routine(
            j.getLong("id"), j.getString("n"),
            j.optJSONArray("d")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } ?: (1..7).toSet(),
            j.optInt("f"), j.optInt("t", 1439),
            j.optJSONArray("a")?.let { a -> (0 until a.length()).map { Act.from(a.getJSONObject(it)) } } ?: emptyList(),
            j.optBoolean("on", true), j.optBoolean("l"), j.optBoolean("s"),
        )
    }
}

/** A routine about to run: the screen shows it with Cancel and Run now. */
data class Pending(val routine: Routine, val runAt: Long)

/**
 * OpenDrive's routines. For the first week it only watches: every time the car starts it notes the
 * time and what the driver does in the next minutes (the apps opened from OpenDrive, music playing,
 * the AC, places searched in Maps). After 7 days it finds what repeats at about the same time on
 * the same kind of day and offers it as a routine, which the driver keeps, edits or turns down.
 * It keeps learning after that, and new habits are offered too.
 */
object Routines {
    const val LEARN_DAYS = 7
    /** How long after a start what the driver does still counts as part of it. */
    private const val WINDOW_MS = 10 * 60_000L
    /** The screen off for at least this long, then on again: a new start. */
    private const val OFF_MS = 10 * 60_000L
    private const val KEEP = 120
    private const val COUNTDOWN_MS = 8_000L

    private var sp: SharedPreferences? = null
    private var starts = mutableListOf<Start>()
    private var routines = mutableListOf<Routine>()
    private var dismissed = mutableSetOf<String>()
    private var current: Start? = null
    private var currentAt = 0L // elapsed time of the current start
    private var screenOffAt = 0L
    private var runningUntil = 0L
    private var climateAtStart: Pair<Boolean?, Float?>? = null
    private var pendingJob: Job? = null

    private val _version = MutableStateFlow(0)
    /** Changes whenever anything here changes, so the screen redraws. */
    val version: StateFlow<Int> = _version
    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending

    @Synchronized
    fun init(c: Context) {
        if (sp != null) return
        val p = c.applicationContext.getSharedPreferences("opendrive_routines", Context.MODE_PRIVATE)
        sp = p
        runCatching { JSONArray(p.getString("starts", "[]")).let { a -> starts = (0 until a.length()).map { Start.from(a.getJSONObject(it)) }.toMutableList() } }
        runCatching { JSONArray(p.getString("routines", "[]")).let { a -> routines = (0 until a.length()).map { Routine.from(a.getJSONObject(it)) }.toMutableList() } }
        dismissed = p.getStringSet("dismissed", emptySet())!!.toMutableSet()
    }

    private fun save() {
        val p = sp ?: return
        p.edit()
            .putString("starts", JSONArray().apply { starts.takeLast(KEEP).forEach { put(it.json()) } }.toString())
            .putString("routines", JSONArray().apply { routines.forEach { put(it.json()) } }.toString())
            .putStringSet("dismissed", dismissed.toSet())
            .apply()
        _version.value++
    }

    // ---- what the screen shows ----

    val learning: Boolean get() = sp?.getBoolean("learn", true) ?: true
    val auto: Boolean get() = sp?.getBoolean("auto", true) ?: true
    fun allStarts(): List<Start> = starts.toList()
    fun all(): List<Routine> = routines.filter { !it.suggestion }
    fun suggestions(): List<Routine> = routines.filter { it.suggestion }
    /** When learning began (the first start counted), or 0. */
    val learnFrom: Long get() = sp?.getLong("from", 0L) ?: 0L

    /** The day of learning, 1 to 7, or 0 before the first start; above 7 once the week is over. */
    fun learnDay(now: Long = System.currentTimeMillis()): Int =
        if (learnFrom == 0L) 0 else ((now - learnFrom) / 86_400_000L).toInt() + 1

    fun learned(now: Long = System.currentTimeMillis()) = learnDay(now) > LEARN_DAYS

    fun setLearning(on: Boolean) { sp?.edit()?.putBoolean("learn", on)?.apply(); _version.value++ }
    fun setAuto(on: Boolean) { sp?.edit()?.putBoolean("auto", on)?.apply(); _version.value++ }

    /** Forgets everything watched and starts the 7 days again (the routines kept stay). */
    @Synchronized
    fun learnAgain() {
        starts.clear(); dismissed.clear(); routines.removeAll { it.suggestion }
        sp?.edit()?.putLong("from", 0L)?.apply()
        save()
    }

    // ---- the routines themselves ----

    @Synchronized
    fun put(r: Routine) {
        val i = routines.indexOfFirst { it.id == r.id }
        if (i >= 0) routines[i] = r else routines += r
        save()
    }

    @Synchronized
    fun remove(id: Long) {
        routines.firstOrNull { it.id == id }?.let { if (it.learned) dismissed += signature(it) }
        routines.removeAll { it.id == id }
        save()
    }

    /** A suggestion the driver wants: it becomes one of their routines. */
    fun keep(r: Routine) = put(r.copy(suggestion = false, on = true))

    /** A suggestion the driver does not want: never offered again. */
    @Synchronized
    fun decline(r: Routine) {
        dismissed += signature(r)
        routines.removeAll { it.id == r.id }
        save()
    }

    fun newId() = System.currentTimeMillis()

    private fun signature(r: Routine) = (if (r.days == Routine.WEEKEND) "we" else "wd") + "@" + (r.from / 120) + ":" +
        r.acts.map { it.sig }.sorted().joinToString(",")

    // ---- watching the car start and what the driver does ----

    fun screenOff() { screenOffAt = SystemClock.elapsedRealtime() }

    /**
     * The screen came on, or the head unit started. A start counts only after the screen was off
     * for a while (not a short dim at a light). Returns true for a new start.
     */
    @Synchronized
    fun carStarted(c: Context, boot: Boolean, scope: CoroutineScope): Boolean {
        init(c)
        val now = SystemClock.elapsedRealtime()
        val offLong = screenOffAt != 0L && now - screenOffAt >= OFF_MS
        if (!boot && !offLong) return false
        if (currentAt != 0L && now - currentAt < OFF_MS) return false
        val wall0 = System.currentTimeMillis()
        // OpenDrive restarted soon after the last start: the same drive
        // (a clock that was wrong at the last start and has gone back since says nothing)
        if (wall0 - (sp?.getLong("last", 0L) ?: 0L) in 0 until OFF_MS) return false
        sp?.edit()?.putLong("last", wall0)?.apply()
        screenOffAt = 0L
        currentAt = now
        if (learning) {
            if (learnFrom == 0L) sp?.edit()?.putLong("from", wall0)?.apply()
            val s = Start(wall0, emptyList())
            current = s
            starts += s
            save()
        }
        val car = VehicleRepository.shared(c).state.value
        climateAtStart = if (car.source == VehicleState.Source.BYD) car.climate.on to car.climate.driverTempC else null
        watch(c, scope)
        offer(c, scope, wall0)
        return true
    }

    /** Something the driver did. Ignored outside the minutes after a start, and while a routine runs. */
    @Synchronized
    fun record(kind: String, value: String = "", label: String = "") {
        val s = current ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - currentAt > WINDOW_MS) { current = null; return }
        if (now < runningUntil) return
        val act = Act(kind, value, label, ((now - currentAt) / 1000).toInt())
        // once each; a temperature changed several times keeps the last one
        val acts = s.acts.filter { it.sig != act.sig } + act
        if (acts == s.acts) return
        val next = s.copy(acts = acts)
        val i = starts.indexOfLast { it.at == s.at }
        if (i >= 0) starts[i] = next
        current = next
        save()
    }

    /** Music playing and the AC changing are noticed by looking, whichever app or button did it. */
    private fun watch(c: Context, scope: CoroutineScope) {
        if (!learning) return
        val am = c.getSystemService(AudioManager::class.java)
        val startAt = currentAt
        scope.launch(Dispatchers.Default) {
            while (currentAt == startAt && SystemClock.elapsedRealtime() - startAt < WINDOW_MS) {
                if (runCatching { am.isMusicActive }.getOrDefault(false)) record("music")
                val car = VehicleRepository.shared(c).state.value
                val was = climateAtStart
                if (was != null && car.source == VehicleState.Source.BYD) {
                    if (car.climate.on == true && was.first == false) record("ac")
                    val t = car.climate.driverTempC
                    if (t != null && was.second != null && t != was.second) record("temp", t.toString())
                }
                delay(5_000)
            }
        }
    }

    // ---- learning: what repeats ----

    /**
     * Finds the habits: starts on the same kind of day (weekdays or the weekend) within about an
     * hour of each other, and the things done in most of them.
     */
    @Synchronized
    fun relearn(now: Long = System.currentTimeMillis()) {
        if (!learned(now)) return
        val found = mutableListOf<Routine>()
        for ((days, minStarts) in listOf(Routine.WEEKDAYS to 3, Routine.WEEKEND to 2)) {
            val these = starts.filter { s -> dayOf(s.at) in days }.sortedBy { minuteOf(it.at) }
            // groups of starts at about the same time of day
            val groups = mutableListOf<MutableList<Start>>()
            for (s in these) {
                val g = groups.lastOrNull()
                if (g != null && minuteOf(s.at) - minuteOf(g.last().at) <= 60) g += s else groups += mutableListOf(s)
            }
            for (g in groups) {
                if (g.size < minStarts) continue
                val counts = g.flatMap { s -> s.acts.map { it.sig }.distinct() }.groupingBy { it }.eachCount()
                val keep = counts.filter { it.value * 10 >= g.size * 6 }.keys // done in 60% of these starts
                if (keep.isEmpty()) continue
                val acts = keep.map { sig ->
                    val all = g.flatMap { s -> s.acts.filter { it.sig == sig } }
                    val one = all.last()
                    val value = if (one.kind == "temp") all.mapNotNull { it.value.toFloatOrNull() }.sorted().let { it[it.size / 2] }.toString() else one.value
                    one.copy(value = value, afterSec = all.map { it.afterSec }.sorted()[all.size / 2])
                }.sortedBy { it.afterSec }
                val from = (minuteOf(g.first().at) - 30).coerceAtLeast(0)
                val to = (minuteOf(g.last().at) + 30).coerceAtMost(1439)
                val r = Routine(newId() + found.size, nameFor(minuteOf(g[g.size / 2].at), days), days, from, to, acts, learned = true, suggestion = true)
                found += r
            }
        }
        // offer only what is new: not turned down before, not the same as a routine already kept
        val known = routines.filter { !it.suggestion }.map { signature(it) }.toSet()
        routines.removeAll { it.suggestion }
        routines += found.filter { signature(it) !in dismissed && signature(it) !in known }
        save()
    }

    private fun nameFor(minute: Int, days: Set<Int>): String {
        val part = when (minute / 60) { in 4..10 -> "Morning"; in 11..13 -> "Midday"; in 14..17 -> "Afternoon"; in 18..21 -> "Evening"; else -> "Night" }
        return "$part drive" + if (days == Routine.WEEKEND) " (weekend)" else ""
    }

    fun dayOf(t: Long): Int = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.DAY_OF_WEEK)
    fun minuteOf(t: Long): Int = Calendar.getInstance().apply { timeInMillis = t }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

    // ---- running a routine ----

    /** At a start: the routine for now, after a short countdown the driver can cancel. */
    private fun offer(c: Context, scope: CoroutineScope, wall: Long) {
        relearn(wall)
        if (!auto) return
        val r = routines.firstOrNull { it.matches(dayOf(wall), minuteOf(wall)) } ?: return
        later(c, scope, r, 4_000L)
    }

    /** Shows [r] counting down, then runs it unless cancelled. */
    fun later(c: Context, scope: CoroutineScope, r: Routine, wait: Long = 0L) {
        pendingJob?.cancel()
        pendingJob = scope.launch {
            delay(wait)
            val p = Pending(r, System.currentTimeMillis() + COUNTDOWN_MS)
            _pending.value = p
            delay(COUNTDOWN_MS)
            if (_pending.value == p) { _pending.value = null; run(c, r) }
        }
    }

    fun cancel() { pendingJob?.cancel(); _pending.value = null }

    fun runNow(c: Context) {
        val p = _pending.value ?: return
        pendingJob?.cancel(); _pending.value = null
        run(c, p.routine)
    }

    /** Does the routine: the car first (AC), then the apps, then music, and Maps last so it ends in front. */
    fun run(c: Context, r: Routine) {
        val app = c.applicationContext
        // what the routine does is not something to learn from
        runningUntil = SystemClock.elapsedRealtime() + 60_000L
        CoroutineScope(Dispatchers.Main).launch {
            val car = VehicleRepository.shared(app)
            val order = r.acts.sortedBy { when (it.kind) { "ac" -> 0; "temp" -> 1; "app" -> 2; "music" -> 3; else -> 4 } }
            for (a in order) {
                runCatching {
                    when (a.kind) {
                        "ac" -> if (car.state.value.source == VehicleState.Source.BYD && car.state.value.climate.on != true) car.toggleClimate()
                        "temp" -> {
                            val st = car.state.value
                            val want = a.value.toFloatOrNull()
                            if (st.source == VehicleState.Source.BYD && want != null &&
                                (st.climate.driverTempC != want || st.climate.passengerTempC != want)) car.setTemps(want)
                        }
                        "app" -> {
                            val (pkg, cls) = (a.value + "/").split('/', limit = 3)
                            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                                .setComponent(ComponentName(pkg, cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                            if (runCatching { app.startActivity(i) }.isFailure)
                                app.packageManager.getLaunchIntentForPackage(pkg)?.let { app.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            delay(2_500) // let it open before the next one
                        }
                        "music" -> {
                            val am = app.getSystemService(AudioManager::class.java)
                            if (!am.isMusicActive) {
                                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
                                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
                            }
                        }
                        "nav" -> {
                            val uri = android.net.Uri.parse("google.navigation:q=" + android.net.Uri.encode(a.value))
                            val i = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            if (runCatching { app.startActivity(i) }.isFailure)
                                app.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(a.value))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }.onFailure { android.util.Log.i("OpenDriveRoutine", "${a.kind} failed: $it") }
                delay(800)
            }
            android.util.Log.i("OpenDriveRoutine", "ran ${r.name}: ${r.acts.joinToString { it.title() }}")
        }
    }

    // ---- the automatic test: a week of made-up starts ----

    @Synchronized
    fun fakeWeek(c: Context, apps: List<Pair<String, String>>) {
        init(c)
        val now = System.currentTimeMillis()
        starts.clear(); routines.removeAll { it.suggestion }; dismissed.clear()
        val a1 = apps.getOrNull(0); val a2 = apps.getOrNull(1)
        for (d in 8 downTo 1) {
            val day = Calendar.getInstance().apply { timeInMillis = now - d * 86_400_000L }
            val wd = day.get(Calendar.DAY_OF_WEEK) in Routine.WEEKDAYS
            fun at(h: Int, m: Int) = Calendar.getInstance().apply { timeInMillis = day.timeInMillis; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }.timeInMillis
            if (wd) {
                starts += Start(at(7, 40 + d % 3 * 5), listOfNotNull(a1?.let { Act("app", it.first, it.second, 12) }, Act("music", afterSec = 30), Act("temp", "22.0", afterSec = 50), Act("nav", "Work", afterSec = 70)))
                starts += Start(at(17, 10 + d % 2 * 10), listOfNotNull(a2?.let { Act("app", it.first, it.second, 8) }, Act("nav", "Home", afterSec = 40)))
            } else {
                starts += Start(at(11, 0 + d % 2 * 20), listOf(Act("music", afterSec = 20), Act("ac", afterSec = 25)))
            }
        }
        sp?.edit()?.putLong("from", now - 8 * 86_400_000L)?.apply()
        save()
        relearn(now)
    }
}
