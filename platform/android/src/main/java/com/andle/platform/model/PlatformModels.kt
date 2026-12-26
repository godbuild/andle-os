package com.andle.platform.model

import android.app.PendingIntent
import com.andle.core.common.model.DockSide
import com.andle.core.common.notifications.ClearableNotification

data class SystemStatus(
    val timeMillis: Long = System.currentTimeMillis(),
    val batteryLevel: Int = 100,
    val isCharging: Boolean = false,
    /** True while the charger is connected (AC, USB, wireless or dock). */
    val plugged: Boolean = false,
    val powerSaveMode: Boolean = false,
    val wifiConnected: Boolean = false,
    val airplaneMode: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val mobileSignalLevel: Int? = null,
    val brightness: Int = 128,
    val autoRotate: Boolean = false,
    val volumeLevel: Int = 0,
    val volumeMax: Int = 15,
    /** True when the media stream is muted or at zero. */
    val muted: Boolean = true,
) {
    val lowBattery: Boolean get() = batteryLevel <= LOW_BATTERY_THRESHOLD && !isCharging

    companion object {
        const val LOW_BATTERY_THRESHOLD = 15
    }
}

enum class WeatherKind { CLEAR, PARTLY_CLOUDY, CLOUDY, RAIN, SNOW, STORM, FOG, UNKNOWN }

data class WeatherSnapshot(
    val city: String = "",
    val temperatureC: Double = Double.NaN,
    val feelsLikeC: Double = Double.NaN,
    val humidity: Int = 0,
    val windKph: Double = 0.0,
    val highC: Double = Double.NaN,
    val lowC: Double = Double.NaN,
    val kind: WeatherKind = WeatherKind.UNKNOWN,
    val description: String = "",
    val updatedAt: Long = 0L,
) {
    val isValid: Boolean get() = !temperatureC.isNaN()
}

data class NotificationAction(
    val title: String,
    val pendingIntent: PendingIntent?,
)

data class AndleNotification(
    override val key: String,
    val id: Int,
    override val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val bigText: String?,
    override val timestamp: Long,
    val isOngoing: Boolean,
    override val isClearable: Boolean,
    override val groupKey: String?,
    override val isGroupSummary: Boolean,
    val isMediaStyle: Boolean,
    val actions: List<NotificationAction>,
    val category: String? = null,
    val contentIntent: PendingIntent? = null,
) : ClearableNotification

data class SideDockConfig(
    val enabled: Boolean = false,
    val side: DockSide = DockSide.RIGHT,
    val opacityPercent: Int = 88,
    val widthDp: Int = 64,
    val handleVisible: Boolean = true,
    val handleHeightDp: Int = 56,
    val handleWidthDp: Int = 8,
    val edgeSensitivityDp: Int = 24,
    val autoHide: Boolean = true,
    val shortcuts: List<String> = emptyList(),
) {
    val handleAlpha: Float
        get() = com.andle.core.common.sidedock.SideDockRules.handleAlpha(handleVisible, autoHide)
}
