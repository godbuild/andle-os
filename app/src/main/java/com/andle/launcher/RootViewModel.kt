package com.andle.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.platform.dynamicbar.DynamicBarController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    preferencesRepository: AndlePreferencesRepository,
    dynamicBarController: DynamicBarController,
) : ViewModel() {

    val prefs: StateFlow<AndlePreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())

    /** Null while preferences load, so first launch can route to the setup wizard. */
    val startDestination: StateFlow<String?> = preferencesRepository.preferences
        .map { prefs -> if (prefs.setupCompleted) Routes.HOME else Routes.SETUP }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** True while the Dynamic Bar overlay service is drawing over other apps. */
    val dynamicBarRunning: StateFlow<Boolean> = dynamicBarController.running

    private val _pendingRoute = MutableStateFlow<String?>(null)
    val pendingRoute: StateFlow<String?> = _pendingRoute.asStateFlow()

    /** Navigation requested from outside the Compose tree (e.g. the Side Dock plus button). */
    fun requestNavigation(route: String) {
        _pendingRoute.value = route
    }

    fun consumeNavigation() {
        _pendingRoute.value = null
    }
}

object Routes {
    const val HOME = "home"
    const val APP_LIBRARY = "applibrary"
    const val SETTINGS = "settings"
    const val SETTINGS_SECTION = "settings/{section}"
    const val SETUP = "setup"
    const val CONCEAL = "conceal"

    fun settingsSection(section: com.andle.feature.settings.SettingsSection): String = "settings/${section.name}"
}
