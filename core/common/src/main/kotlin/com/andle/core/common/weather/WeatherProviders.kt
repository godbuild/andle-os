package com.andle.core.common.weather

/**
 * Weather providers Andle can use. None of them is hard-coded as the only option: the user picks
 * one in Settings → Widgets → Weather, and the fetcher talks to the selected provider's public
 * forecast API (all three work without an account or an API key).
 */
enum class WeatherProvider(val key: String, val label: String, val description: String) {
    OPEN_METEO("OPEN_METEO", "Open-Meteo", "No account needed. Current conditions and daily high/low."),
    MET_NO("MET_NO", "MET Norway", "The Norwegian Meteorological Institute's public forecast API."),
    WTTR("WTTR", "wttr.in", "Community weather service with worldwide city coverage.");

    companion object {
        fun fromKey(key: String): WeatherProvider = entries.firstOrNull { it.key == key } ?: OPEN_METEO

        val selectable: List<WeatherProvider> = entries.toList()
    }
}
