package com.andle.feature.sidedock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.DockSide
import com.andle.core.common.model.InstalledApp
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.sidedock.SideDockController
import com.andle.platform.sidedock.decodeShortcutList
import com.andle.platform.sidedock.encodeShortcutList
import com.andle.platform.system.PermissionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SideDockUiState(
    val prefs: AndlePreferences = AndlePreferences(),
    val apps: List<InstalledApp> = emptyList(),
    val shortcuts: List<InstalledApp> = emptyList(),
    val running: Boolean = false,
    val overlayAllowed: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class SideDockViewModel @Inject constructor(
    private val preferencesRepository: AndlePreferencesRepository,
    private val appRepository: AppRepository,
    private val permissionRepository: PermissionRepository,
    private val sideDockController: SideDockController,
) : ViewModel() {

    private val overlayAllowed = MutableStateFlow(sideDockController.canDrawOverlays())
    private val message = MutableStateFlow<String?>(null)

    private val prefs = preferencesRepository.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())
    private val apps = appRepository.installedApps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<SideDockUiState> = combine(
        prefs,
        apps,
        sideDockController.running,
        overlayAllowed,
        message,
    ) { currentPrefs, allApps, running, overlay, currentMessage ->
        val byKey = allApps.associateBy { it.appKey }
        val shortcuts = decodeShortcutList(currentPrefs.sideDockShortcuts).mapNotNull { byKey[it] }
        SideDockUiState(
            prefs = currentPrefs,
            apps = allApps,
            shortcuts = shortcuts,
            running = running,
            overlayAllowed = overlay,
            message = currentMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SideDockUiState())

    init {
        viewModelScope.launch {
            prefs.collect { current -> syncService(current.sideDockEnabled) }
        }
    }

    private fun syncService(enabled: Boolean) {
        val allowed = sideDockController.canDrawOverlays()
        overlayAllowed.value = allowed
        when (com.andle.core.common.sidedock.SideDockRules.directive(enabled, allowed, sideDockController.running.value)) {
            com.andle.core.common.sidedock.SideDockDirective.START -> sideDockController.start()
            com.andle.core.common.sidedock.SideDockDirective.STOP -> sideDockController.stop()
            com.andle.core.common.sidedock.SideDockDirective.KEEP -> Unit
        }
    }

    fun refresh() {
        overlayAllowed.value = sideDockController.canDrawOverlays()
        syncService(prefs.value.sideDockEnabled)
    }

    fun consumeMessage() {
        message.value = null
    }

    fun openOverlaySettings() {
        permissionRepository.openSystemScreen(permissionRepository.overlayIntent())
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val allowed = sideDockController.canDrawOverlays()
            overlayAllowed.value = allowed
            if (enabled && !allowed) {
                message.value = "Grant \"Display over other apps\" first, then turn the Side Dock on."
                permissionRepository.openSystemScreen(permissionRepository.overlayIntent())
                return@launch
            }
            preferencesRepository.setSideDockEnabled(enabled)
            if (enabled) sideDockController.start() else sideDockController.stop()
        }
    }

    fun setSide(side: DockSide) {
        viewModelScope.launch { preferencesRepository.setSideDockSide(side.name) }
    }

    fun setOpacity(value: Int) {
        viewModelScope.launch { preferencesRepository.setSideDockOpacity(value) }
    }

    fun setWidth(value: Int) {
        viewModelScope.launch { preferencesRepository.setSideDockWidth(value) }
    }

    fun setHandleVisible(value: Boolean) {
        viewModelScope.launch { preferencesRepository.setSideDockHandleVisible(value) }
    }

    fun setHandleHeight(value: Int) {
        viewModelScope.launch { preferencesRepository.setSideDockHandleHeight(value) }
    }

    fun setHandleWidth(value: Int) {
        viewModelScope.launch { preferencesRepository.setSideDockHandleWidth(value) }
    }

    fun setEdgeSensitivity(value: Int) {
        viewModelScope.launch { preferencesRepository.setSideDockEdgeSensitivity(value) }
    }

    fun setAutoHide(value: Boolean) {
        viewModelScope.launch { preferencesRepository.setSideDockAutoHide(value) }
    }

    fun addShortcut(appKey: String) {
        updateShortcuts { list -> if (appKey !in list && list.size < MAX_SHORTCUTS) list.add(appKey) }
    }

    fun removeShortcut(appKey: String) {
        updateShortcuts { list -> list.remove(appKey) }
    }

    fun moveShortcut(index: Int, delta: Int) {
        updateShortcuts { list ->
            val target = index + delta
            if (index in list.indices && target in list.indices) {
                val item = list.removeAt(index)
                list.add(target, item)
            }
        }
    }

    private fun updateShortcuts(transform: (MutableList<String>) -> Unit) {
        val current = decodeShortcutList(prefs.value.sideDockShortcuts).toMutableList()
        transform(current)
        viewModelScope.launch {
            preferencesRepository.setSideDockShortcuts(encodeShortcutList(current.distinct()))
        }
    }

    private companion object {
        const val MAX_SHORTCUTS = 8
    }
}
