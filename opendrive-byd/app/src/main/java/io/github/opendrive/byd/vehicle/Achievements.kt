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
    val group: String = "",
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

    /** The groups the achievements are shown in. */
    val GROUPS = listOf("Distance", "Trips", "Long drives", "Electric", "Charging", "Habits", "Time of day", "Special days", "Car")

    /** Every achievement, in its group order. */
    @Synchronized
    fun all(): List<Achievement> {
        val trips = TripTracker.history()
        val tot = TripTracker.totals()
        val cal = Calendar.getInstance()
        fun hour(ms: Long) = cal.apply { timeInMillis = ms }.get(Calendar.HOUR_OF_DAY)
        fun dow(ms: Long) = cal.apply { timeInMillis = ms }.get(Calendar.DAY_OF_WEEK)
        fun md(ms: Long) = cal.apply { timeInMillis = ms }.let { (it.get(Calendar.MONTH) + 1) * 100 + it.get(Calendar.DAY_OF_MONTH) }
        fun dayIndex(ms: Long) = (ms + java.util.TimeZone.getDefault().getOffset(ms)) / 86_400_000L
        val weekend = { t: Trip -> dow(t.startMs) == Calendar.SATURDAY || dow(t.startMs) == Calendar.SUNDAY }
        val longest = trips.maxOfOrNull { it.km } ?: 0f
        val longestMin = trips.maxOfOrNull { it.movingMs / 60_000f } ?: 0f
        val electric = trips.filter { (it.fuelUsed ?: 1f) <= 0.01f && (it.batteryUsed ?: 0f) > 0f }
        val electricBest = electric.maxOfOrNull { it.km } ?: 0f
        val electricKm = electric.sumOf { it.km.toDouble() }.toFloat()
        val perDay = trips.groupBy { dayIndex(it.startMs) }.mapValues { (_, l) -> l.sumOf { it.km.toDouble() }.toFloat() }
        val bestDay = perDay.values.maxOrNull() ?: 0f
        val perWeek = trips.groupBy { dayIndex(it.startMs) / 7 }.mapValues { (_, l) -> l.sumOf { it.km.toDouble() }.toFloat() }
        val bestWeek = perWeek.values.maxOrNull() ?: 0f
        val bestMonth = trips.groupBy { cal.apply { timeInMillis = it.startMs }.let { c -> c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH) } }
            .values.maxOfOrNull { l -> l.sumOf { it.km.toDouble() }.toFloat() } ?: 0f
        val days = perDay.keys.toSortedSet()
        var streak = 0; var run = 0; var prev = Long.MIN_VALUE
        for (d in days) { run = if (d == prev + 1) run + 1 else 1; streak = maxOf(streak, run); prev = d }
        val weekends = trips.filter(weekend).map { dayIndex(it.startMs) / 7 }.toSet().size
        val hours = tot.movingMs / 3_600_000f
        val cruiser = trips.count { it.km >= 30f && it.avgKmh >= 80f }
        val city = trips.count { it.km >= 3f && it.avgKmh in 1f..30f }
        val out = mutableListOf<Achievement>()
        fun add(group: String, id: String, title: String, text: String, icon: String, progress: Float, count: String? = null) {
            out += def(id, title, text, icon, progress, count, group)
        }
        fun n(x: Float) = fmt(x)

        // Distance
        listOf(100 to "100 km club", 250 to "Getting going", 500 to "Half a thousand", 1000 to "Thousand", 2500 to "Long way",
            5000 to "Long hauler", 10000 to "Ten thousand", 25000 to "Globetrotter", 50000 to "Road legend", 100000 to "Hundred thousand")
            .forEach { (km, t) -> add("Distance", "km$km", t, "Drive ${fmt(km.toFloat())} km with OpenDrive", if (km >= 10000) "trophy" else "road", tot.km / km, "${n(minOf(tot.km, km.toFloat()))} of ${fmt(km.toFloat())} km") }
        // Trips
        add("Trips", "first", "First drive", "Drive your first trip with OpenDrive", "flag", if (tot.trips >= 1) 1f else 0f)
        listOf(10 to "Ten trips", 25 to "Out and about", 50 to "Regular", 100 to "Hundred trips", 250 to "Road regular", 500 to "Five hundred", 1000 to "Thousand trips")
            .forEach { (k, t) -> add("Trips", "trips$k", t, "$k trips", "repeat", tot.trips / k.toFloat(), "${minOf(tot.trips, k)} of $k trips") }
        // Long drives
        listOf(50 to "Day out", 100 to "Road trip", 200 to "Big trip", 300 to "Long haul", 500 to "Epic journey")
            .forEach { (km, t) -> add("Long drives", if (km == 100) "road_trip" else "trip$km", t, "One trip of $km km or more", "map", longest / km, "Longest: ${n(longest)} km") }
        listOf(60 to "Hour on the road", 120 to "Marathon", 180 to "Endurance", 240 to "Iron driver")
            .forEach { (m, t) -> add("Long drives", if (m == 120) "marathon" else "time$m", t, "${m / 60} hour${if (m > 60) "s" else ""} on the road in one trip", "timer", longestMin / m, "Longest: ${longestMin.toInt()} min") }
        listOf(150 to "Big day", 300 to "Huge day", 500 to "Five hundred day").forEach { (km, t) -> add("Long drives", "day$km", t, "$km km in one day", "calendar", bestDay / km, "Best day: ${n(bestDay)} km") }
        add("Long drives", "week300", "Busy week", "300 km in one week", "calendar", bestWeek / 300f, "Best week: ${n(bestWeek)} km")
        add("Long drives", "month1000", "Busy month", "1,000 km in one month", "calendar", bestMonth / 1000f, "Best month: ${n(bestMonth)} km")
        // Electric
        listOf(10 to "Silent start", 20 to "Electric hero", 40 to "Electric explorer", 60 to "Electric master")
            .forEach { (km, t) -> add("Electric", if (km == 20) "electric" else "ev$km", t, "A trip of $km km without using fuel", "bolt", electricBest / km, "Best: ${n(electricBest)} km") }
        listOf(10 to "Electric habit", 50 to "Electric life").forEach { (k, t) -> add("Electric", "evtrips$k", t, "$k trips without using fuel", "bolt", electric.size / k.toFloat(), "${minOf(electric.size, k)} of $k") }
        listOf(500 to "Five hundred electric", 2000 to "Electric thousands").forEach { (km, t) -> add("Electric", "evkm$km", t, "${fmt(km.toFloat())} km driven on electricity alone", "leaf", electricKm / km, "${n(minOf(electricKm, km.toFloat()))} of ${fmt(km.toFloat())} km") }
        // Charging
        add("Charging", "charge1", "Plugged in", "Charge the car for the first time", "plug", if (tot.charges >= 1) 1f else 0f)
        listOf(5 to "Charging habit", 10 to "Ten charges", 25 to "Charged up", 50 to "Fifty charges", 100 to "Hundred charges", 250 to "Power user")
            .forEach { (k, t) -> add("Charging", if (k == 25) "charge25" else "charge$k", t, "Charge $k times", "battery", tot.charges / k.toFloat(), "${minOf(tot.charges, k)} of $k charges") }
        // Habits
        listOf(3 to "Three in a row", 7 to "Every day", 14 to "Two weeks straight", 30 to "Month of driving")
            .forEach { (d, t) -> add("Habits", if (d == 7) "streak7" else "streak$d", t, "Drive $d days in a row", "calendar", streak / d.toFloat(), "Best run: $streak days") }
        listOf(10 to "Ten days", 50 to "Fifty days", 100 to "Hundred days", 365 to "A year of driving")
            .forEach { (d, t) -> add("Habits", "days$d", t, "Drive on $d different days", "calendar", days.size / d.toFloat(), "${minOf(days.size, d)} of $d days") }
        listOf(10 to "Hours behind the wheel", 50 to "Fifty hours", 100 to "Hundred hours", 500 to "Five hundred hours")
            .forEach { (h, t) -> add("Habits", "hours$h", t, "$h hours of driving", "timer", hours / h, "${hours.toInt()} of $h h") }
        add("Habits", "weekend", "Weekend away", "50 km in one trip on a Saturday or Sunday", "beach", (trips.filter(weekend).maxOfOrNull { it.km } ?: 0f) / 50f)
        add("Habits", "weekends10", "Weekend warrior", "Drive on 10 different weekends", "beach", weekends / 10f, "$weekends of 10 weekends")
        add("Habits", "cruiser", "Highway cruiser", "5 trips of 30 km or more at an average of 80 km/h", "speed", cruiser / 5f, "$cruiser of 5")
        add("Habits", "city", "City explorer", "20 city trips at an average under 30 km/h", "city", city / 20f, "$city of 20")
        // Time of day
        add("Time of day", "night", "Night owl", "Drive between midnight and 4 in the morning", "moon", if (trips.any { hour(it.startMs) in 0..3 }) 1f else 0f)
        add("Time of day", "early", "Early bird", "Start a drive between 5 and 6 in the morning", "sun", if (trips.any { hour(it.startMs) == 5 }) 1f else 0f)
        add("Time of day", "sunrise", "Sunrise drive", "Start a drive between 6 and 7 in the morning", "sun", if (trips.any { hour(it.startMs) == 6 }) 1f else 0f)
        add("Time of day", "lunch", "Lunch run", "Start a drive between 12 and 1", "food", if (trips.any { hour(it.startMs) == 12 }) 1f else 0f)
        add("Time of day", "evening", "Evening cruise", "Start a drive between 8 and 10 in the evening", "moon", if (trips.any { hour(it.startMs) in 20..21 }) 1f else 0f)
        val rush = trips.count { hour(it.startMs) in 7..8 || hour(it.startMs) in 17..18 }
        add("Time of day", "rush", "Rush hour pro", "20 trips at rush hour", "city", rush / 20f, "$rush of 20")
        val nights = trips.count { hour(it.startMs) >= 22 || hour(it.startMs) < 5 }
        add("Time of day", "nights", "Night rider", "10 trips at night", "moon", nights / 10f, "$nights of 10")
        // Special days
        add("Special days", "newyear", "New year, new road", "Drive on the 1st of January", "star", if (trips.any { md(it.startMs) == 101 }) 1f else 0f)
        add("Special days", "valentine", "Date night", "Drive on the 14th of February", "heart", if (trips.any { md(it.startMs) == 214 }) 1f else 0f)
        add("Special days", "summer", "Midsummer", "Drive on the longest day, the 21st of June", "sun", if (trips.any { md(it.startMs) == 621 }) 1f else 0f)
        add("Special days", "halloween", "Spooky drive", "Drive on the 31st of October", "moon", if (trips.any { md(it.startMs) == 1031 }) 1f else 0f)
        add("Special days", "winter", "Winter holiday", "Drive on the 25th of December", "gift", if (trips.any { md(it.startMs) == 1225 }) 1f else 0f)
        add("Special days", "nye", "Last drive of the year", "Drive on the 31st of December", "star", if (trips.any { md(it.startMs) == 1231 }) 1f else 0f)
        // Car (the car's own odometer)
        listOf(10000, 25000, 50000, 100000, 200000).forEach { km ->
            add("Car", "odo$km", "${fmt(km.toFloat())} on the clock", "The car's odometer passes ${fmt(km.toFloat())} km", "car", tot.odometer / km.toFloat(),
                if (tot.odometer > 0) "Now ${fmt(tot.odometer.toFloat())} km" else "Waiting for the car's odometer")
        }
        return out
    }

    private fun def(id: String, title: String, text: String, icon: String, progress: Float, count: String?, group: String): Achievement {
        val p = progress.coerceIn(0f, 1f)
        val prefs = sp
        var at = prefs?.getLong(id, 0L)?.takeIf { it > 0 }
        if (at == null && p >= 1f && prefs != null) {
            at = System.currentTimeMillis()
            prefs.edit().putLong(id, at).apply()
            earned += Achievement(id, title, text, icon, 1f, at, count, group)
        }
        return Achievement(id, title, text, icon, p, at, count, group)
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
