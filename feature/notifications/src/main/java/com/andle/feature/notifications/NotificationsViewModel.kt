package com.andle.feature.notifications

import androidx.lifecycle.ViewModel
import com.andle.core.common.model.PermissionState
import com.andle.platform.model.AndleNotification
import com.andle.platform.model.NotificationAction
import com.andle.platform.notifications.NotificationRepository
import com.andle.platform.system.PermissionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Backs the dedicated Notification Centre. Control Centre controls live in ControlCentreViewModel. */
@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository,
    private val permissionRepository: PermissionRepository,
) : ViewModel() {

    val notifications: StateFlow<List<AndleNotification>> = notificationRepository.notifications
    val history: StateFlow<List<AndleNotification>> = notificationRepository.history

    private val _permissions = MutableStateFlow(PermissionState())
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        _permissions.value = permissionRepository.current()
    }

    fun dismiss(key: String) = notificationRepository.dismiss(key)

    fun clearAll() = notificationRepository.clearAll()

    fun clearHistory() = notificationRepository.clearHistory()

    fun consumeMessage() {
        _message.value = null
    }

    /** Tapping a notification opens its own content intent, just like in the system shade. */
    fun activate(key: String) {
        if (!notificationRepository.activate(key)) {
            _message.value = "This notification doesn't have anything to open."
        }
    }

    fun sendAction(action: NotificationAction) {
        val intent = action.pendingIntent
        if (intent == null) {
            _message.value = "This notification action is not available."
            return
        }
        val result = runCatching { intent.send() }
        if (result.isFailure) {
            _message.value = "That notification action could not be triggered from Andle."
        }
    }

    fun openNotificationAccess() {
        permissionRepository.openSystemScreen(permissionRepository.notificationAccessIntent())
    }

    fun openWriteSettings() {
        permissionRepository.openSystemScreen(permissionRepository.writeSettingsIntent())
    }
}
