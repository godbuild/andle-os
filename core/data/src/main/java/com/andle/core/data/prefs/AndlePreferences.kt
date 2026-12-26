package com.andle.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.andle.core.common.backup.BackupPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.andleDataStore: DataStore<Preferences> by preferencesDataStore(name = "andle_preferences")

/** Encodes hidden app keys (one per line; app keys never contain a newline). */
fun encodeAppKeyList(keys: Collection<String>): String =
    keys.filter { it.isNotBlank() }.distinct().joinToString("\n")

fun decodeAppKeyList(raw: String): Set<String> =
    raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

/** Encodes Smart Stack app widget ids (comma-separated). */
fun encodeWidgetIdList(ids: Collection<Int>): String = ids.distinct().joinToString(",")

fun decodeWidgetIdList(raw: String): List<Int> =
    raw.split(',').mapNotNull { it.trim().toIntOrNull() }.distinct()

data class AndlePreferences(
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
    /** App widget ids hosted inside the Smart Stack (comma-separated). */
    val smartStackWidgets: String = "",
    /** App keys the user chose to hide from Home, Categories, search and suggestions. */
    val hiddenApps: String = "",
    /** One-time flag: the v1.2.2 main-page icon grid has been restored on an upgrade. */
    val mainPageRestored: Boolean = false,
    val notificationGrouping: Boolean = true,
    val notificationHistory: Boolean = true,
    val quickSettingsOrder: String = "wifi,bluetooth,airplane,rotation,brightness,battery,sound,mobile,settings",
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
    val setupStep: Int = 0,
    val setupCompleted: Boolean = false,
    val firstLaunchDone: Boolean = false,
    val reduceMotion: Boolean = false,
    val searchMatchesPackages: Boolean = true,
    val dynamicPortEnabled: Boolean = true,
    val dynamicPortNotificationPeek: Boolean = true,
    val wallpaperId: String = "system",
    val wallpaperDepthEffect: Boolean = false,
    val weatherProvider: String = "OPEN_METEO",
)

private object PrefKeys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT_ID = stringPreferencesKey("accent_id")
    val FONT_ID = stringPreferencesKey("font_id")
    val WALLPAPER_COLORS = booleanPreferencesKey("wallpaper_colors")
    val TRANSPARENCY = intPreferencesKey("transparency")
    val ICON_SIZE = intPreferencesKey("icon_size_dp")
    val GRID_COLUMNS = intPreferencesKey("grid_columns")
    val GRID_ROWS = intPreferencesKey("grid_rows")
    val H_SPACING = intPreferencesKey("horizontal_spacing")
    val V_SPACING = intPreferencesKey("vertical_spacing")
    val SHOW_ICON_LABELS = booleanPreferencesKey("show_icon_labels")
    val FOLDER_STYLE = stringPreferencesKey("folder_style")
    val DOCK_SHOW_LABELS = booleanPreferencesKey("dock_show_labels")
    val ICON_PACK = stringPreferencesKey("icon_pack_package")
    val BATTERY_PERCENTAGE = booleanPreferencesKey("battery_percentage")
    val CLOCK_STYLE = stringPreferencesKey("clock_style")
    val SHOW_STATUS_BAR = booleanPreferencesKey("show_status_bar")
    val NAVIGATION_MODE = stringPreferencesKey("navigation_mode")
    val SUGGESTIONS_ENABLED = booleanPreferencesKey("suggestions_enabled")
    val RECENT_APPS_ENABLED = booleanPreferencesKey("recent_apps_enabled")
    val RECENTS_MAX_COUNT = intPreferencesKey("recents_max_count")
    val SHOW_SUGGESTIONS_ROW = booleanPreferencesKey("show_suggestions_row")
    val SHOW_SMART_STACK = booleanPreferencesKey("show_smart_stack")
    val SMART_STACK_ROTATION = stringPreferencesKey("smart_stack_rotation")
    val SMART_STACK_CLOCK = booleanPreferencesKey("smart_stack_show_clock")
    val SMART_STACK_WEATHER = booleanPreferencesKey("smart_stack_show_weather")
    val SMART_STACK_CALENDAR = booleanPreferencesKey("smart_stack_show_calendar")
    val SMART_STACK_BATTERY = booleanPreferencesKey("smart_stack_show_battery")
    val SMART_STACK_STYLE = stringPreferencesKey("smart_stack_style")
    val SMART_STACK_ORDER = stringPreferencesKey("smart_stack_order")
    val SMART_STACK_WIDGETS = stringPreferencesKey("smart_stack_widgets")
    val HIDDEN_APPS = stringPreferencesKey("hidden_apps")
    val MAIN_PAGE_RESTORED = booleanPreferencesKey("main_page_restored")
    val NOTIFICATION_GROUPING = booleanPreferencesKey("notification_grouping")
    val NOTIFICATION_HISTORY = booleanPreferencesKey("notification_history")
    val QUICK_SETTINGS_ORDER = stringPreferencesKey("quick_settings_order")
    val SIDE_DOCK_ENABLED = booleanPreferencesKey("side_dock_enabled")
    val SIDE_DOCK_SIDE = stringPreferencesKey("side_dock_side")
    val SIDE_DOCK_OPACITY = intPreferencesKey("side_dock_opacity")
    val SIDE_DOCK_WIDTH = intPreferencesKey("side_dock_width_dp")
    val SIDE_DOCK_HANDLE_VISIBLE = booleanPreferencesKey("side_dock_handle_visible")
    val SIDE_DOCK_HANDLE_HEIGHT = intPreferencesKey("side_dock_handle_height_dp")
    val SIDE_DOCK_HANDLE_WIDTH = intPreferencesKey("side_dock_handle_width_dp")
    val SIDE_DOCK_EDGE_SENSITIVITY = intPreferencesKey("side_dock_edge_sensitivity")
    val SIDE_DOCK_AUTO_HIDE = booleanPreferencesKey("side_dock_auto_hide")
    val SIDE_DOCK_SHORTCUTS = stringPreferencesKey("side_dock_shortcuts")
    val SHOW_RECENTS_ROW_IN_LIBRARY = booleanPreferencesKey("show_recents_row_in_library")
    val SHOW_SUGGESTIONS_IN_LIBRARY = booleanPreferencesKey("show_suggestions_in_library")
    val WEATHER_CITY = stringPreferencesKey("weather_city")
    val WEATHER_ENABLED = booleanPreferencesKey("weather_enabled")
    val SETUP_STEP = intPreferencesKey("setup_step")
    val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
    val FIRST_LAUNCH_DONE = booleanPreferencesKey("first_launch_done")
    val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    val SEARCH_PACKAGES = booleanPreferencesKey("search_matches_packages")
    val DYNAMIC_PORT_ENABLED = booleanPreferencesKey("dynamic_port_enabled")
    val DYNAMIC_PORT_NOTIFICATION_PEEK = booleanPreferencesKey("dynamic_port_notification_peek")
    val WALLPAPER_ID = stringPreferencesKey("wallpaper_id")
    val WALLPAPER_DEPTH = booleanPreferencesKey("wallpaper_depth_effect")
    val WEATHER_PROVIDER = stringPreferencesKey("weather_provider")
}

private fun Preferences.toModel() = AndlePreferences(
    themeMode = this[PrefKeys.THEME_MODE] ?: "SYSTEM",
    accentId = this[PrefKeys.ACCENT_ID] ?: "andle",
    fontId = this[PrefKeys.FONT_ID] ?: "system",
    wallpaperColors = this[PrefKeys.WALLPAPER_COLORS] ?: false,
    transparency = this[PrefKeys.TRANSPARENCY] ?: 70,
    iconSizeDp = this[PrefKeys.ICON_SIZE] ?: 56,
    gridColumns = this[PrefKeys.GRID_COLUMNS] ?: 4,
    gridRows = this[PrefKeys.GRID_ROWS] ?: 0,
    horizontalSpacing = this[PrefKeys.H_SPACING] ?: 6,
    verticalSpacing = this[PrefKeys.V_SPACING] ?: 10,
    showIconLabels = this[PrefKeys.SHOW_ICON_LABELS] ?: true,
    folderStyle = this[PrefKeys.FOLDER_STYLE] ?: "GLASS",
    dockShowLabels = this[PrefKeys.DOCK_SHOW_LABELS] ?: false,
    iconPackPackage = this[PrefKeys.ICON_PACK] ?: "",
    batteryPercentage = this[PrefKeys.BATTERY_PERCENTAGE] ?: true,
    clockStyle = this[PrefKeys.CLOCK_STYLE] ?: "STACKED",
    showStatusBar = this[PrefKeys.SHOW_STATUS_BAR] ?: true,
    navigationMode = this[PrefKeys.NAVIGATION_MODE] ?: "GESTURES",
    suggestionsEnabled = this[PrefKeys.SUGGESTIONS_ENABLED] ?: true,
    recentAppsEnabled = this[PrefKeys.RECENT_APPS_ENABLED] ?: true,
    recentsMaxCount = this[PrefKeys.RECENTS_MAX_COUNT] ?: 12,
    showSuggestionsRow = this[PrefKeys.SHOW_SUGGESTIONS_ROW] ?: true,
    showSmartStack = this[PrefKeys.SHOW_SMART_STACK] ?: true,
    smartStackRotation = this[PrefKeys.SMART_STACK_ROTATION] ?: "MINUTES_30",
    smartStackShowClock = this[PrefKeys.SMART_STACK_CLOCK] ?: true,
    smartStackShowWeather = this[PrefKeys.SMART_STACK_WEATHER] ?: true,
    smartStackShowCalendar = this[PrefKeys.SMART_STACK_CALENDAR] ?: true,
    smartStackShowBattery = this[PrefKeys.SMART_STACK_BATTERY] ?: true,
    smartStackStyle = this[PrefKeys.SMART_STACK_STYLE] ?: "GLASS",
    smartStackOrder = this[PrefKeys.SMART_STACK_ORDER] ?: "clock,weather,calendar,battery",
    smartStackWidgets = this[PrefKeys.SMART_STACK_WIDGETS] ?: "",
    hiddenApps = this[PrefKeys.HIDDEN_APPS] ?: "",
    mainPageRestored = this[PrefKeys.MAIN_PAGE_RESTORED] ?: false,
    notificationGrouping = this[PrefKeys.NOTIFICATION_GROUPING] ?: true,
    notificationHistory = this[PrefKeys.NOTIFICATION_HISTORY] ?: true,
    quickSettingsOrder = this[PrefKeys.QUICK_SETTINGS_ORDER]
        ?: "wifi,bluetooth,airplane,rotation,brightness,battery,sound,mobile,settings",
    sideDockEnabled = this[PrefKeys.SIDE_DOCK_ENABLED] ?: false,
    sideDockSide = this[PrefKeys.SIDE_DOCK_SIDE] ?: "RIGHT",
    sideDockOpacity = this[PrefKeys.SIDE_DOCK_OPACITY] ?: 88,
    sideDockWidthDp = this[PrefKeys.SIDE_DOCK_WIDTH] ?: 64,
    sideDockHandleVisible = this[PrefKeys.SIDE_DOCK_HANDLE_VISIBLE] ?: true,
    sideDockHandleHeightDp = this[PrefKeys.SIDE_DOCK_HANDLE_HEIGHT] ?: 56,
    sideDockHandleWidthDp = this[PrefKeys.SIDE_DOCK_HANDLE_WIDTH] ?: 8,
    sideDockEdgeSensitivity = this[PrefKeys.SIDE_DOCK_EDGE_SENSITIVITY] ?: 24,
    sideDockAutoHide = this[PrefKeys.SIDE_DOCK_AUTO_HIDE] ?: true,
    sideDockShortcuts = this[PrefKeys.SIDE_DOCK_SHORTCUTS] ?: "",
    showRecentsRowInLibrary = this[PrefKeys.SHOW_RECENTS_ROW_IN_LIBRARY] ?: true,
    showSuggestionsInLibrary = this[PrefKeys.SHOW_SUGGESTIONS_IN_LIBRARY] ?: true,
    weatherCity = this[PrefKeys.WEATHER_CITY] ?: "",
    weatherEnabled = this[PrefKeys.WEATHER_ENABLED] ?: true,
    setupStep = this[PrefKeys.SETUP_STEP] ?: 0,
    setupCompleted = this[PrefKeys.SETUP_COMPLETED] ?: false,
    firstLaunchDone = this[PrefKeys.FIRST_LAUNCH_DONE] ?: false,
    reduceMotion = this[PrefKeys.REDUCE_MOTION] ?: false,
    searchMatchesPackages = this[PrefKeys.SEARCH_PACKAGES] ?: true,
    dynamicPortEnabled = this[PrefKeys.DYNAMIC_PORT_ENABLED] ?: true,
    dynamicPortNotificationPeek = this[PrefKeys.DYNAMIC_PORT_NOTIFICATION_PEEK] ?: true,
    wallpaperId = this[PrefKeys.WALLPAPER_ID] ?: "system",
    wallpaperDepthEffect = this[PrefKeys.WALLPAPER_DEPTH] ?: false,
    weatherProvider = this[PrefKeys.WEATHER_PROVIDER] ?: "OPEN_METEO",
)

fun AndlePreferences.toBackup(): BackupPreferences = BackupPreferences(
    themeMode = themeMode,
    accentId = accentId,
    fontId = fontId,
    wallpaperColors = wallpaperColors,
    transparency = transparency,
    iconSizeDp = iconSizeDp,
    gridColumns = gridColumns,
    gridRows = gridRows,
    horizontalSpacing = horizontalSpacing,
    verticalSpacing = verticalSpacing,
    showIconLabels = showIconLabels,
    folderStyle = folderStyle,
    dockShowLabels = dockShowLabels,
    iconPackPackage = iconPackPackage,
    batteryPercentage = batteryPercentage,
    clockStyle = clockStyle,
    showStatusBar = showStatusBar,
    navigationMode = navigationMode,
    suggestionsEnabled = suggestionsEnabled,
    recentAppsEnabled = recentAppsEnabled,
    recentsMaxCount = recentsMaxCount,
    showSuggestionsRow = showSuggestionsRow,
    showSmartStack = showSmartStack,
    smartStackRotation = smartStackRotation,
    smartStackShowClock = smartStackShowClock,
    smartStackShowWeather = smartStackShowWeather,
    smartStackShowCalendar = smartStackShowCalendar,
    smartStackShowBattery = smartStackShowBattery,
    smartStackStyle = smartStackStyle,
    smartStackOrder = smartStackOrder,
    notificationGrouping = notificationGrouping,
    notificationHistory = notificationHistory,
    quickSettingsOrder = quickSettingsOrder,
    sideDockEnabled = sideDockEnabled,
    sideDockSide = sideDockSide,
    sideDockOpacity = sideDockOpacity,
    sideDockWidthDp = sideDockWidthDp,
    sideDockHandleVisible = sideDockHandleVisible,
    sideDockHandleHeightDp = sideDockHandleHeightDp,
    sideDockHandleWidthDp = sideDockHandleWidthDp,
    sideDockEdgeSensitivity = sideDockEdgeSensitivity,
    sideDockAutoHide = sideDockAutoHide,
    sideDockShortcuts = sideDockShortcuts,
    showRecentsRowInLibrary = showRecentsRowInLibrary,
    showSuggestionsInLibrary = showSuggestionsInLibrary,
    weatherCity = weatherCity,
    weatherEnabled = weatherEnabled,
    reduceMotion = reduceMotion,
    searchMatchesPackages = searchMatchesPackages,
    dynamicPortEnabled = dynamicPortEnabled,
    dynamicPortNotificationPeek = dynamicPortNotificationPeek,
)

fun BackupPreferences.toDataStore(): AndlePreferences = AndlePreferences(
    themeMode = themeMode,
    accentId = accentId,
    fontId = fontId,
    wallpaperColors = wallpaperColors,
    transparency = transparency,
    iconSizeDp = iconSizeDp,
    gridColumns = gridColumns,
    gridRows = gridRows,
    horizontalSpacing = horizontalSpacing,
    verticalSpacing = verticalSpacing,
    showIconLabels = showIconLabels,
    folderStyle = folderStyle,
    dockShowLabels = dockShowLabels,
    iconPackPackage = iconPackPackage,
    batteryPercentage = batteryPercentage,
    clockStyle = clockStyle,
    showStatusBar = showStatusBar,
    navigationMode = navigationMode,
    suggestionsEnabled = suggestionsEnabled,
    recentAppsEnabled = recentAppsEnabled,
    recentsMaxCount = recentsMaxCount,
    showSuggestionsRow = showSuggestionsRow,
    showSmartStack = showSmartStack,
    smartStackRotation = smartStackRotation,
    smartStackShowClock = smartStackShowClock,
    smartStackShowWeather = smartStackShowWeather,
    smartStackShowCalendar = smartStackShowCalendar,
    smartStackShowBattery = smartStackShowBattery,
    smartStackStyle = smartStackStyle,
    smartStackOrder = smartStackOrder,
    notificationGrouping = notificationGrouping,
    notificationHistory = notificationHistory,
    quickSettingsOrder = quickSettingsOrder,
    sideDockEnabled = sideDockEnabled,
    sideDockSide = sideDockSide,
    sideDockOpacity = sideDockOpacity,
    sideDockWidthDp = sideDockWidthDp,
    sideDockHandleVisible = sideDockHandleVisible,
    sideDockHandleHeightDp = sideDockHandleHeightDp,
    sideDockHandleWidthDp = sideDockHandleWidthDp,
    sideDockEdgeSensitivity = sideDockEdgeSensitivity,
    sideDockAutoHide = sideDockAutoHide,
    sideDockShortcuts = sideDockShortcuts,
    showRecentsRowInLibrary = showRecentsRowInLibrary,
    showSuggestionsInLibrary = showSuggestionsInLibrary,
    weatherCity = weatherCity,
    weatherEnabled = weatherEnabled,
    reduceMotion = reduceMotion,
    searchMatchesPackages = searchMatchesPackages,
    dynamicPortEnabled = dynamicPortEnabled,
    dynamicPortNotificationPeek = dynamicPortNotificationPeek,
)

suspend fun readWeatherCity(dataStore: DataStore<Preferences>): String =
    dataStore.data.catch { emit(emptyPreferences()) }.first()[PrefKeys.WEATHER_CITY] ?: ""

suspend fun readWeatherProvider(dataStore: DataStore<Preferences>): String =
    dataStore.data.catch { emit(emptyPreferences()) }.first()[PrefKeys.WEATHER_PROVIDER] ?: "OPEN_METEO"

class AndlePreferencesRepository(private val dataStore: DataStore<Preferences>) {

    val preferences: Flow<AndlePreferences> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { it.toModel() }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit { block(it) }
    }

    /** One-shot read of the current preferences (used by background helpers and the vault overlays). */
    suspend fun snapshot(): AndlePreferences = preferences.first()

    suspend fun setThemeMode(value: String) = edit { it[PrefKeys.THEME_MODE] = value }
    suspend fun setAccentId(value: String) = edit { it[PrefKeys.ACCENT_ID] = value }
    suspend fun setFontId(value: String) = edit { it[PrefKeys.FONT_ID] = value }
    suspend fun setWallpaperColors(value: Boolean) = edit { it[PrefKeys.WALLPAPER_COLORS] = value }
    suspend fun setTransparency(value: Int) = edit { it[PrefKeys.TRANSPARENCY] = value.coerceIn(20, 100) }
    suspend fun setIconSize(value: Int) = edit { it[PrefKeys.ICON_SIZE] = value.coerceIn(40, 76) }
    suspend fun setGridColumns(value: Int) = edit { it[PrefKeys.GRID_COLUMNS] = value.coerceIn(3, 6) }
    suspend fun setGridRows(value: Int) = edit { it[PrefKeys.GRID_ROWS] = value.coerceIn(0, 8) }
    suspend fun setHorizontalSpacing(value: Int) = edit { it[PrefKeys.H_SPACING] = value.coerceIn(0, 24) }
    suspend fun setVerticalSpacing(value: Int) = edit { it[PrefKeys.V_SPACING] = value.coerceIn(0, 24) }
    suspend fun setShowIconLabels(value: Boolean) = edit { it[PrefKeys.SHOW_ICON_LABELS] = value }
    suspend fun setFolderStyle(value: String) = edit { it[PrefKeys.FOLDER_STYLE] = value }
    suspend fun setDockShowLabels(value: Boolean) = edit { it[PrefKeys.DOCK_SHOW_LABELS] = value }
    suspend fun setIconPack(value: String) = edit { it[PrefKeys.ICON_PACK] = value }
    suspend fun setBatteryPercentage(value: Boolean) = edit { it[PrefKeys.BATTERY_PERCENTAGE] = value }
    suspend fun setClockStyle(value: String) = edit { it[PrefKeys.CLOCK_STYLE] = value }
    suspend fun setShowStatusBar(value: Boolean) = edit { it[PrefKeys.SHOW_STATUS_BAR] = value }
    suspend fun setNavigationMode(value: String) = edit { it[PrefKeys.NAVIGATION_MODE] = value }
    suspend fun setSuggestionsEnabled(value: Boolean) = edit { it[PrefKeys.SUGGESTIONS_ENABLED] = value }
    suspend fun setRecentAppsEnabled(value: Boolean) = edit { it[PrefKeys.RECENT_APPS_ENABLED] = value }
    suspend fun setRecentsMaxCount(value: Int) = edit { it[PrefKeys.RECENTS_MAX_COUNT] = value.coerceIn(6, 24) }
    suspend fun setShowSuggestionsRow(value: Boolean) = edit { it[PrefKeys.SHOW_SUGGESTIONS_ROW] = value }
    suspend fun setShowSmartStack(value: Boolean) = edit { it[PrefKeys.SHOW_SMART_STACK] = value }
    suspend fun setSmartStackRotation(value: String) = edit { it[PrefKeys.SMART_STACK_ROTATION] = value }
    suspend fun setSmartStackShowClock(value: Boolean) = edit { it[PrefKeys.SMART_STACK_CLOCK] = value }
    suspend fun setSmartStackShowWeather(value: Boolean) = edit { it[PrefKeys.SMART_STACK_WEATHER] = value }
    suspend fun setSmartStackShowCalendar(value: Boolean) = edit { it[PrefKeys.SMART_STACK_CALENDAR] = value }
    suspend fun setSmartStackShowBattery(value: Boolean) = edit { it[PrefKeys.SMART_STACK_BATTERY] = value }
    suspend fun setSmartStackStyle(value: String) = edit { it[PrefKeys.SMART_STACK_STYLE] = value }
    suspend fun setSmartStackOrder(value: String) = edit { it[PrefKeys.SMART_STACK_ORDER] = value }
    suspend fun setSmartStackWidgets(value: String) = edit { it[PrefKeys.SMART_STACK_WIDGETS] = value }
    suspend fun setHiddenApps(value: String) = edit { it[PrefKeys.HIDDEN_APPS] = value }
    suspend fun setMainPageRestored(value: Boolean) = edit { it[PrefKeys.MAIN_PAGE_RESTORED] = value }
    suspend fun setNotificationGrouping(value: Boolean) = edit { it[PrefKeys.NOTIFICATION_GROUPING] = value }
    suspend fun setNotificationHistory(value: Boolean) = edit { it[PrefKeys.NOTIFICATION_HISTORY] = value }
    suspend fun setQuickSettingsOrder(value: String) = edit { it[PrefKeys.QUICK_SETTINGS_ORDER] = value }
    suspend fun setSideDockEnabled(value: Boolean) = edit { it[PrefKeys.SIDE_DOCK_ENABLED] = value }
    suspend fun setSideDockSide(value: String) = edit { it[PrefKeys.SIDE_DOCK_SIDE] = value }
    suspend fun setSideDockOpacity(value: Int) = edit { it[PrefKeys.SIDE_DOCK_OPACITY] = value.coerceIn(30, 100) }
    suspend fun setSideDockWidth(value: Int) = edit { it[PrefKeys.SIDE_DOCK_WIDTH] = value.coerceIn(48, 88) }
    suspend fun setSideDockHandleVisible(value: Boolean) = edit { it[PrefKeys.SIDE_DOCK_HANDLE_VISIBLE] = value }
    suspend fun setSideDockHandleHeight(value: Int) = edit { it[PrefKeys.SIDE_DOCK_HANDLE_HEIGHT] = value.coerceIn(32, 112) }
    suspend fun setSideDockHandleWidth(value: Int) = edit { it[PrefKeys.SIDE_DOCK_HANDLE_WIDTH] = value.coerceIn(4, 20) }
    suspend fun setSideDockEdgeSensitivity(value: Int) = edit { it[PrefKeys.SIDE_DOCK_EDGE_SENSITIVITY] = value.coerceIn(8, 48) }
    suspend fun setSideDockAutoHide(value: Boolean) = edit { it[PrefKeys.SIDE_DOCK_AUTO_HIDE] = value }
    suspend fun setSideDockShortcuts(value: String) = edit { it[PrefKeys.SIDE_DOCK_SHORTCUTS] = value }
    suspend fun setShowRecentsRowInLibrary(value: Boolean) = edit { it[PrefKeys.SHOW_RECENTS_ROW_IN_LIBRARY] = value }
    suspend fun setShowSuggestionsInLibrary(value: Boolean) = edit { it[PrefKeys.SHOW_SUGGESTIONS_IN_LIBRARY] = value }
    suspend fun setWeatherCity(value: String) = edit { it[PrefKeys.WEATHER_CITY] = value.trim() }
    suspend fun setWeatherEnabled(value: Boolean) = edit { it[PrefKeys.WEATHER_ENABLED] = value }
    suspend fun setSetupStep(value: Int) = edit { it[PrefKeys.SETUP_STEP] = value }
    suspend fun setSetupCompleted(value: Boolean) = edit { it[PrefKeys.SETUP_COMPLETED] = value }
    suspend fun setFirstLaunchDone(value: Boolean) = edit { it[PrefKeys.FIRST_LAUNCH_DONE] = value }
    suspend fun setReduceMotion(value: Boolean) = edit { it[PrefKeys.REDUCE_MOTION] = value }
    suspend fun setSearchMatchesPackages(value: Boolean) = edit { it[PrefKeys.SEARCH_PACKAGES] = value }
    suspend fun setDynamicPortEnabled(value: Boolean) = edit { it[PrefKeys.DYNAMIC_PORT_ENABLED] = value }
    suspend fun setDynamicPortNotificationPeek(value: Boolean) = edit { it[PrefKeys.DYNAMIC_PORT_NOTIFICATION_PEEK] = value }
    suspend fun setWallpaperId(value: String) = edit { it[PrefKeys.WALLPAPER_ID] = value }
    suspend fun setWallpaperDepthEffect(value: Boolean) = edit { it[PrefKeys.WALLPAPER_DEPTH] = value }
    suspend fun setWeatherProvider(value: String) = edit { it[PrefKeys.WEATHER_PROVIDER] = value }

    /** Replaces every preference from a backup while keeping onboarding state intact. */
    suspend fun restoreFromBackup(backup: BackupPreferences) {
        val restored = backup.toDataStore()
        dataStore.edit { prefs ->
            val setupStep = prefs[PrefKeys.SETUP_STEP]
            val setupCompleted = prefs[PrefKeys.SETUP_COMPLETED]
            val firstLaunchDone = prefs[PrefKeys.FIRST_LAUNCH_DONE]
            prefs.clear()
            prefs[PrefKeys.SETUP_STEP] = setupStep ?: 0
            prefs[PrefKeys.SETUP_COMPLETED] = setupCompleted ?: false
            prefs[PrefKeys.FIRST_LAUNCH_DONE] = firstLaunchDone ?: false
            prefs[PrefKeys.THEME_MODE] = restored.themeMode
            prefs[PrefKeys.ACCENT_ID] = restored.accentId
            prefs[PrefKeys.FONT_ID] = restored.fontId
            prefs[PrefKeys.WALLPAPER_COLORS] = restored.wallpaperColors
            prefs[PrefKeys.TRANSPARENCY] = restored.transparency
            prefs[PrefKeys.ICON_SIZE] = restored.iconSizeDp
            prefs[PrefKeys.GRID_COLUMNS] = restored.gridColumns
            prefs[PrefKeys.GRID_ROWS] = restored.gridRows
            prefs[PrefKeys.H_SPACING] = restored.horizontalSpacing
            prefs[PrefKeys.V_SPACING] = restored.verticalSpacing
            prefs[PrefKeys.SHOW_ICON_LABELS] = restored.showIconLabels
            prefs[PrefKeys.FOLDER_STYLE] = restored.folderStyle
            prefs[PrefKeys.DOCK_SHOW_LABELS] = restored.dockShowLabels
            prefs[PrefKeys.ICON_PACK] = restored.iconPackPackage
            prefs[PrefKeys.BATTERY_PERCENTAGE] = restored.batteryPercentage
            prefs[PrefKeys.CLOCK_STYLE] = restored.clockStyle
            prefs[PrefKeys.SHOW_STATUS_BAR] = restored.showStatusBar
            prefs[PrefKeys.NAVIGATION_MODE] = restored.navigationMode
            prefs[PrefKeys.SUGGESTIONS_ENABLED] = restored.suggestionsEnabled
            prefs[PrefKeys.RECENT_APPS_ENABLED] = restored.recentAppsEnabled
            prefs[PrefKeys.RECENTS_MAX_COUNT] = restored.recentsMaxCount
            prefs[PrefKeys.SHOW_SUGGESTIONS_ROW] = restored.showSuggestionsRow
            prefs[PrefKeys.SHOW_SMART_STACK] = restored.showSmartStack
            prefs[PrefKeys.SMART_STACK_ROTATION] = restored.smartStackRotation
            prefs[PrefKeys.SMART_STACK_CLOCK] = restored.smartStackShowClock
            prefs[PrefKeys.SMART_STACK_WEATHER] = restored.smartStackShowWeather
            prefs[PrefKeys.SMART_STACK_CALENDAR] = restored.smartStackShowCalendar
            prefs[PrefKeys.SMART_STACK_BATTERY] = restored.smartStackShowBattery
            prefs[PrefKeys.SMART_STACK_STYLE] = restored.smartStackStyle
            prefs[PrefKeys.SMART_STACK_ORDER] = restored.smartStackOrder
            prefs[PrefKeys.NOTIFICATION_GROUPING] = restored.notificationGrouping
            prefs[PrefKeys.NOTIFICATION_HISTORY] = restored.notificationHistory
            prefs[PrefKeys.QUICK_SETTINGS_ORDER] = restored.quickSettingsOrder
            prefs[PrefKeys.SIDE_DOCK_ENABLED] = restored.sideDockEnabled
            prefs[PrefKeys.SIDE_DOCK_SIDE] = restored.sideDockSide
            prefs[PrefKeys.SIDE_DOCK_OPACITY] = restored.sideDockOpacity
            prefs[PrefKeys.SIDE_DOCK_WIDTH] = restored.sideDockWidthDp
            prefs[PrefKeys.SIDE_DOCK_HANDLE_VISIBLE] = restored.sideDockHandleVisible
            prefs[PrefKeys.SIDE_DOCK_HANDLE_HEIGHT] = restored.sideDockHandleHeightDp
            prefs[PrefKeys.SIDE_DOCK_HANDLE_WIDTH] = restored.sideDockHandleWidthDp
            prefs[PrefKeys.SIDE_DOCK_EDGE_SENSITIVITY] = restored.sideDockEdgeSensitivity
            prefs[PrefKeys.SIDE_DOCK_AUTO_HIDE] = restored.sideDockAutoHide
            prefs[PrefKeys.SIDE_DOCK_SHORTCUTS] = restored.sideDockShortcuts
            prefs[PrefKeys.SHOW_RECENTS_ROW_IN_LIBRARY] = restored.showRecentsRowInLibrary
            prefs[PrefKeys.SHOW_SUGGESTIONS_IN_LIBRARY] = restored.showSuggestionsInLibrary
            prefs[PrefKeys.WEATHER_CITY] = restored.weatherCity
            prefs[PrefKeys.WEATHER_ENABLED] = restored.weatherEnabled
            prefs[PrefKeys.REDUCE_MOTION] = restored.reduceMotion
            prefs[PrefKeys.SEARCH_PACKAGES] = restored.searchMatchesPackages
            prefs[PrefKeys.DYNAMIC_PORT_ENABLED] = restored.dynamicPortEnabled
            prefs[PrefKeys.DYNAMIC_PORT_NOTIFICATION_PEEK] = restored.dynamicPortNotificationPeek
        }
    }
}
