package com.andle.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.layout.HomeLayoutOps
import com.andle.core.common.model.AppFolder
import com.andle.core.common.model.FolderStyle
import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomeLayout
import com.andle.core.common.model.HomePageItems
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.PermissionState
import com.andle.core.common.suggestions.SuggestionEngine
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.repository.CategoryRepository
import com.andle.core.data.repository.HomeItemDraft
import com.andle.core.data.repository.HomeRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.apps.UsageStatsRepository
import com.andle.platform.model.SystemStatus
import com.andle.platform.model.WeatherSnapshot
import com.andle.platform.notifications.NotificationRepository
import com.andle.platform.system.PermissionRepository
import com.andle.platform.system.SplitCapability
import com.andle.platform.system.SplitLaunchResult
import com.andle.platform.system.SplitScreenManager
import com.andle.platform.system.SystemStatusRepository
import com.andle.platform.weather.WeatherRepository
import com.andle.platform.widgets.WidgetHostManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject

/** Bitmaps for the active wallpaper: background (or blurred depth background) and subject layer. */
data class WallpaperLayers(
    val background: android.graphics.Bitmap? = null,
    val depthBackground: android.graphics.Bitmap? = null,
    val depthForeground: android.graphics.Bitmap? = null,
) {
    val hasWallpaper: Boolean get() = background != null || depthBackground != null
    val hasDepth: Boolean get() = depthBackground != null && depthForeground != null
}

private data class HomeExtras(
    val usage: List<com.andle.core.common.model.AppUsageStat>,
    val hasUsageAccess: Boolean,
    val permissions: PermissionState,
    val notificationCount: Int,
)

private data class HomeLocalState(
    val editMode: Boolean = false,
    val currentPage: Int = 0,
    val openFolderId: Long? = null,
    val widgetPickerPageId: Long? = null,
    val message: String? = null,
    val drawerOpen: Boolean = false,
)

data class HomeUiState(
    val loading: Boolean = true,
    val apps: List<InstalledApp> = emptyList(),
    val appsByKey: Map<String, InstalledApp> = emptyMap(),
    val layout: HomeLayout = HomeLayout(),
    val prefs: AndlePreferences = AndlePreferences(),
    val suggestions: List<InstalledApp> = emptyList(),
    val notificationCount: Int = 0,
    val status: SystemStatus = SystemStatus(),
    val weather: WeatherSnapshot? = null,
    val wallpaper: WallpaperLayers = WallpaperLayers(),
    val permissionState: PermissionState = PermissionState(),
    val hasUsageAccess: Boolean = false,
    val editMode: Boolean = false,
    val currentPage: Int = 0,
    val openFolderId: Long? = null,
    val widgetPickerPageId: Long? = null,
    val message: String? = null,
    /** True while the swipe-up app drawer is showing over Home. */
    val drawerOpen: Boolean = false,
    /** App keys hidden by the user: excluded from Home, Categories, search and suggestions. */
    val hiddenApps: Set<String> = emptySet(),
) {
    /** Installed apps the user has not hidden. */
    val visibleApps: List<InstalledApp>
        get() = apps.filterNot { it.appKey in hiddenApps }

    /** The Categories page always follows the last Home page. */
    val categoriesPageIndex: Int get() = layout.pages.size

    val pageCount: Int get() = layout.pages.size + 1

    val isOnCategoriesPage: Boolean get() = currentPage >= categoriesPageIndex

    val currentPageItems: HomePageItems?
        get() = layout.pages.getOrNull(currentPage)

    val openFolder: AppFolder? get() = openFolderId?.let { layout.folders[it] }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    val appRepository: AppRepository,
    private val homeRepository: HomeRepository,
    private val categoryRepository: CategoryRepository,
    private val usageStatsRepository: UsageStatsRepository,
    private val preferencesRepository: AndlePreferencesRepository,
    private val systemStatusRepository: SystemStatusRepository,
    private val weatherRepository: WeatherRepository,
    private val permissionRepository: PermissionRepository,
    val widgetHostManager: WidgetHostManager,
    private val notificationRepository: NotificationRepository,
    private val splitScreenManager: SplitScreenManager,
    private val wallpaperController: com.andle.platform.wallpaper.WallpaperController,
) : ViewModel() {

    private val local = MutableStateFlow(HomeLocalState())
    private val permissionState = MutableStateFlow(PermissionState())
    private val hasUsage = MutableStateFlow(false)
    private var lastWeatherCity: String? = null
    private var lastWeatherRefreshAt = 0L

    private val appsFlow = appRepository.installedApps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val layoutFlow = homeRepository.layout.stateIn(viewModelScope, SharingStarted.Eagerly, HomeLayout())
    private val prefsFlow = preferencesRepository.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())
    private val statusFlow = systemStatusRepository.statusFlow().stateIn(viewModelScope, SharingStarted.Eagerly, SystemStatus())
    private val weatherFlow = weatherRepository.weather.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val usageFlow = usageStatsRepository.stats.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val notificationFlow = notificationRepository.notifications
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val wallpaperFlow: StateFlow<WallpaperLayers> = prefsFlow
        .mapLatest { prefs -> prefs.wallpaperId to prefs.wallpaperDepthEffect }
        .distinctUntilChanged()
        .mapLatest { (wallpaperId, depthEnabled) ->
            withContext(Dispatchers.IO) {
                val background = wallpaperController.loadWallpaper(wallpaperId)
                if (depthEnabled && background != null) {
                    WallpaperLayers(
                        background = background,
                        depthBackground = wallpaperController.loadDepthBackground(wallpaperId) ?: background,
                        depthForeground = wallpaperController.loadDepthForeground(wallpaperId),
                    )
                } else {
                    WallpaperLayers(background = background)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WallpaperLayers())

    private val baseFlow: StateFlow<HomeUiState> = combine(
        appsFlow,
        layoutFlow,
        prefsFlow,
        combine(statusFlow, weatherFlow, wallpaperFlow) { status, weather, wallpaper ->
            Triple(status, weather, wallpaper)
        },
        combine(usageFlow, hasUsage, permissionState, notificationFlow) { usage, access, permissions, notifications ->
            HomeExtras(usage, access, permissions, notifications.count { !it.isGroupSummary })
        },
    ) { apps, layout, prefs, statusAndWeather, extras ->
        val (status, weather, wallpaper) = statusAndWeather
        val hidden = com.andle.core.data.prefs.decodeAppKeyList(prefs.hiddenApps)
        val visibleApps = apps.filterNot { it.appKey in hidden }
        val appsByKey = visibleApps.associateBy { it.appKey }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val homePackages = homePackages(layout) + hidden.map { it.substringBefore('/') }
        val suggestions = if (prefs.suggestionsEnabled && extras.hasUsageAccess) {
            SuggestionEngine.suggest(
                apps = visibleApps,
                stats = extras.usage,
                hourOfDay = hour,
                excludePackages = homePackages + appRepository.packageName,
                maxResults = 4,
            )
        } else {
            emptyList()
        }
        HomeUiState(
            loading = apps.isEmpty() && layout.isEmpty,
            apps = apps,
            appsByKey = appsByKey,
            layout = layout,
            prefs = prefs,
            suggestions = suggestions,
            notificationCount = extras.notificationCount,
            status = status,
            weather = weather,
            wallpaper = wallpaper,
            permissionState = extras.permissions,
            hasUsageAccess = extras.hasUsageAccess,
            hiddenApps = hidden,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    val uiState: StateFlow<HomeUiState> = combine(baseFlow, local) { base, localState ->
        val page = localState.currentPage.coerceIn(0, (base.pageCount - 1).coerceAtLeast(0))
        base.copy(
            editMode = localState.editMode && page < base.categoriesPageIndex,
            currentPage = page,
            openFolderId = localState.openFolderId,
            widgetPickerPageId = localState.widgetPickerPageId,
            message = localState.message,
            drawerOpen = localState.drawerOpen,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    init {
        viewModelScope.launch {
            appsFlow.collect { apps ->
                if (apps.isNotEmpty()) {
                    homeRepository.ensureInitialLayout(apps)
                    val prefs = prefsFlow.value
                    if (!prefs.mainPageRestored) {
                        // 1.3.0 left Page 1 without icons; bring the v1.2.2 main home back once.
                        runCatching { homeRepository.restoreMainPageApps(prefs.gridColumns) }
                        preferencesRepository.setMainPageRestored(true)
                    }
                    categoryRepository.cacheAutoCategories(apps.map { it.packageName to it.category })
                }
            }
        }
        viewModelScope.launch {
            var lastIconPack: String? = null
            prefsFlow.collect { prefs ->
                if (prefs.iconPackPackage != lastIconPack) {
                    appRepository.setIconPack(prefs.iconPackPackage)
                    lastIconPack = prefs.iconPackPackage
                }
            }
        }
        widgetHostManager.startListening()
        refreshRuntimeState()
    }

    private fun homePackages(layout: HomeLayout): Set<String> = buildSet {
        layout.pages.forEach { page ->
            page.items.forEach { item ->
                when (item.type) {
                    HomeItemType.APP -> item.refId?.let { add(it.substringBefore('/')) }
                    HomeItemType.FOLDER -> {
                        layout.folders[item.refId?.toLongOrNull() ?: -1]?.appKeys?.forEach { add(it.substringBefore('/')) }
                    }
                    else -> Unit
                }
            }
        }
        layout.dock.forEach { add(it.appKey.substringBefore('/')) }
    }

    fun refreshRuntimeState() {
        val permissions = permissionRepository.current()
        permissionState.value = permissions
        hasUsage.value = permissions.hasUsageAccess
        if (permissions.hasUsageAccess) {
            viewModelScope.launch { usageStatsRepository.refresh(force = true) }
        }
        weatherRepository.reloadCache()
        val prefs = prefsFlow.value
        if (prefs.weatherEnabled && prefs.weatherCity.isNotBlank()) {
            val now = System.currentTimeMillis()
            if (prefs.weatherCity != lastWeatherCity || now - lastWeatherRefreshAt > 15 * 60 * 1000L) {
                lastWeatherCity = prefs.weatherCity
                lastWeatherRefreshAt = now
                viewModelScope.launch { weatherRepository.refresh(prefs.weatherCity) }
            }
        }
    }

    fun onPageChanged(index: Int) {
        local.update { it.copy(currentPage = index) }
    }

    fun setEditMode(enabled: Boolean) {
        local.update { it.copy(editMode = enabled) }
    }

    /** Opens the swipe-up app drawer. It only shows over the first Home page, never over a layer. */
    fun openAppDrawer() {
        val current = uiState.value
        if (current.editMode || current.openFolderId != null || current.currentPage != 0) return
        local.update { it.copy(drawerOpen = true) }
    }

    fun closeAppDrawer() {
        local.update { it.copy(drawerOpen = false) }
    }

    fun openFolder(folderId: Long) {
        local.update { it.copy(openFolderId = folderId) }
    }

    fun closeFolder() {
        local.update { it.copy(openFolderId = null) }
    }

    fun openWidgetPicker() {
        val pageId = uiState.value.currentPageItems?.page?.id ?: return
        local.update { it.copy(widgetPickerPageId = pageId) }
    }

    fun closeWidgetPicker() {
        local.update { it.copy(widgetPickerPageId = null) }
    }

    fun consumeMessage() {
        local.update { it.copy(message = null) }
    }

    private fun postMessage(text: String) {
        local.update { it.copy(message = text) }
    }

    private fun pageById(pageId: Long): HomePageItems? = layoutFlow.value.pages.firstOrNull { it.page.id == pageId }

    private fun saveItems(page: HomePageItems, items: List<HomeItem>) {
        viewModelScope.launch {
            homeRepository.savePageItems(page.page.id, items.map { it.toDraft() })
        }
    }

    private fun HomeItem.toDraft() = HomeItemDraft(
        type = type,
        refId = refId,
        widgetId = widgetId,
        colSpan = colSpan,
        rowSpan = rowSpan,
    )

    fun launchApp(appKey: String) {
        if (appRepository.launchApp(appKey)) {
            local.update { it.copy(openFolderId = null, drawerOpen = false) }
        } else {
            postMessage("That app couldn't be opened. It may have been uninstalled.")
        }
    }

    fun launchPackage(packageName: String) {
        val app = appsFlow.value.firstOrNull { it.packageName == packageName }
        if (app != null) launchApp(app.appKey) else postMessage("That app couldn't be opened.")
    }

    fun reorderPage(pageId: Long, fromTile: Int, toTile: Int) {
        val page = pageById(pageId) ?: return
        val reordered = HomeLayoutOps.reorderTiles(page.items, fromTile, toTile)
        if (reordered == page.items) return
        saveItems(page, reordered)
    }

    fun moveItemToPage(itemId: Long, targetPageId: Long) {
        val layout = layoutFlow.value
        val source = layout.pages.firstOrNull { page -> page.items.any { it.id == itemId } } ?: return
        val target = layout.pages.firstOrNull { it.page.id == targetPageId } ?: return
        if (source.page.id == target.page.id) return
        val moving = source.items.firstOrNull { it.id == itemId } ?: return
        val sourceDrafts = source.items.filter { it.id != itemId }.map { it.toDraft() }
        val targetDrafts = target.items.map { it.toDraft() } + moving.toDraft()
        viewModelScope.launch {
            homeRepository.savePageItems(source.page.id, sourceDrafts)
            homeRepository.savePageItems(target.page.id, targetDrafts)
            postMessage("Moved to page ${target.page.index + 1}")
        }
    }

    fun removeItem(itemId: Long) {
        viewModelScope.launch { homeRepository.removeItem(itemId) }
    }

    fun removeWidget(appWidgetId: Int) {
        viewModelScope.launch {
            homeRepository.removeWidget(appWidgetId)
            widgetHostManager.deleteWidget(appWidgetId)
            postMessage("Widget removed")
        }
    }

    fun toggleWidgetWidth(itemId: Long, columns: Int) {
        val page = layoutFlow.value.pages.firstOrNull { page -> page.items.any { it.id == itemId } } ?: return
        val updated = HomeLayoutOps.toggleWidgetWidth(page.items, itemId, columns)
        if (updated != page.items) saveItems(page, updated)
    }

    fun toggleWidgetHeight(itemId: Long) {
        val page = layoutFlow.value.pages.firstOrNull { page -> page.items.any { it.id == itemId } } ?: return
        val updated = HomeLayoutOps.toggleWidgetHeight(page.items, itemId)
        if (updated != page.items) saveItems(page, updated)
    }

    fun moveWidget(itemId: Long, direction: Int) {
        val page = layoutFlow.value.pages.firstOrNull { page -> page.items.any { it.id == itemId } } ?: return
        val updated = HomeLayoutOps.moveWidget(page.items, itemId, direction)
        if (updated != page.items) saveItems(page, updated)
    }

    fun addAppToHome(app: InstalledApp) {
        val pageId = uiState.value.currentPageItems?.page?.id ?: return
        viewModelScope.launch {
            val added = homeRepository.addAppToPage(pageId, app.appKey)
            postMessage(if (added) "${app.label} added to this page" else "${app.label} is already on this page")
        }
    }

    fun addAppToOpenFolder(app: InstalledApp) {
        val folderId = uiState.value.openFolderId ?: return
        addAppToFolder(folderId, app)
    }

    fun addAppToFolder(folderId: Long, app: InstalledApp) {
        viewModelScope.launch {
            val added = homeRepository.addAppToFolder(folderId, app.appKey)
            postMessage(if (added) "${app.label} added to the folder" else "${app.label} is already in this folder")
        }
    }

    fun removeAppFromFolder(folderId: Long, appKey: String) {
        viewModelScope.launch { homeRepository.removeAppFromFolder(folderId, appKey) }
    }

    fun removeFromHome(appKey: String) {
        val pagesWithApp = layoutFlow.value.pages.filter { page ->
            page.items.any { it.type == HomeItemType.APP && it.refId == appKey }
        }
        if (pagesWithApp.isEmpty()) return
        viewModelScope.launch {
            pagesWithApp.forEach { page ->
                homeRepository.savePageItems(
                    page.page.id,
                    page.items.filterNot { it.type == HomeItemType.APP && it.refId == appKey }.map { it.toDraft() },
                )
            }
            postMessage("Removed from Home. The app is still installed.")
        }
    }

    fun createFolder(appKeys: List<String>) {
        val page = uiState.value.currentPageItems ?: return
        if (appKeys.size < 2) {
            postMessage("Select at least two apps to create a folder.")
            return
        }
        val keys = appKeys.toSet()
        viewModelScope.launch {
            val remaining = page.items.filterNot { it.type == HomeItemType.APP && it.refId in keys }.map { it.toDraft() }
            homeRepository.savePageItems(page.page.id, remaining)
            val name = "Folder ${layoutFlow.value.folders.size + 1}"
            homeRepository.createFolder(
                name = name,
                style = FolderStyle.fromKey(prefsFlow.value.folderStyle),
                appKeys = appKeys,
                pageId = page.page.id,
            )
            postMessage("$name created")
        }
    }

    fun renameFolder(folderId: Long, name: String) {
        viewModelScope.launch {
            homeRepository.renameFolder(folderId, name.trim().ifEmpty { "Folder" })
        }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            homeRepository.deleteFolder(folderId)
            local.update { if (it.openFolderId == folderId) it.copy(openFolderId = null) else it }
            postMessage("Folder removed. Its apps stay installed.")
        }
    }

    fun addToDock(app: InstalledApp) {
        val current = layoutFlow.value.dock.map { it.appKey }
        if (app.appKey in current) {
            postMessage("${app.label} is already in the dock")
            return
        }
        if (current.size >= MAX_DOCK) {
            postMessage("The dock holds up to $MAX_DOCK apps. Remove one first.")
            return
        }
        viewModelScope.launch {
            homeRepository.saveDock(current + app.appKey)
            postMessage("${app.label} added to the dock")
        }
    }

    fun removeFromDock(appKey: String) {
        viewModelScope.launch {
            homeRepository.saveDock(layoutFlow.value.dock.map { it.appKey }.filterNot { it == appKey })
            postMessage("Removed from the dock")
        }
    }

    fun addPage() {
        viewModelScope.launch {
            homeRepository.addPage()
            val newIndex = layoutFlow.value.pages.size.coerceAtLeast(0)
            local.update { it.copy(currentPage = newIndex) }
            postMessage("New page added")
        }
    }

    fun removePage(pageId: Long) {
        viewModelScope.launch {
            val removed = homeRepository.removePage(pageId)
            if (removed) {
                val maxIndex = (layoutFlow.value.pages.size - 1).coerceAtLeast(0)
                local.update { it.copy(currentPage = it.currentPage.coerceIn(0, maxIndex)) }
                postMessage("Page removed")
            } else {
                postMessage("At least one page is required.")
            }
        }
    }

    fun movePage(pageId: Long, toIndex: Int) {
        viewModelScope.launch {
            homeRepository.movePage(pageId, toIndex)
            local.update { it.copy(currentPage = toIndex.coerceIn(0, (layoutFlow.value.pages.size - 1).coerceAtLeast(0))) }
        }
    }

    /** Checks device and app multi-window compatibility before anything is launched. */
    fun splitCapability(first: InstalledApp, second: InstalledApp): SplitCapability =
        splitScreenManager.capability(first.appKey, second.appKey)

    fun startSplitScreen(first: InstalledApp, second: InstalledApp) {
        when (splitScreenManager.launchSplit(first.appKey, second.appKey)) {
            SplitLaunchResult.FAILED -> postMessage("One of the selected apps could not be launched.")
            SplitLaunchResult.UNSUPPORTED -> postMessage(
                splitScreenManager.capability(first.appKey, second.appKey).message,
            )
            SplitLaunchResult.REQUESTED -> postMessage(
                "Asked Android to place ${first.label} and ${second.label} side by side. Whether they split depends on this device and the apps.",
            )
        }
    }

    fun openAppInfo(app: InstalledApp) {
        appRepository.openSystemSettings(appRepository.appDetailsIntent(app.packageName))
    }

    fun uninstallApp(app: InstalledApp) {
        appRepository.openSystemSettings(appRepository.uninstallIntent(app.packageName))
    }

    /**
     * Hides an app from Home, the app pages, Categories, search and suggestions without
     * uninstalling it. Restore it from Settings → Categories → Hidden apps.
     */
    fun hideApp(app: InstalledApp) {
        postMessage("${app.label} hidden. Restore it in Settings → Categories.")
        viewModelScope.launch {
            val current = com.andle.core.data.prefs.decodeAppKeyList(prefsFlow.value.hiddenApps)
            preferencesRepository.setHiddenApps(
                com.andle.core.data.prefs.encodeAppKeyList(current + app.appKey),
            )
        }
    }

    fun unhideApp(app: InstalledApp) {
        postMessage("${app.label} is visible again")
        viewModelScope.launch {
            val current = com.andle.core.data.prefs.decodeAppKeyList(prefsFlow.value.hiddenApps)
            preferencesRepository.setHiddenApps(
                com.andle.core.data.prefs.encodeAppKeyList(current - app.appKey),
            )
        }
    }

    private companion object {
        const val MAX_DOCK = 6
    }
}
