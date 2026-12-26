package com.andle.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HomePageEntity::class,
        HomeItemEntity::class,
        FolderEntity::class,
        FolderAppEntity::class,
        DockShortcutEntity::class,
        SavedThemeEntity::class,
        WidgetConfigurationEntity::class,
        ApplicationCategoryEntity::class,
        UserCategoryCorrectionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AndleDatabase : RoomDatabase() {
    abstract fun homeDao(): HomeDao
    abstract fun folderDao(): FolderDao
    abstract fun dockDao(): DockDao
    abstract fun themeDao(): ThemeDao
    abstract fun widgetDao(): WidgetDao
    abstract fun categoryDao(): CategoryDao
}

object AndleMigrations {
    /** v1 to v2: saved themes gained an accent hex column. Existing rows get an empty accent. */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE saved_themes ADD COLUMN accentHex TEXT NOT NULL DEFAULT ''")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
