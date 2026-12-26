package com.andle.platform.di

import android.content.Context
import com.andle.platform.weather.WeatherRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PlatformModule {

    @Provides
    @Singleton
    fun provideWeatherRepository(
        @ApplicationContext context: Context,
        preferencesRepository: com.andle.core.data.prefs.AndlePreferencesRepository,
    ): WeatherRepository = WeatherRepository(context, preferencesRepository)
}
