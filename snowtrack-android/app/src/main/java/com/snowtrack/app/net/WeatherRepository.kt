package com.snowtrack.app.net

import com.snowtrack.app.data.Prefs
import com.snowtrack.app.model.HourlyWeather
import com.snowtrack.app.model.WeatherData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

/** Open-Meteo integráció: hőmérséklet, szél, hóvastagság, 24 órás havazás. */
class WeatherRepository(private val prefs: Prefs) {

    suspend fun fetch(lat: Double, lon: Double, label: String): WeatherData = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,wind_speed_10m,wind_gusts_10m,weather_code" +
                "&hourly=snowfall,snow_depth,temperature_2m&forecast_hours=24" +
                "&wind_speed_unit=kmh&timezone=auto",
            lat, lon
        )
        val json = Http.get(url, 15_000)
        prefs.lastWeatherJson = json
        prefs.lastWeatherLabel = label
        parse(json, label, false)
    }

    fun cached(): WeatherData? {
        val json = prefs.lastWeatherJson ?: return null
        return try {
            parse(json, prefs.lastWeatherLabel ?: "Utoljára mentett", true)
        } catch (e: Exception) {
            null
        }
    }

    private fun parse(json: String, label: String, fromCache: Boolean): WeatherData {
        val root = JSONObject(json)
        val current = root.getJSONObject("current")
        val hourly = root.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val snowfall = hourly.getJSONArray("snowfall")
        val depth = hourly.optJSONArray("snow_depth")
        val temps = hourly.getJSONArray("temperature_2m")

        val list = ArrayList<HourlyWeather>()
        var total = 0.0
        for (i in 0 until times.length()) {
            val sf = snowfall.optDouble(i, 0.0)
            total += sf
            list.add(
                HourlyWeather(
                    timeLabel = times.optString(i).substringAfter('T'),
                    snowfallCm = sf,
                    temperatureC = temps.optDouble(i, 0.0)
                )
            )
        }
        val depthCm = (depth?.optDouble(0, 0.0) ?: 0.0) * 100.0

        return WeatherData(
            label = label,
            temperatureC = current.optDouble("temperature_2m", 0.0),
            windKmh = current.optDouble("wind_speed_10m", 0.0),
            gustKmh = current.optDouble("wind_gusts_10m", 0.0),
            weatherCode = current.optInt("weather_code", 0),
            snowDepthCm = depthCm,
            snowfall24hCm = total,
            elevationM = root.optDouble("elevation", 0.0),
            hourly = list,
            fetchedAt = System.currentTimeMillis(),
            fromCache = fromCache
        )
    }

    companion object {
        fun describe(code: Int): String = when (code) {
            0 -> "☀️ Tiszta idő"
            1, 2 -> "🌤️ Változóan felhős"
            3 -> "☁️ Borult"
            45, 48 -> "🌫️ Köd"
            51, 53, 55, 56, 57 -> "🌦️ Szitálás"
            61, 63, 65, 66, 67 -> "🌧️ Eső"
            71, 73, 75, 77 -> "🌨️ Havazás"
            80, 81, 82 -> "🌦️ Zápor"
            85, 86 -> "🌨️ Hózápor"
            95, 96, 99 -> "⛈️ Zivatar"
            else -> "🌡️ Időjárás"
        }
    }
}
