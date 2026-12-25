package com.andle.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.PermissionState
import com.andle.platform.model.SystemStatus
import com.andle.platform.system.PermissionRepository
import com.andle.platform.system.SystemControls
import com.andle.platform.system.SystemStatusRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * State and actions for the Control Centre. Everything that can be changed directly on Android is
 * changed for real (brightness through WRITE_SETTINGS, media volume and mute through AudioManager,
 * auto-rotate through WRITE_SETTINGS); protected switches open Android's own panels.
 */
@HiltViewModel
class ControlCentreViewModel @Inject constructor(
    private val systemStatusRepository: SystemStatusRepository,
    private val systemControls: SystemControls,
    private val permissionRepository: PermissionRepository,
) : ViewModel() {

    val status: StateFlow<SystemStatus> = systemStatusRepository.statusFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SystemStatus())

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

    fun consumeMessage() {
        _message.value = null
    }

    fun setBrightness(value: Int) {
        if (!systemControls.setBrightness(value)) {
            _message.value = "Allow \"Modify system settings\" so Andle can change the real screen brightness."
        }
    }

    fun setVolume(value: Int) {
        if (!systemControls.setVolume(value)) {
            _message.value = "Android didn't allow the media volume to change on this device."
        }
    }

    fun setMuted(muted: Boolean) {
        if (!systemControls.setMuted(muted)) {
            _message.value = "Android didn't allow the media stream to be muted on this device."
        }
    }

    fun setAutoRotate(enabled: Boolean) {
        if (!systemControls.setAutoRotate(enabled)) {
            _message.value = "Allow \"Modify system settings\" so Andle can change auto-rotate."
            openWriteSettings()
        }
    }

    fun openWriteSettings() {
        permissionRepository.openSystemScreen(permissionRepository.writeSettingsIntent())
    }

    fun openInternetPanel() {
        if (!systemControls.openInternetPanel()) systemControls.openMobileSettings()
    }

    fun openBluetoothSettings() = systemControls.openBluetoothSettings()

    fun openAirplaneSettings() = systemControls.openAirplaneSettings()

    fun openMobileSettings() = systemControls.openMobileSettings()

    fun openTetherSettings() = systemControls.openTetherSettings()

    fun openBatterySaverSettings() = systemControls.openBatterySaverSettings()

    fun openSoundSettings() = systemControls.openSoundSettings()

    fun openDeviceSettings() = systemControls.openDeviceSettings()
}
