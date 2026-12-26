package com.andle.platform.weather

import android.content.Context
import android.content.SharedPreferences
import com.andle.core.common.weather.WeatherProvider
import com.andle.platform.model.WeatherKind
import com.andle.platform.model.WeatherSnapshot
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Fetches a compact current-conditions forecast from the weather provider the user chose in
 * Settings. All providers work without an API key or account; results are cached locally so the
 * widget keeps working offline.
 */
object WeatherFetcher {

    private const val CACHE_PREFS = "andle_weather_cache"
    private const val KEY_SNAPSHOT = "snapshot"
    private const val USER_AGENT = "AndleOS/1.3 (https://github.com/godbuild/andle-os)"

    fun cache(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)

    fun readCached(context: Context): WeatherSnapshot? =
        runCatching { cache(context).getString(KEY_SNAPSHOT, null)?.let { decode(it) } }.getOrNull()

    fun fetch(city: String, provider: WeatherProvider = WeatherProvider.OPEN_METEO): WeatherSnapshot? {
        val trimmed = city.trim()
        if (trimmed.isEmpty()) return null
        val place = geocode(trimmed) ?: return null
        return fetchByCoordinates(place.lat, place.lon, place.name, provider)
    }

    fun fetchByCoordinates(
        lat: Double,
        lon: Double,
        placeName: String,
        provider: WeatherProvider = WeatherProvider.OPEN_METEO,
    ): WeatherSnapshot? = when (provider) {
        WeatherProvider.OPEN_METEO -> fetchOpenMeteo(lat, lon, placeName)
        WeatherProvider.MET_NO -> fetchMetNo(lat, lon, placeName)
        WeatherProvider.WTTR -> fetchWttr(placeName)
    }

    private fun fetchOpenMeteo(lat: Double, lon: Double, placeName: String): WeatherSnapshot? {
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

    private fun fetchMetNo(lat: Double, lon: Double, placeName: String): WeatherSnapshot? {
        val url = "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=$lat&lon=$lon"
        val raw = httpGet(url, mapOf("User-Agent" to USER_AGENT, "Accept" to "application/json")) ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val series = json.optJSONObject("properties")?.optJSONArray("timeseries") ?: return null
        if (series.length() == 0) return null
        val first = series.getJSONObject(0)
        val details = first.optJSONObject("data")?.optJSONObject("instant")?.optJSONObject("details") ?: return null
        val symbol = first.optJSONObject("data")?.optJSONObject("next_1_hours")
            ?.optJSONObject("summary")?.optString("symbol_code")
            ?: first.optJSONObject("data")?.optJSONObject("next_6_hours")
                ?.optJSONObject("summary")?.optString("symbol_code")
            ?: ""
        var high = Double.NaN
        var low = Double.NaN
        val count = minOf(series.length(), 24)
        for (index in 0 until count) {
            val temp = series.optJSONObject(index)
                ?.optJSONObject("data")?.optJSONObject("instant")?.optJSONObject("details")
                ?.optDouble("air_temperature", Double.NaN)
                ?: continue
            if (temp.isNaN()) continue
            high = if (high.isNaN()) temp else maxOf(high, temp)
            low = if (low.isNaN()) temp else minOf(low, temp)
        }
        return WeatherSnapshot(
            city = placeName,
            temperatureC = details.optDouble("air_temperature", Double.NaN),
            feelsLikeC = details.optDouble("air_temperature", Double.NaN),
            humidity = details.optDouble("relative_humidity", 0.0).toInt(),
            windKph = details.optDouble("wind_speed", 0.0) * 3.6,
            highC = high,
            lowC = low,
            kind = kindForSymbol(symbol),
            description = describeSymbol(symbol),
            updatedAt = System.currentTimeMillis(),
        )
    }

    private fun fetchWttr(city: String): WeatherSnapshot? {
        val url = "https://wttr.in/${URLEncoder.encode(city, "UTF-8")}?format=j1"
        val raw = httpGet(url, mapOf("User-Agent" to USER_AGENT)) ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val current = json.optJSONArray("current_condition")?.optJSONObject(0) ?: return null
        val today = json.optJSONArray("weather")?.optJSONObject(0)
        val area = json.optJSONArray("nearest_area")?.optJSONObject(0)
            ?.optJSONArray("areaName")?.optJSONObject(0)?.optString("value")
            ?.takeIf { it.isNotBlank() } ?: city
        val code = current.optString("weatherCode", "").toIntOrNull() ?: -1
        val description = current.optJSONArray("weatherDesc")?.optJSONObject(0)?.optString("value").orEmpty()
        return WeatherSnapshot(
            city = area,
            temperatureC = current.optString("temp_C").toDoubleOrNull() ?: Double.NaN,
            feelsLikeC = current.optString("FeelsLikeC").toDoubleOrNull() ?: Double.NaN,
            humidity = current.optString("humidity").toIntOrNull() ?: 0,
            windKph = current.optString("windspeedKmph").toDoubleOrNull() ?: 0.0,
            highC = today?.optString("maxtempC")?.toDoubleOrNull() ?: Double.NaN,
            lowC = today?.optString("mintempC")?.toDoubleOrNull() ?: Double.NaN,
            kind = kindForWttr(code),
            description = description.ifBlank { "Weather" },
            updatedAt = System.currentTimeMillis(),
        )
    }

    private data class Place(val lat: Double, val lon: Double, val name: String)

    /** City lookup shared by every provider (Open-Meteo geocoding, no account needed). */
    private fun geocode(city: String): Place? {
        val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(city, "UTF-8") + "&count=1&language=en&format=json"
        val geoRaw = httpGet(geoUrl) ?: return null
        val geocoding = runCatching { JSONObject(geoRaw) }.getOrNull() ?: return null
        val results = geocoding.optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val place = results.getJSONObject(0)
        return Place(
            lat = place.getDouble("latitude"),
            lon = place.getDouble("longitude"),
            name = place.optString("name", city),
        )
    }

    fun store(context: Context, snapshot: WeatherSnapshot) {
        cache(context).edit().putString(KEY_SNAPSHOT, encode(snapshot)).apply()
    }

    fun refreshAndStore(
        context: Context,
        city: String,
        provider: WeatherProvider = WeatherProvider.OPEN_METEO,
    ): WeatherSnapshot? {
        val snapshot = fetch(city, provider) ?: return null
        store(context, snapshot)
        return snapshot
    }

    private fun httpGet(url: String, headers: Map<String, String> = emptyMap()): String? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
            setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    // ------------------------------------------------------------------ Open-Meteo WMO codes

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

    // ------------------------------------------------------------------ met.no symbol codes

    private fun kindForSymbol(symbol: String): WeatherKind {
        val s = symbol.lowercase()
        return when {
            s.contains("thunder") -> WeatherKind.STORM
            s.contains("sleet") || s.contains("snow") -> WeatherKind.SNOW
            s.contains("rain") || s.contains("shower") -> WeatherKind.RAIN
            s.contains("fog") -> WeatherKind.FOG
            s.contains("partly") -> WeatherKind.PARTLY_CLOUDY
            s.contains("cloud") -> WeatherKind.CLOUDY
            s.contains("clear") || s.contains("fair") -> WeatherKind.CLEAR
            else -> WeatherKind.UNKNOWN
        }
    }

    private fun describeSymbol(symbol: String): String {
        val s = symbol.lowercase().substringBefore('_')
        return when {
            s.contains("thunder") -> "Thunderstorm"
            s.contains("sleet") -> "Sleet"
            s.contains("snow") -> "Snow"
            s.contains("heavyrain") -> "Heavy rain"
            s.contains("lightrain") -> "Light rain"
            s.contains("rainshowers") -> "Rain showers"
            s.contains("rain") -> "Rain"
            s.contains("fog") -> "Fog"
            s.contains("partlycloudy") -> "Partly cloudy"
            s.contains("cloudy") -> "Cloudy"
            s.contains("fair") -> "Fair"
            s.contains("clearsky") -> "Clear sky"
            else -> "Weather"
        }
    }

    // ------------------------------------------------------------------ wttr.in weather codes

    private fun kindForWttr(code: Int): WeatherKind = when (code) {
        113 -> WeatherKind.CLEAR
        116 -> WeatherKind.PARTLY_CLOUDY
        119, 122 -> WeatherKind.CLOUDY
        143, 248, 260 -> WeatherKind.FOG
        200, 386, 389, 392, 395 -> WeatherKind.STORM
        179, 227, 230, 317, 320, 323, 326, 329, 332, 335, 338, 368, 371 -> WeatherKind.SNOW
        176, 263, 266, 281, 284, 293, 296, 299, 302, 305, 308, 311, 314, 353, 356, 359, 362, 365, 374, 377 -> WeatherKind.RAIN
        else -> WeatherKind.UNKNOWN
    }

    // ------------------------------------------------------------------ cache encoding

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
