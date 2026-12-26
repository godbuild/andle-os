package com.andle.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.IconPackInfo
import com.andle.core.common.model.PermissionState
import com.andle.core.common.model.ThemeMode
import com.andle.core.data.db.SavedThemeEntity
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.repository.BackupRepository
import com.andle.core.data.repository.HomeRepository
import com.andle.core.data.repository.ThemeRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.apps.UsageStatsRepository
import com.andle.platform.model.WeatherSnapshot
import com.andle.platform.system.PermissionRepository
import com.andle.platform.system.WallpaperPaletteExtractor
import com.andle.platform.weather.WeatherRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val prefs: AndlePreferences = AndlePreferences(),
    val themes: List<SavedThemeEntity> = emptyList(),
    val permissions: PermissionState = PermissionState(),
    val iconPacks: List<IconPackInfo> = emptyList(),
    val apps: List<InstalledApp> = emptyList(),
    val dock: List<com.andle.core.common.model.DockShortcut> = emptyList(),
    val pageCount: Int = 1,
    val versionName: String = "",
    val versionCode: Long = 0L,
    val weather: WeatherSnapshot? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val preferencesRepository: AndlePreferencesRepository,
    private val themeRepository: ThemeRepository,
    private val homeRepository: HomeRepository,
    private val backupRepository: BackupRepository,
    private val permissionRepository: PermissionRepository,
    private val appRepository: AppRepository,
    private val usageStatsRepository: UsageStatsRepository,
    private val weatherRepository: WeatherRepository,
    private val wallpaperPaletteExtractor: WallpaperPaletteExtractor,
    private val widgetHostManager: com.andle.platform.widgets.WidgetHostManager,
) : ViewModel() {

    private val permissions = MutableStateFlow(PermissionState())
    private val iconPacks = MutableStateFlow<List<IconPackInfo>>(emptyList())
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val versionName = appRepository.appVersionName()
    private val versionCode = appRepository.appVersionCode()

    private val prefsFlow = preferencesRepository.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())
    private val themesFlow = themeRepository.themes.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val appsFlow = appRepository.installedApps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val layoutFlow = homeRepository.layout.stateIn(viewModelScope, SharingStarted.Eagerly, com.andle.core.common.model.HomeLayout())

    val state: StateFlow<SettingsUiState> = combine(
        prefsFlow,
        themesFlow,
        permissions,
        iconPacks,
        combine(appsFlow, layoutFlow, weatherRepository.weather) { apps, layout, weather ->
            Triple(apps, layout, weather)
        },
    ) { prefs, themes, permissionState, packs, appsLayoutWeather ->
        SettingsUiState(
            prefs = prefs,
            themes = themes,
            permissions = permissionState,
            iconPacks = packs,
            apps = appsLayoutWeather.first,
            dock = appsLayoutWeather.second.dock,
            pageCount = appsLayoutWeather.second.pages.size.coerceAtLeast(1),
            versionName = versionName,
            versionCode = versionCode,
            weather = appsLayoutWeather.third,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState(versionName = versionName, versionCode = versionCode))

    init {
        refreshPermissions()
        refreshIconPacks()
    }

    fun refreshPermissions() {
        permissions.value = permissionRepository.current()
    }

    fun refreshIconPacks() {
        iconPacks.value = appRepository.availableIconPacks()
    }

    fun consumeMessage() {
        _message.value = null
    }

    private fun fail(text: String) {
        _message.value = text
    }

    private fun launchIntent(intent: android.content.Intent) {
        permissionRepository.openSystemScreen(intent)
    }

    // Permission shortcuts
    fun requestDefaultLauncher() = launchIntent(permissionRepository.requestDefaultLauncherIntent())
    fun openNotificationAccess() = launchIntent(permissionRepository.notificationAccessIntent())
    fun openOverlayAccess() = launchIntent(permissionRepository.overlayIntent())
    fun openUsageAccess() = launchIntent(permissionRepository.usageAccessIntent())
    fun openWriteSettings() = launchIntent(permissionRepository.writeSettingsIntent())

    // Appearance
    fun setThemeMode(mode: ThemeMode) = launchPref { preferencesRepository.setThemeMode(mode.name) }
    fun setAccent(paletteId: String) = launchPref { preferencesRepository.setAccentId(paletteId) }
    fun setFont(fontId: String) = launchPref { preferencesRepository.setFontId(fontId) }
    fun setTransparency(value: Int) = launchPref { preferencesRepository.setTransparency(value) }
    fun setReduceMotion(value: Boolean) = launchPref { preferencesRepository.setReduceMotion(value) }

    fun setWallpaperColors(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWallpaperColors(enabled)
            if (!enabled) return@launch
            val palette = wallpaperPaletteExtractor.extract()
            if (palette == null) {
                fail("Couldn't read colors from this wallpaper. Try another wallpaper or pick a palette.")
                return@launch
            }
            val customId = "custom:" + listOf(palette.navy, palette.primary, palette.lightBlue, palette.background, palette.accent)
                .joinToString("_") { Integer.toHexString(it) }
            preferencesRepository.setAccentId(customId)
            _message.value = "Wallpaper colors applied. Turn this on again after changing wallpaper."
        }
    }

    fun saveTheme(name: String) {
        val prefs = prefsFlow.value
        viewModelScope.launch {
            themeRepository.saveTheme(
                name = name,
                paletteId = prefs.accentId,
                themeMode = prefs.themeMode,
                fontId = prefs.fontId,
                transparency = prefs.transparency,
            )
            _message.value = "Theme \"${name.ifBlank { "Andle theme" }}\" saved"
        }
    }

    fun applyTheme(theme: SavedThemeEntity) {
        viewModelScope.launch {
            preferencesRepository.setAccentId(theme.paletteId)
            preferencesRepository.setThemeMode(theme.themeMode)
            preferencesRepository.setFontId(theme.fontId)
            preferencesRepository.setTransparency(theme.transparency)
            preferencesRepository.setWallpaperColors(false)
            _message.value = "Applied \"${theme.name}\""
        }
    }

    fun deleteTheme(theme: SavedThemeEntity) {
        viewModelScope.launch { themeRepository.deleteTheme(theme) }
    }

    fun setIconPack(packageName: String) = launchPref { preferencesRepository.setIconPack(packageName) }

    // Home & icons
    fun setIconSize(value: Int) = launchPref { preferencesRepository.setIconSize(value) }
    fun setGridColumns(value: Int) = launchPref { preferencesRepository.setGridColumns(value) }
    fun setAutoRows() = launchPref { preferencesRepository.setGridRows(0) }
    fun setGridRows(value: Int) = launchPref { preferencesRepository.setGridRows(value) }
    fun setHorizontalSpacing(value: Int) = launchPref { preferencesRepository.setHorizontalSpacing(value) }
    fun setVerticalSpacing(value: Int) = launchPref { preferencesRepository.setVerticalSpacing(value) }
    fun setShowIconLabels(value: Boolean) = launchPref { preferencesRepository.setShowIconLabels(value) }
    fun setFolderStyle(value: String) = launchPref { preferencesRepository.setFolderStyle(value) }
    fun setDockShowLabels(value: Boolean) = launchPref { preferencesRepository.setDockShowLabels(value) }

    fun addPage() {
        viewModelScope.launch {
            homeRepository.addPage()
            _message.value = "Page added to your Home screen"
        }
    }

    fun addDockShortcut(app: InstalledApp) {
        val current = layoutFlow.value.dock.map { it.appKey }
        if (app.appKey in current) {
            fail("${app.label} is already in the dock")
            return
        }
        if (current.size >= 6) {
            fail("The dock holds up to 6 apps. Remove one first.")
            return
        }
        viewModelScope.launch {
            homeRepository.saveDock(current + app.appKey)
            _message.value = "${app.label} added to the dock"
        }
    }

    fun removeDockShortcut(appKey: String) {
        viewModelScope.launch {
            homeRepository.saveDock(layoutFlow.value.dock.map { it.appKey }.filterNot { it == appKey })
        }
    }

    // Widgets & Smart Stack
    fun setShowSmartStack(value: Boolean) = launchPref { preferencesRepository.setShowSmartStack(value) }
    fun setSmartStackRotation(value: String) = launchPref { preferencesRepository.setSmartStackRotation(value) }
    fun setSmartStackClock(value: Boolean) = launchPref { preferencesRepository.setSmartStackShowClock(value) }
    fun setSmartStackWeather(value: Boolean) = launchPref { preferencesRepository.setSmartStackShowWeather(value) }
    fun setSmartStackCalendar(value: Boolean) = launchPref { preferencesRepository.setSmartStackShowCalendar(value) }
    fun setSmartStackBattery(value: Boolean) = launchPref { preferencesRepository.setSmartStackShowBattery(value) }
    fun setSmartStackStyle(value: String) = launchPref { preferencesRepository.setSmartStackStyle(value) }
    fun setSmartStackOrder(value: String) = launchPref { preferencesRepository.setSmartStackOrder(value) }
    fun setShowSuggestionsRow(value: Boolean) = launchPref { preferencesRepository.setShowSuggestionsRow(value) }

    fun setWeatherEnabled(value: Boolean) {
        launchPref { preferencesRepository.setWeatherEnabled(value) }
        if (value) refreshWeather()
    }

    fun setWeatherCity(city: String) {
        launchPref { preferencesRepository.setWeatherCity(city) }
        refreshWeather()
    }

    fun setWeatherProvider(key: String) {
        launchPref { preferencesRepository.setWeatherProvider(key) }
        refreshWeather()
    }

    /** Uses Android's location services (with the permission the user granted) to find the city. */
    fun useCurrentLocation() {
        viewModelScope.launch {
            val city = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.andle.platform.weather.LocationResolver.lastKnownCity(appContext)
            }
            if (city.isNullOrBlank()) {
                _message.value = "No location fix yet. Turn on Location and try again, or type your city."
            } else {
                preferencesRepository.setWeatherCity(city)
                weatherRepository.refresh(city)
                _message.value = if (weatherRepository.weather.value?.isValid == true) {
                    "Location found: $city. Forecast updated."
                } else {
                    "Location found: $city. Couldn't reach the weather provider yet."
                }
            }
        }
    }

    fun reportLocationDenied() {
        _message.value = "Location permission wasn't granted. You can still type a city name."
    }

    fun refreshWeather() {
        viewModelScope.launch {
            val prefs = prefsFlow.value
            if (prefs.weatherCity.isNotBlank()) {
                weatherRepository.refresh(prefs.weatherCity)
                _message.value = if (weatherRepository.weather.value?.isValid == true) {
                    "Forecast updated for ${prefs.weatherCity}"
                } else {
                    "Couldn't reach the forecast service. Check your connection."
                }
            } else {
                _message.value = "Enter a city name first."
            }
        }
    }

    // Status bar
    fun setBatteryPercentage(value: Boolean) = launchPref { preferencesRepository.setBatteryPercentage(value) }
    fun setClockStyle(value: String) = launchPref { preferencesRepository.setClockStyle(value) }
    fun setShowStatusBar(value: Boolean) = launchPref { preferencesRepository.setShowStatusBar(value) }

    // Navigation
    fun setNavigationMode(value: String) = launchPref { preferencesRepository.setNavigationMode(value) }

    // Notifications
    fun setNotificationGrouping(value: Boolean) = launchPref { preferencesRepository.setNotificationGrouping(value) }
    fun setNotificationHistory(value: Boolean) = launchPref { preferencesRepository.setNotificationHistory(value) }

    fun toggleQuickSetting(key: String) {
        val current = prefsFlow.value.quickSettingsOrder.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (key in current) current.remove(key) else current.add(key)
        launchPref { preferencesRepository.setQuickSettingsOrder(current.joinToString(",")) }
    }

    // Categories, hidden apps & suggestions
    fun setSuggestionsEnabled(value: Boolean) = launchPref { preferencesRepository.setSuggestionsEnabled(value) }
    fun setRecentAppsEnabled(value: Boolean) = launchPref { preferencesRepository.setRecentAppsEnabled(value) }
    fun setShowSuggestionsInLibrary(value: Boolean) = launchPref { preferencesRepository.setShowSuggestionsInLibrary(value) }
    fun setShowRecentsRowInLibrary(value: Boolean) = launchPref { preferencesRepository.setShowRecentsRowInLibrary(value) }
    fun setRecentsMaxCount(value: Int) = launchPref { preferencesRepository.setRecentsMaxCount(value) }
    fun setSearchMatchesPackages(value: Boolean) = launchPref { preferencesRepository.setSearchMatchesPackages(value) }

    /** Makes a hidden app visible on Home, the app pages and Categories again. */
    fun unhideApp(appKey: String) {
        viewModelScope.launch {
            val current = com.andle.core.data.prefs.decodeAppKeyList(prefsFlow.value.hiddenApps)
            preferencesRepository.setHiddenApps(com.andle.core.data.prefs.encodeAppKeyList(current - appKey))
            _message.value = "App is visible again on Home and in Categories"
        }
    }

    fun unhideAllApps() {
        viewModelScope.launch {
            preferencesRepository.setHiddenApps("")
            _message.value = "All hidden apps are visible again"
        }
    }

    /** Removes an Android widget the user added to the Smart Stack and releases its host id. */
    fun removeSmartStackWidget(appWidgetId: Int) {
        viewModelScope.launch {
            val prefs = prefsFlow.value
            val ids = com.andle.core.data.prefs.decodeWidgetIdList(prefs.smartStackWidgets)
                .filterNot { it == appWidgetId }
            preferencesRepository.setSmartStackWidgets(com.andle.core.data.prefs.encodeWidgetIdList(ids))
            val token = "widget:$appWidgetId"
            val kept = prefs.smartStackOrder.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != token }
            preferencesRepository.setSmartStackOrder(kept.joinToString(","))
            widgetHostManager.deleteWidget(appWidgetId)
            _message.value = "Widget removed from the Smart Stack"
        }
    }

    // Dynamic Port
    fun setDynamicPortEnabled(value: Boolean) = launchPref { preferencesRepository.setDynamicPortEnabled(value) }
    fun setDynamicPortNotificationPeek(value: Boolean) = launchPref {
        preferencesRepository.setDynamicPortNotificationPeek(value)
    }

    fun clearLocalUsage() {
        usageStatsRepository.clearLocalUsage()
        _message.value = "Andle cleared its in-memory usage cache. Andle never stores or uploads usage history."
    }

    // Backup & restore
    fun exportBackup(onReady: (String?) -> Unit) {
        viewModelScope.launch {
            val json = runCatching { backupRepository.exportJson(versionName) }.getOrNull()
            if (json == null) {
                fail("Backup could not be created on this device.")
                onReady(null)
            } else {
                onReady(json)
            }
        }
    }

    fun importBackup(raw: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            backupRepository.importJson(raw).fold(
                onSuccess = { summary ->
                    _message.value = buildString {
                        append("Restored ${summary.pages} pages, ${summary.items} items, ${summary.folders} folders and ${summary.themes} themes.")
                        append(" ${summary.corrections} category corrections restored.")
                        if (summary.skippedWidgets > 0) {
                            append(" ${summary.skippedWidgets} widgets were skipped and need to be added again.")
                        }
                    }
                    refreshPermissions()
                    onDone(true)
                },
                onFailure = { error ->
                    fail("That file isn't a valid Andle backup (${error.message ?: "unknown error"}).")
                    onDone(false)
                },
            )
        }
    }

    /** Rewinds the Setup Assistant tour to its first step without resetting any user data. */
    fun startSetupTour() {
        viewModelScope.launch { preferencesRepository.setSetupStep(0) }
    }

    private fun launchPref(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
