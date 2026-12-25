package com.andle.platform.system

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.andle.platform.model.SystemStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real device state used by Andle's status bar, Control Centre, Dynamic Port and battery widgets.
 *
 * Everything is read from Android: battery/charging broadcasts, `PowerManager` for power-saving,
 * `AudioManager` for the media stream, connectivity callbacks for Wi-Fi and mobile signal, and
 * content observers so brightness, auto-rotate and airplane changes made outside Andle show up
 * immediately instead of on the next unrelated refresh.
 */
@Singleton
class SystemStatusRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun statusFlow(): Flow<SystemStatus> = callbackFlow {
        val appContext = context.applicationContext
        fun emit() {
            runCatching { trySend(readStatus(appContext)) }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                emit()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            // Hidden framework broadcast sent by AudioService whenever a stream volume changes.
            addAction(ACTION_VOLUME_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val resolver = appContext.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                emit()
            }
        }
        // Brightness, auto-rotate and mobile-data style switches written outside Andle.
        val observed = listOf(
            Settings.System.SCREEN_BRIGHTNESS,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.ACCELEROMETER_ROTATION,
        )
        observed.forEach { name ->
            runCatching { resolver.registerContentObserver(Settings.System.getUriFor(name), false, observer) }
        }

        val connectivityManager = appContext.getSystemService(ConnectivityManager::class.java)
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { emit() }
            override fun onLost(network: Network) { emit() }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) { emit() }
        }
        runCatching { connectivityManager?.registerDefaultNetworkCallback(networkCallback) }

        emit()
        awaitClose {
            runCatching { appContext.unregisterReceiver(receiver) }
            runCatching { resolver.unregisterContentObserver(observer) }
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        }
    }

    companion object {
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

        /** Reads the current device state. Public so widgets and the Dynamic Port share one truth. */
        fun readStatus(context: Context): SystemStatus {
            val appContext = context.applicationContext
            val resolver = appContext.contentResolver
            val batteryIntent = runCatching {
                appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()

            val batteryManager = appContext.getSystemService(BatteryManager::class.java)
            val levelFromIntent = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val levelFromIntentPercent = if (levelFromIntent >= 0 && scale > 0) levelFromIntent * 100 / scale else -1
            val batteryLevel = if (levelFromIntentPercent >= 0) {
                levelFromIntentPercent
            } else {
                runCatching { batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0 }.getOrDefault(0)
            }.coerceIn(0, 100)

            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val pluggedFromIntent = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            val plugged = pluggedFromIntent != 0 || runCatching { batteryManager?.isCharging == true }.getOrDefault(false)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged

            val wifiConnected = runCatching {
                val cm = appContext.getSystemService(ConnectivityManager::class.java)
                val network = cm?.activeNetwork ?: return@runCatching false
                val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            }.getOrDefault(false)

            val airplane = runCatching {
                Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            }.getOrDefault(false)

            val bluetooth = runCatching {
                Settings.Global.getInt(resolver, Settings.Global.BLUETOOTH_ON, 0) == 1
            }.getOrDefault(false)

            val mobileSignal = runCatching {
                val tm = appContext.getSystemService(TelephonyManager::class.java) ?: return@runCatching null
                if (airplane) null else tm.signalStrength?.level
            }.getOrNull()

            val brightness = runCatching {
                Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            }.getOrDefault(128).coerceIn(0, 255)

            val autoRotate = runCatching {
                Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            }.getOrDefault(false)

            val powerSave = runCatching {
                appContext.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
            }.getOrDefault(false)

            val audio = appContext.getSystemService(AudioManager::class.java)
            val volumeLevel = runCatching { audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0 }.getOrDefault(0)
            val volumeMax = runCatching { audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15 }.getOrDefault(15).coerceAtLeast(1)
            val muted = runCatching {
                audio == null || audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
            }.getOrDefault(true)

            return SystemStatus(
                timeMillis = System.currentTimeMillis(),
                batteryLevel = batteryLevel,
                isCharging = charging,
                plugged = plugged,
                powerSaveMode = powerSave,
                wifiConnected = wifiConnected,
                airplaneMode = airplane,
                bluetoothEnabled = bluetooth,
                mobileSignalLevel = mobileSignal,
                brightness = brightness,
                autoRotate = autoRotate,
                volumeLevel = volumeLevel,
                volumeMax = volumeMax,
                muted = muted,
            )
        }
    }
}
