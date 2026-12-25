package com.andle.platform.weather

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.andle.core.data.prefs.andleDataStore
import com.andle.core.data.prefs.readWeatherCity
import com.andle.platform.model.WeatherSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WeatherRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _weather = MutableStateFlow(WeatherFetcher.readCached(context))
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()

    fun reloadCache() {
        _weather.value = WeatherFetcher.readCached(context)
    }

    suspend fun refresh(city: String) {
        val snapshot = withContext(Dispatchers.IO) { WeatherFetcher.refreshAndStore(context, city) }
        if (snapshot != null) _weather.value = snapshot
    }

    companion object {
        const val WORK_NAME = "andle_weather_refresh"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }
    }
}

class WeatherWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val city = runCatching { readWeatherCity(applicationContext.andleDataStore) }.getOrDefault("")
        if (city.isBlank()) return Result.success()
        runCatching { WeatherFetcher.refreshAndStore(applicationContext, city) }
        return Result.success()
    }
}
