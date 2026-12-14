package io.github.opendrive.byd.vehicle

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar

/** One achievement: how far along it is (0 to 1) and when it was earned. */
data class Achievement(
    val id: String,
    val title: String,
    val text: String,
    val icon: String,
    val progress: Float,
    val earnedAt: Long?,
    /** e.g. "312 of 1,000 km". */
    val count: String? = null,
)

/**
 * Achievements earned by driving: worked out from the trips OpenDrive has counted and the
 * charges it has seen. When one is earned the home shows a banner.
 */
object Achievements {
    private var sp: SharedPreferences? = null
    /** Called when a new achievement is earned (the activity shows a banner). */
    @Volatile var onEarned: ((Achievement) -> Unit)? = null

    fun init(c: Context) {
        if (sp == null) sp = c.applicationContext.getSharedPreferences("opendrive_awards", Context.MODE_PRIVATE)
    }

    private fun fmt(n: Float) = "%,d".format(n.toInt())

    /** Every achievement, earned ones first. */
    @Synchronized
    fun all(): List<Achievement> {
        val trips = TripTracker.history()
        val tot = TripTracker.totals()
        val cal = Calendar.getInstance()
        fun hour(ms: Long) = cal.apply { timeInMillis = ms }.get(Calendar.HOUR_OF_DAY)
        fun dow(ms: Long) = cal.apply { timeInMillis = ms }.get(Calendar.DAY_OF_WEEK)
        fun dayIndex(ms: Long) = (ms + java.util.TimeZone.getDefault().getOffset(ms)) / 86_400_000L
        val longest = trips.maxOfOrNull { it.km } ?: 0f
        val longestMin = trips.maxOfOrNull { it.movingMs / 60_000f } ?: 0f
        val electric = trips.filter { (it.fuelUsed ?: 1f) <= 0.01f && (it.batteryUsed ?: 0f) > 0f }
        val electricBest = electric.maxOfOrNull { it.km } ?: 0f
        val days = trips.map { dayIndex(it.startMs) }.toSortedSet()
        var streak = 0; var run = 0; var prev = Long.MIN_VALUE
        for (d in days) { run = if (d == prev + 1) run + 1 else 1; streak = maxOf(streak, run); prev = d }
        val defs = listOf(
            def("first", "First drive", "Drive your first trip with OpenDrive", "flag", if (tot.trips >= 1) 1f else 0f),
            def("km100", "100 km club", "Drive 100 km", "road", tot.km / 100f, "${fmt(minOf(tot.km, 100f))} of 100 km"),
            def("km1000", "Thousand", "Drive 1,000 km", "road", tot.km / 1000f, "${fmt(minOf(tot.km, 1000f))} of 1,000 km"),
            def("km5000", "Long hauler", "Drive 5,000 km", "road", tot.km / 5000f, "${fmt(minOf(tot.km, 5000f))} of 5,000 km"),
            def("km10000", "Ten thousand", "Drive 10,000 km", "trophy", tot.km / 10000f, "${fmt(minOf(tot.km, 10000f))} of 10,000 km"),
            def("road_trip", "Road trip", "One trip of 100 km or more", "map", longest / 100f, "Longest: ${fmt(longest)} km"),
            def("marathon", "Marathon", "Two hours on the road in one trip", "timer", longestMin / 120f, "Longest: ${longestMin.toInt()} min"),
            def("electric", "Electric hero", "A trip of 20 km without using fuel", "bolt", electricBest / 20f, "Best: ${fmt(electricBest)} km"),
            def("night", "Night owl", "Drive between midnight and 4 in the morning", "moon", if (trips.any { hour(it.startMs) in 0..3 }) 1f else 0f),
            def("early", "Early bird", "Start a drive between 5 and 6 in the morning", "sun", if (trips.any { hour(it.startMs) == 5 }) 1f else 0f),
            def("weekend", "Weekend away", "50 km in one trip on a Saturday or Sunday", "beach",
                (trips.filter { dow(it.startMs) == Calendar.SATURDAY || dow(it.startMs) == Calendar.SUNDAY }.maxOfOrNull { it.km } ?: 0f) / 50f),
            def("streak7", "Every day", "Drive seven days in a row", "calendar", streak / 7f, "Best run: $streak days"),
            def("trips50", "Regular", "50 trips", "repeat", tot.trips / 50f, "${minOf(tot.trips, 50)} of 50 trips"),
            def("trips250", "Road regular", "250 trips", "repeat", tot.trips / 250f, "${minOf(tot.trips, 250)} of 250 trips"),
            def("charge1", "Plugged in", "Charge the car for the first time", "plug", if (tot.charges >= 1) 1f else 0f),
            def("charge25", "Charged up", "Charge 25 times", "battery", tot.charges / 25f, "${minOf(tot.charges, 25)} of 25 charges"),
        )
        return defs.sortedWith(compareByDescending<Achievement> { it.earnedAt != null }.thenByDescending { it.earnedAt ?: 0 }.thenByDescending { it.progress })
    }

    private fun def(id: String, title: String, text: String, icon: String, progress: Float, count: String? = null): Achievement {
        val p = progress.coerceIn(0f, 1f)
        val prefs = sp
        var at = prefs?.getLong(id, 0L)?.takeIf { it > 0 }
        if (at == null && p >= 1f && prefs != null) {
            at = System.currentTimeMillis()
            prefs.edit().putLong(id, at).apply()
            earned += Achievement(id, title, text, icon, 1f, at, count)
        }
        return Achievement(id, title, text, icon, p, at, count)
    }

    private val earned = mutableListOf<Achievement>()

    /** Works out the achievements again and announces any newly earned. */
    @Synchronized
    fun check() {
        if (sp == null) return
        earned.clear()
        all()
        earned.forEach { a -> runCatching { onEarned?.invoke(a) } }
        earned.clear()
    }
}
