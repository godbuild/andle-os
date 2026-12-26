package com.andle.core.common.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val BACKUP_SCHEMA_VERSION = 1

/**
 * Portable configuration backup. It intentionally excludes notification contents,
 * application usage history and any personal data that is not required to rebuild the launcher.
 */
@Serializable
data class AndleBackup(
    val schema: Int = BACKUP_SCHEMA_VERSION,
    val appVersion: String = "",
    val exportedAt: Long = 0L,
    val preferences: BackupPreferences = BackupPreferences(),
    val pages: List<BackupPage> = emptyList(),
    val items: List<BackupItem> = emptyList(),
    val folders: List<BackupFolder> = emptyList(),
    val dock: List<BackupDockShortcut> = emptyList(),
    val themes: List<BackupTheme> = emptyList(),
    val categoryCorrections: List<BackupCategoryCorrection> = emptyList(),
)

@Serializable
data class BackupPreferences(
    val themeMode: String = "SYSTEM",
    val accentId: String = "andle",
    val fontId: String = "system",
    val wallpaperColors: Boolean = false,
    val transparency: Int = 70,
    val iconSizeDp: Int = 56,
    val gridColumns: Int = 4,
    val gridRows: Int = 0,
    val horizontalSpacing: Int = 6,
    val verticalSpacing: Int = 10,
    val showIconLabels: Boolean = true,
    val folderStyle: String = "GLASS",
    val dockShowLabels: Boolean = false,
    val iconPackPackage: String = "",
    val batteryPercentage: Boolean = true,
    val clockStyle: String = "STACKED",
    val showStatusBar: Boolean = true,
    val navigationMode: String = "GESTURES",
    val suggestionsEnabled: Boolean = true,
    val recentAppsEnabled: Boolean = true,
    val recentsMaxCount: Int = 12,
    val showSuggestionsRow: Boolean = true,
    val showSmartStack: Boolean = true,
    val smartStackRotation: String = "MINUTES_30",
    val smartStackShowClock: Boolean = true,
    val smartStackShowWeather: Boolean = true,
    val smartStackShowCalendar: Boolean = true,
    val smartStackShowBattery: Boolean = true,
    val smartStackStyle: String = "GLASS",
    val smartStackOrder: String = "clock,weather,calendar,battery",
    val notificationGrouping: Boolean = true,
    val notificationHistory: Boolean = true,
    val quickSettingsOrder: String = "",
    val sideDockEnabled: Boolean = false,
    val sideDockSide: String = "RIGHT",
    val sideDockOpacity: Int = 88,
    val sideDockWidthDp: Int = 64,
    val sideDockHandleVisible: Boolean = true,
    val sideDockHandleHeightDp: Int = 56,
    val sideDockHandleWidthDp: Int = 8,
    val sideDockEdgeSensitivity: Int = 24,
    val sideDockAutoHide: Boolean = true,
    val sideDockShortcuts: String = "",
    val showRecentsRowInLibrary: Boolean = true,
    val showSuggestionsInLibrary: Boolean = true,
    val weatherCity: String = "",
    val weatherEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
    val searchMatchesPackages: Boolean = true,
    val dynamicPortEnabled: Boolean = true,
    val dynamicPortNotificationPeek: Boolean = true,
)

@Serializable
data class BackupPage(val pageIndex: Int)

@Serializable
data class BackupItem(
    val pageIndex: Int,
    val type: String,
    val refId: String? = null,
    val position: Int,
    val colSpan: Int = 2,
    val rowSpan: Int = 1,
)

@Serializable
data class BackupFolder(
    val name: String,
    val style: String = "GLASS",
    val appKeys: List<String> = emptyList(),
)

@Serializable
data class BackupDockShortcut(val position: Int, val appKey: String)

@Serializable
data class BackupTheme(
    val name: String,
    val paletteId: String,
    val themeMode: String,
    val fontId: String,
    val transparency: Int,
    val createdAt: Long,
)

@Serializable
data class BackupCategoryCorrection(val packageName: String, val category: String)

object BackupJson {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(backup: AndleBackup): String = json.encodeToString(AndleBackup.serializer(), backup)

    fun decode(raw: String): Result<AndleBackup> = runCatching {
        val backup = json.decodeFromString(AndleBackup.serializer(), raw)
        require(backup.schema in 1..BACKUP_SCHEMA_VERSION) { "Unsupported backup schema ${backup.schema}" }
        backup
    }
}
