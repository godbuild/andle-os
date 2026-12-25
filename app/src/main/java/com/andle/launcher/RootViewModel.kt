package com.andle.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    preferencesRepository: AndlePreferencesRepository,
) : ViewModel() {

    val prefs: StateFlow<AndlePreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())

    /** Null while preferences load, so first launch can route to the setup wizard. */
    val startDestination: StateFlow<String?> = preferencesRepository.preferences
        .map { prefs -> if (prefs.setupCompleted) Routes.HOME else Routes.SETUP }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

object Routes {
    const val HOME = "home"
    const val APP_LIBRARY = "applibrary"
    const val SETTINGS = "settings"
    const val SETTINGS_SECTION = "settings/{section}"
    const val SETUP = "setup"

    fun settingsSection(section: com.andle.feature.settings.SettingsSection): String = "settings/${section.name}"
}
