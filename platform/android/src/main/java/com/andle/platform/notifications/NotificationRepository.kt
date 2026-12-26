package com.andle.platform.notifications

import com.andle.core.common.notifications.NotificationClearPlan
import com.andle.core.common.notifications.NotificationDismissGuard
import com.andle.platform.model.AndleNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the currently active notifications in memory only. Contents are never written to disk
 * or sent anywhere; the listener service repopulates the list whenever it reconnects.
 *
 * Dismissals are mirrored to Android through NotificationListenerService.cancelNotification so a
 * dismissed notification also leaves the system shade, and a guard stops stale listener snapshots
 * from bringing it back before Android finishes removing it.
 */
@Singleton
class NotificationRepository @Inject constructor() {

    private val _notifications = MutableStateFlow<List<AndleNotification>>(emptyList())
    val notifications: StateFlow<List<AndleNotification>> = _notifications.asStateFlow()

    private val _history = MutableStateFlow<List<AndleNotification>>(emptyList())
    val history: StateFlow<List<AndleNotification>> = _history.asStateFlow()

    private val dismissGuard = NotificationDismissGuard()

    @Volatile
    private var listener: AndleNotificationListenerService? = null

    fun attachListener(service: AndleNotificationListenerService) {
        listener = service
    }

    fun detachListener(service: AndleNotificationListenerService) {
        if (listener === service) listener = null
    }

    /** Full snapshot from the listener. Dismissed postings are filtered until the app reposts. */
    fun update(items: List<AndleNotification>) {
        val visible = items.filterNot { dismissGuard.isSuppressed(it.key, it.timestamp) }
        _notifications.value = visible.sortedByDescending { it.timestamp }
    }

    /** A fresh posting from the originating app releases an older dismissal for the same key. */
    fun onPosted(key: String, postTime: Long) {
        dismissGuard.onPosted(key, postTime)
    }

    fun dismiss(key: String) {
        val items = _notifications.value
        val target = items.firstOrNull { it.key == key } ?: return
        if (!target.isClearable) return
        val keys = NotificationClearPlan.dismissKeys(items, key).ifEmpty { setOf(key) }
        val removed = items.filter { it.key in keys }
        rememberDismissed(removed)
        val cancelKeys = keys.filter { k -> items.any { it.key == k && it.isClearable } }
        listener?.cancelKeys(cancelKeys)
        _notifications.value = items.filterNot { it.key in keys }
    }

    fun clearAll() {
        val items = _notifications.value
        val keys = NotificationClearPlan.clearAllKeys(items)
        if (keys.isEmpty()) return
        rememberDismissed(items.filter { it.key in keys })
        listener?.cancelKeys(keys)
        _notifications.value = items.filterNot { it.key in keys }
    }

    fun clearHistory() {
        _history.value = emptyList()
    }

    /** Sends the notification's own content intent, e.g. when a row is tapped. */
    fun activate(key: String): Boolean {
        val target = _notifications.value.firstOrNull { it.key == key } ?: return false
        val intent = target.contentIntent ?: return false
        return runCatching { intent.send(); true }.getOrDefault(false)
    }

    private fun rememberDismissed(items: List<AndleNotification>) {
        if (items.isEmpty()) return
        dismissGuard.rememberDismissed(items.map { it.key }, items.associate { it.key to it.timestamp })
        _history.value = (items.map { it.copy(actions = emptyList()) } + _history.value)
            .distinctBy { it.key }
            .take(24)
    }
}
