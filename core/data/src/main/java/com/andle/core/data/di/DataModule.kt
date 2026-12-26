package com.andle.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.andle.core.data.db.AndleDatabase
import com.andle.core.data.db.AndleMigrations
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.prefs.andleDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideAndleDatabase(@ApplicationContext context: Context): AndleDatabase =
        Room.databaseBuilder(context, AndleDatabase::class.java, "andle.db")
            .addMigrations(*AndleMigrations.ALL)
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()

    @Provides
    fun provideHomeDao(db: AndleDatabase): com.andle.core.data.db.HomeDao = db.homeDao()

    @Provides
    fun provideFolderDao(db: AndleDatabase): com.andle.core.data.db.FolderDao = db.folderDao()

    @Provides
    fun provideDockDao(db: AndleDatabase): com.andle.core.data.db.DockDao = db.dockDao()

    @Provides
    fun provideThemeDao(db: AndleDatabase): com.andle.core.data.db.ThemeDao = db.themeDao()

    @Provides
    fun provideWidgetDao(db: AndleDatabase): com.andle.core.data.db.WidgetDao = db.widgetDao()

    @Provides
    fun provideCategoryDao(db: AndleDatabase): com.andle.core.data.db.CategoryDao = db.categoryDao()

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.andleDataStore

    @Provides
    @Singleton
    fun providePreferencesRepository(dataStore: DataStore<Preferences>): AndlePreferencesRepository =
        AndlePreferencesRepository(dataStore)
}
