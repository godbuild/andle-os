package com.andle.launcher

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.andle.platform.weather.WeatherRepository
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AndleApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        WeatherRepository.schedule(this)
        createHelperChannel()
    }

    /** Channel used by the periodic weather refresh when WorkManager runs foreground work. */
    private fun createHelperChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            WEATHER_CHANNEL_ID,
            "Weather updates",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Quiet channel reserved for weather refresh notifications"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val WEATHER_CHANNEL_ID = "andle_weather"
    }
}
