package com.andle.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.dynamicport.PortEvent
import com.andle.core.common.dynamicport.PortEventType
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.platform.dynamicport.DynamicPortRepository
import com.andle.platform.system.SystemControls
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DynamicPortUiState(
    val enabled: Boolean = true,
    val notificationPeek: Boolean = true,
    val events: List<PortEvent> = emptyList(),
    val expanded: Boolean = false,
) {
    val primary: PortEvent? get() = events.firstOrNull()
    val secondaryCount: Int get() = (events.size - 1).coerceAtLeast(0)
    val visible: Boolean get() = enabled && events.isNotEmpty()
}

@HiltViewModel
class DynamicPortViewModel @Inject constructor(
    private val repository: DynamicPortRepository,
    preferencesRepository: AndlePreferencesRepository,
    private val systemControls: SystemControls,
) : ViewModel() {

    private val expanded = MutableStateFlow(false)

    private val prefs = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AndlePreferences())

    private val liveEvents = repository.events
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state: StateFlow<DynamicPortUiState> = combine(prefs, liveEvents, expanded) { preferences, events, isExpanded ->
        val visibleEvents = when {
            !preferences.dynamicPortEnabled -> emptyList()
            preferences.dynamicPortNotificationPeek -> events
            else -> events.filterNot { it.type == PortEventType.NOTIFICATION }
        }
        DynamicPortUiState(
            enabled = preferences.dynamicPortEnabled,
            notificationPeek = preferences.dynamicPortNotificationPeek,
            events = visibleEvents,
            expanded = isExpanded && visibleEvents.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DynamicPortUiState())

    fun toggleExpanded() {
        expanded.value = !expanded.value
    }

    fun collapse() {
        expanded.value = false
    }

    fun toggleMedia() {
        repository.toggleMediaPlayback()
    }

    fun skipNext() {
        repository.skipNext()
    }

    fun toggleTimer() {
        repository.toggleTimer()
    }

    fun cancelTimer() {
        repository.cancelTimer()
    }

    fun toggleStopwatch() {
        repository.toggleStopwatch()
    }

    fun resetStopwatch() {
        repository.resetStopwatch()
    }

    fun startTimer(minutes: Int) {
        repository.startTimer(minutes)
    }

    /** Tapping an event opens whatever it belongs to: the notification, its app, or the right settings. */
    fun openEvent(event: PortEvent) {
        when (event.type) {
            PortEventType.NAVIGATION,
            PortEventType.NOTIFICATION,
            PortEventType.CALL,
            PortEventType.SCREEN_RECORDING,
            -> {
                val key = event.sourceKey
                val openedNotification = key != null && repository.openNotification(key)
                if (!openedNotification) event.packageName?.let { repository.openPackage(it) }
            }
            PortEventType.MEDIA -> event.packageName?.let { repository.openPackage(it) }
            PortEventType.HOTSPOT -> systemControls.openTetherSettings()
            PortEventType.CHARGING -> systemControls.openBatterySaverSettings()
            PortEventType.TIMER,
            PortEventType.STOPWATCH,
            PortEventType.UNLOCK,
            -> Unit
        }
    }
}
