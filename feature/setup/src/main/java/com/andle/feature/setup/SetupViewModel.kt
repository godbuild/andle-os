package com.andle.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.PermissionState
import com.andle.core.common.model.ThemeMode
import com.andle.core.common.setup.SetupSteps
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.repository.HomeRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.system.PermissionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

const val SETUP_STEP_COUNT = 9

data class SetupUiState(
    val step: Int = 0,
    val prefs: AndlePreferences = AndlePreferences(),
    val permissions: PermissionState = PermissionState(),
    val apps: List<InstalledApp> = emptyList(),
    val dock: List<String> = emptyList(),
)

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val preferencesRepository: AndlePreferencesRepository,
    private val permissionRepository: PermissionRepository,
    private val homeRepository: HomeRepository,
    private val appRepository: AppRepository,
) : ViewModel() {

    private val step = MutableStateFlow(0)
    private val permissions = MutableStateFlow(PermissionState())

    private val prefsFlow = preferencesRepository.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())
    private val appsFlow = appRepository.installedApps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val layoutFlow = homeRepository.layout.stateIn(viewModelScope, SharingStarted.Eagerly, com.andle.core.common.model.HomeLayout())

    val state: StateFlow<SetupUiState> = combine(
        step,
        prefsFlow,
        permissions,
        appsFlow,
        layoutFlow,
    ) { currentStep, prefs, permissionState, apps, layout ->
        SetupUiState(
            step = SetupSteps.clamp(currentStep),
            prefs = prefs,
            permissions = permissionState,
            apps = apps,
            dock = layout.dock.map { it.appKey },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SetupUiState())

    init {
        viewModelScope.launch {
            val savedStep = preferencesRepository.preferences.first().setupStep
            step.value = SetupSteps.clamp(savedStep)
        }
        refreshPermissions()
    }

    fun refreshPermissions() {
        permissions.value = permissionRepository.current()
    }

    fun goTo(index: Int) {
        val target = SetupSteps.clamp(index)
        step.value = target
        viewModelScope.launch { preferencesRepository.setSetupStep(target) }
    }

    fun next() = goTo(SetupSteps.next(step.value))

    fun back(): Boolean {
        if (!SetupSteps.canGoBack(step.value)) return false
        goTo(SetupSteps.previous(step.value))
        return true
    }

    fun skipToEnd() {
        goTo(SetupSteps.lastIndex)
    }

    fun finish() {
        viewModelScope.launch {
            preferencesRepository.setSetupStep(SetupSteps.lastIndex)
            preferencesRepository.setSetupCompleted(true)
            preferencesRepository.setFirstLaunchDone(true)
        }
    }

    fun requestDefaultLauncher() = permissionRepository.openSystemScreen(permissionRepository.requestDefaultLauncherIntent())
    fun openNotificationAccess() = permissionRepository.openSystemScreen(permissionRepository.notificationAccessIntent())
    fun openOverlayAccess() = permissionRepository.openSystemScreen(permissionRepository.overlayIntent())
    fun openUsageAccess() = permissionRepository.openSystemScreen(permissionRepository.usageAccessIntent())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode.name) }
    }

    fun setAccent(paletteId: String) {
        viewModelScope.launch { preferencesRepository.setAccentId(paletteId) }
    }

    fun setNavigationMode(mode: String) {
        viewModelScope.launch { preferencesRepository.setNavigationMode(mode) }
    }

    fun setIconSize(value: Int) {
        viewModelScope.launch { preferencesRepository.setIconSize(value) }
    }

    fun setGridColumns(value: Int) {
        viewModelScope.launch { preferencesRepository.setGridColumns(value) }
    }

    fun setShowIconLabels(value: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowIconLabels(value) }
    }

    fun toggleDockApp(app: InstalledApp) {
        val current = layoutFlow.value.dock.map { it.appKey }
        val updated = when {
            app.appKey in current -> current - app.appKey
            current.size >= 6 -> current
            else -> current + app.appKey
        }
        if (updated == current) return
        viewModelScope.launch { homeRepository.saveDock(updated) }
    }
}
