package com.andle.platform.weather

import android.content.Context
import android.content.SharedPreferences
import com.andle.platform.model.WeatherKind
import com.andle.platform.model.WeatherSnapshot
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Fetches a compact current-conditions forecast from Open-Meteo (no API key, no account).
 * Results are cached locally so the widget keeps working offline.
 */
object WeatherFetcher {

    private const val CACHE_PREFS = "andle_weather_cache"
    private const val KEY_SNAPSHOT = "snapshot"

    fun cache(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)

    fun readCached(context: Context): WeatherSnapshot? =
        runCatching { cache(context).getString(KEY_SNAPSHOT, null)?.let { decode(it) } }.getOrNull()

    fun fetch(city: String): WeatherSnapshot? {
        val trimmed = city.trim()
        if (trimmed.isEmpty()) return null
        val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(trimmed, "UTF-8") + "&count=1&language=en&format=json"
        val geoRaw = httpGet(geoUrl) ?: return null
        val geocoding = runCatching { JSONObject(geoRaw) }.getOrNull() ?: return null
        val results = geocoding.optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val place = results.getJSONObject(0)
        val lat = place.getDouble("latitude")
        val lon = place.getDouble("longitude")
        val placeName = place.optString("name", trimmed)

        val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        val raw = httpGet(forecastUrl) ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val current = json.optJSONObject("current") ?: return null
        val daily = json.optJSONObject("daily")
        val code = current.optInt("weather_code", -1)
        return WeatherSnapshot(
            city = placeName,
            temperatureC = current.optDouble("temperature_2m", Double.NaN),
            feelsLikeC = current.optDouble("apparent_temperature", Double.NaN),
            humidity = current.optInt("relative_humidity_2m", 0),
            windKph = current.optDouble("wind_speed_10m", 0.0),
            highC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, Double.NaN) ?: Double.NaN,
            lowC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, Double.NaN) ?: Double.NaN,
            kind = kindFor(code),
            description = describe(code),
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun store(context: Context, snapshot: WeatherSnapshot) {
        cache(context).edit().putString(KEY_SNAPSHOT, encode(snapshot)).apply()
    }

    fun refreshAndStore(context: Context, city: String): WeatherSnapshot? {
        val snapshot = fetch(city) ?: return null
        store(context, snapshot)
        return snapshot
    }

    private fun httpGet(url: String): String? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
        }
        try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    fun kindFor(code: Int): WeatherKind = when (code) {
        0 -> WeatherKind.CLEAR
        1, 2 -> WeatherKind.PARTLY_CLOUDY
        3 -> WeatherKind.CLOUDY
        45, 48 -> WeatherKind.FOG
        in 51..67, in 80..82 -> WeatherKind.RAIN
        in 71..77, 85, 86 -> WeatherKind.SNOW
        in 95..99 -> WeatherKind.STORM
        else -> WeatherKind.UNKNOWN
    }

    fun describe(code: Int): String = when (kindFor(code)) {
        WeatherKind.CLEAR -> "Clear sky"
        WeatherKind.PARTLY_CLOUDY -> "Partly cloudy"
        WeatherKind.CLOUDY -> "Overcast"
        WeatherKind.FOG -> "Fog"
        WeatherKind.RAIN -> "Rain"
        WeatherKind.SNOW -> "Snow"
        WeatherKind.STORM -> "Thunderstorm"
        WeatherKind.UNKNOWN -> "Weather"
    }

    private fun encode(s: WeatherSnapshot): String = JSONObject().apply {
        put("city", s.city)
        put("temperatureC", s.temperatureC)
        put("feelsLikeC", s.feelsLikeC)
        put("humidity", s.humidity)
        put("windKph", s.windKph)
        put("highC", s.highC)
        put("lowC", s.lowC)
        put("kind", s.kind.name)
        put("description", s.description)
        put("updatedAt", s.updatedAt)
    }.toString()

    private fun decode(raw: String): WeatherSnapshot = JSONObject(raw).let { json ->
        WeatherSnapshot(
            city = json.optString("city"),
            temperatureC = json.optDouble("temperatureC", Double.NaN),
            feelsLikeC = json.optDouble("feelsLikeC", Double.NaN),
            humidity = json.optInt("humidity"),
            windKph = json.optDouble("windKph"),
            highC = json.optDouble("highC", Double.NaN),
            lowC = json.optDouble("lowC", Double.NaN),
            kind = runCatching { WeatherKind.valueOf(json.optString("kind", "UNKNOWN")) }.getOrDefault(WeatherKind.UNKNOWN),
            description = json.optString("description"),
            updatedAt = json.optLong("updatedAt"),
        )
    }
}
