package com.andle.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.PermissionState
import com.andle.platform.model.AndleNotification
import com.andle.platform.model.NotificationAction
import com.andle.platform.notifications.NotificationRepository
import com.andle.platform.system.PermissionRepository
import com.andle.platform.system.SystemControls
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository,
    private val permissionRepository: PermissionRepository,
    private val systemControls: SystemControls,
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

    fun setBrightness(value: Int) {
        if (!systemControls.setBrightness(value)) {
            _message.value = "Allow \"Modify system settings\" so Andle can change screen brightness."
        }
    }

    fun setAutoRotate(enabled: Boolean) {
        if (!systemControls.setAutoRotate(enabled)) {
            _message.value = "Allow \"Modify system settings\" so Andle can change auto-rotate."
            openWriteSettings()
        }
    }

    fun openInternetPanel() {
        if (!systemControls.openInternetPanel()) systemControls.openMobileSettings()
    }

    fun openBluetoothSettings() = systemControls.openBluetoothSettings()

    fun openAirplaneSettings() = systemControls.openAirplaneSettings()

    fun openVolumePanel() = systemControls.openVolumePanel()

    fun openMobileSettings() = systemControls.openMobileSettings()

    fun openDeviceSettings() = systemControls.openDeviceSettings()

    fun openBatterySettings() = systemControls.openDeviceSettings()
}
