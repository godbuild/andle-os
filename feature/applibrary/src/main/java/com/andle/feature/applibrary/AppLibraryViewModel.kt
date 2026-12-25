package com.andle.feature.applibrary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.AppUsageStat
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.suggestions.SuggestionEngine
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.repository.CategoryRepository
import com.andle.core.data.repository.HomeRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.apps.UsageStatsRepository
import com.andle.platform.system.PermissionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class CategoryGroup(val category: AppCategory, val apps: List<InstalledApp>)

data class AlphabetSection(val letter: Char, val apps: List<InstalledApp>)

data class AppLibraryUiState(
    val loaded: Boolean = false,
    val query: String = "",
    val selectedCategory: AppCategory? = null,
    val categoryApps: List<InstalledApp> = emptyList(),
    val groups: List<CategoryGroup> = emptyList(),
    val alphabetical: List<AlphabetSection> = emptyList(),
    val searchResults: List<InstalledApp> = emptyList(),
    val recentApps: List<InstalledApp> = emptyList(),
    val suggestions: List<InstalledApp> = emptyList(),
    val corrections: Map<String, AppCategory> = emptyMap(),
    val hasUsageAccess: Boolean = false,
    val prefs: AndlePreferences = AndlePreferences(),
)

@HiltViewModel
class AppLibraryViewModel @Inject constructor(
    val appRepository: AppRepository,
    private val categoryRepository: CategoryRepository,
    private val usageStatsRepository: UsageStatsRepository,
    private val preferencesRepository: AndlePreferencesRepository,
    private val homeRepository: HomeRepository,
    private val permissionRepository: PermissionRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<AppCategory?>(null)
    private val usage = MutableStateFlow<List<AppUsageStat>>(emptyList())
    private val hasUsage = MutableStateFlow(false)

    private val _messages = MutableStateFlow<String?>(null)
    val messages: StateFlow<String?> = _messages.asStateFlow()

    private val appsFlow = appRepository.installedApps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val correctionsFlow = categoryRepository.corrections.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    private val prefsFlow = preferencesRepository.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())

    val state: StateFlow<AppLibraryUiState> = combine(
        appsFlow,
        correctionsFlow,
        prefsFlow,
        combine(query, selectedCategory) { q, c -> q to c },
        combine(usage, hasUsage) { u, h -> u to h },
    ) { apps, corrections, prefs, queryAndCategory, usageAndAccess ->
        buildState(
            apps = apps,
            corrections = corrections,
            prefs = prefs,
            query = queryAndCategory.first,
            selected = queryAndCategory.second,
            usage = usageAndAccess.first,
            hasUsage = usageAndAccess.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppLibraryUiState())

    init {
        viewModelScope.launch {
            appsFlow.collect { apps ->
                if (apps.isNotEmpty()) {
                    categoryRepository.cacheAutoCategories(apps.map { it.packageName to it.category })
                }
            }
        }
        refreshUsage()
    }

    private fun buildState(
        apps: List<InstalledApp>,
        corrections: Map<String, AppCategory>,
        prefs: AndlePreferences,
        query: String,
        selected: AppCategory?,
        usage: List<AppUsageStat>,
        hasUsage: Boolean,
    ): AppLibraryUiState {
        val effective = apps.map { app ->
            val override = corrections[app.packageName]
            if (override != null) app.copy(category = override) else app
        }
        val trimmed = query.trim()
        val searchResults = if (trimmed.isEmpty()) {
            emptyList()
        } else {
            effective.filter { app ->
                app.label.contains(trimmed, ignoreCase = true) ||
                    (prefs.searchMatchesPackages && app.packageName.contains(trimmed, ignoreCase = true))
            }.sortedBy { it.label.lowercase() }
        }
        val groups = AppCategory.entries.mapNotNull { category ->
            val inCategory = effective.filter { it.category == category }.sortedBy { it.label.lowercase() }
            if (inCategory.isEmpty()) null else CategoryGroup(category, inCategory)
        }
        val alphabetical = effective
            .groupBy { it.label.firstOrNull()?.uppercaseChar() ?: '#' }
            .toSortedMap()
            .map { AlphabetSection(it.key, it.value.sortedBy { app -> app.label.lowercase() }) }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val recent = if (prefs.recentAppsEnabled && hasUsage) {
            SuggestionEngine.recentApps(effective, usage, 8)
        } else {
            emptyList()
        }
        val suggestions = if (prefs.suggestionsEnabled && hasUsage) {
            SuggestionEngine.suggest(effective, usage, hour, maxResults = 6)
        } else {
            emptyList()
        }
        return AppLibraryUiState(
            loaded = apps.isNotEmpty(),
            query = query,
            selectedCategory = selected,
            categoryApps = selected?.let { cat -> effective.filter { it.category == cat }.sortedBy { it.label.lowercase() } } ?: emptyList(),
            groups = groups,
            alphabetical = alphabetical,
            searchResults = searchResults,
            recentApps = recent,
            suggestions = suggestions,
            corrections = corrections,
            hasUsageAccess = hasUsage,
            prefs = prefs,
        )
    }

    fun setQuery(value: String) {
        query.value = value
        if (value.isNotBlank()) selectedCategory.value = null
    }

    fun selectCategory(category: AppCategory?) {
        selectedCategory.value = category
    }

    fun consumeMessage() {
        _messages.value = null
    }

    fun refreshUsage() {
        viewModelScope.launch {
            val allowed = usageStatsRepository.hasUsageAccess()
            hasUsage.value = allowed
            usage.value = if (allowed) usageStatsRepository.refresh() else emptyList()
        }
    }

    fun launch(app: InstalledApp) {
        if (!appRepository.launchApp(app.appKey)) {
            _messages.value = "Couldn't open ${app.label}. It may have been uninstalled."
        }
    }

    fun setCorrection(app: InstalledApp, category: AppCategory) {
        viewModelScope.launch {
            categoryRepository.setCorrection(app.packageName, category)
            _messages.value = "${app.label} moved to ${category.displayName}"
        }
    }

    fun clearCorrection(app: InstalledApp) {
        viewModelScope.launch {
            categoryRepository.clearCorrection(app.packageName)
            _messages.value = "${app.label} uses automatic grouping again"
        }
    }

    fun addToHome(app: InstalledApp) {
        viewModelScope.launch {
            val pageId = homeRepository.layout.first().pages.firstOrNull()?.page?.id
            if (pageId == null) {
                _messages.value = "Home screen is not ready yet."
                return@launch
            }
            val added = homeRepository.addAppToPage(pageId, app.appKey)
            _messages.value = if (added) "${app.label} added to Home" else "${app.label} is already on Home"
        }
    }

    fun openAppInfo(app: InstalledApp) {
        appRepository.openSystemSettings(appRepository.appDetailsIntent(app.packageName))
    }

    fun uninstall(app: InstalledApp) {
        appRepository.openSystemSettings(appRepository.uninstallIntent(app.packageName))
    }

    fun openUsageAccessSettings() {
        permissionRepository.openSystemScreen(permissionRepository.usageAccessIntent())
    }
}
