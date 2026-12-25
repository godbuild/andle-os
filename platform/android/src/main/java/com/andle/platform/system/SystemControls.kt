package com.andle.platform.system

import android.content.Context
import android.content.Intent
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Controls that Android allows a normal application to perform directly, plus the official
 * system panel/settings fallbacks for protected settings. Nothing here claims to replace the
 * system notification shade or protected system toggles.
 */
@Singleton
class SystemControls @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasWriteSettings(): Boolean = Settings.System.canWrite(context)

    fun setBrightness(value: Int): Boolean {
        if (!hasWriteSettings()) return false
        return runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(0, 255))
            true
        }.getOrDefault(false)
    }

    fun setAutoRotate(enabled: Boolean): Boolean {
        if (!hasWriteSettings()) return false
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (enabled) 1 else 0,
            )
            true
        }.getOrDefault(false)
    }

    fun openInternetPanel(): Boolean = start(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)

    fun openWifiPanel(): Boolean = start(Settings.Panel.ACTION_WIFI)

    fun openVolumePanel(): Boolean = start(Settings.Panel.ACTION_VOLUME)

    fun openNfcPanel(): Boolean = start(Settings.Panel.ACTION_NFC)

    fun openBluetoothSettings(): Boolean = start(Settings.ACTION_BLUETOOTH_SETTINGS)

    fun openAirplaneSettings(): Boolean = start(Settings.ACTION_AIRPLANE_MODE_SETTINGS)

    fun openMobileSettings(): Boolean = start(Settings.ACTION_WIRELESS_SETTINGS)

    fun openDeviceSettings(): Boolean = start(Settings.ACTION_SETTINGS)

    fun openDisplaySettings(): Boolean = start(Settings.ACTION_DISPLAY_SETTINGS)

    fun openSoundSettings(): Boolean = start(Settings.ACTION_SOUND_SETTINGS)

    fun openNotificationSettings(): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openHomeSettings(): Boolean = start(Settings.ACTION_HOME_SETTINGS)

    private fun start(action: String): Boolean = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
