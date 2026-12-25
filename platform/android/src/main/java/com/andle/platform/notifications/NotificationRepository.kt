package com.andle.platform.notifications

import com.andle.platform.model.AndleNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the currently active notifications in memory only. Contents are never written to disk
 * or sent anywhere; the listener service repopulates the list whenever it reconnects.
 */
@Singleton
class NotificationRepository @Inject constructor() {

    private val _notifications = MutableStateFlow<List<AndleNotification>>(emptyList())
    val notifications: StateFlow<List<AndleNotification>> = _notifications.asStateFlow()

    private val _history = MutableStateFlow<List<AndleNotification>>(emptyList())
    val history: StateFlow<List<AndleNotification>> = _history.asStateFlow()

    @Volatile
    private var listener: AndleNotificationListenerService? = null

    fun attachListener(service: AndleNotificationListenerService) {
        listener = service
    }

    fun detachListener(service: AndleNotificationListenerService) {
        if (listener === service) listener = null
    }

    fun update(items: List<AndleNotification>) {
        _notifications.value = items.sortedByDescending { it.timestamp }
    }

    fun dismiss(key: String) {
        val target = _notifications.value.firstOrNull { it.key == key } ?: return
        if (target.isClearable) {
            rememberDismissed(listOf(target))
            listener?.cancelByKey(key)
        }
        _notifications.value = _notifications.value.filterNot { it.key == key }
    }

    fun clearAll() {
        val clearable = _notifications.value.filter { it.isClearable }
        if (clearable.isEmpty()) return
        rememberDismissed(clearable)
        listener?.cancelAllClearable()
        _notifications.value = _notifications.value.filterNot { it.isClearable }
    }

    fun clearHistory() {
        _history.value = emptyList()
    }

    private fun rememberDismissed(items: List<AndleNotification>) {
        _history.value = (items.map { it.copy(actions = emptyList()) } + _history.value)
            .distinctBy { it.key }
            .take(24)
    }
}
