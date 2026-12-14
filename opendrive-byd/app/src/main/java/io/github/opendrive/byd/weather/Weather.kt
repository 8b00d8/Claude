package io.github.opendrive.byd.weather

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** The weather where the car is, from the internet (Open-Meteo), not from the car's own weather service. */
data class Weather(
    val tempC: Float,
    /** WMO weather code: 0 clear, 1-3 cloudy, 45-48 fog, 51-67 and 80-82 rain, 71-77 and 85-86 snow, 95-99 storm. */
    val code: Int,
    val day: Boolean,
    val highC: Float?,
    val lowC: Float?,
    val place: String?,
) {
    val words: String get() = when (code) {
        0 -> if (day) "Sunny" else "Clear"
        1, 2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..57 -> "Drizzle"
        in 61..67, in 80..82 -> "Rain"
        in 71..77, 85, 86 -> "Snow"
        in 95..99 -> "Thunderstorm"
        else -> "Weather"
    }

    companion object {
        /** Where the car is: its GPS (or network) position, else roughly from the internet connection. */
        @SuppressLint("MissingPermission")
        private fun located(c: Context): Triple<Double, Double, String?>? {
            val granted = c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                val lm = c.getSystemService(LocationManager::class.java)
                val best = runCatching {
                    lm.getProviders(true).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
                }.getOrNull()
                if (best != null) {
                    val place = runCatching {
                        @Suppress("DEPRECATION")
                        android.location.Geocoder(c, java.util.Locale.ENGLISH).getFromLocation(best.latitude, best.longitude, 1)
                            ?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
                    }.getOrNull()
                    return Triple(best.latitude, best.longitude, place)
                }
            }
            // no position yet: a rough one from the internet connection
            return runCatching {
                val j = JSONObject(get("https://get.geojs.io/v1/ip/geo.json"))
                Triple(j.getString("latitude").toDouble(), j.getString("longitude").toDouble(), j.optString("city").takeIf { it.isNotBlank() })
            }.getOrNull()
        }

        /** Today's weather where the car is, or null without internet. Call off the screen's thread. */
        fun fetch(c: Context): Weather? = runCatching {
            val (lat, lon, place) = located(c) ?: return null
            val url = "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f".format(java.util.Locale.US, lat, lon) +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
            val j = JSONObject(get(url))
            val cur = j.getJSONObject("current")
            val daily = j.optJSONObject("daily")
            Weather(
                // whole degrees, so a reading of -0.3 shows as 0°, not -0°
                tempC = Math.round(cur.getDouble("temperature_2m")).toFloat().let { if (it == -0f) 0f else it },
                code = cur.optInt("weather_code", -1),
                day = cur.optInt("is_day", 1) == 1,
                highC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() }?.let { Math.round(it).toFloat() },
                lowC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() }?.let { Math.round(it).toFloat() },
                place = place,
            )
        }.onFailure { android.util.Log.i("OpenDriveWeather", "no weather: $it") }.getOrNull()

        private fun get(url: String): String {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000; conn.readTimeout = 10_000
            conn.setRequestProperty("User-Agent", "OpenDrive")
            try {
                if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
                return conn.inputStream.bufferedReader().use { it.readText() }
            } finally { conn.disconnect() }
        }
    }
}
