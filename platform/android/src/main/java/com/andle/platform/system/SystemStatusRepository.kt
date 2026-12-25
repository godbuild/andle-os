package com.andle.platform.system

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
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

/** Real device state used by Andle's own status bar, quick settings and battery widgets. */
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
            addAction(Settings.ACTION_DISPLAY_SETTINGS)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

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
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        }
    }

    private fun readStatus(context: Context): SystemStatus {
        val resolver = context.contentResolver
        val batteryManager = context.getSystemService(BatteryManager::class.java)
        val batteryLevel = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
        }.getOrDefault(0).coerceIn(0, 100)
        val charging = runCatching { batteryManager?.isCharging == true }.getOrDefault(false)

        val wifiConnected = runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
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
            val tm = context.getSystemService(TelephonyManager::class.java) ?: return@runCatching null
            if (airplane) null else tm.signalStrength?.level
        }.getOrNull()

        val brightness = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128)

        val autoRotate = runCatching {
            Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }.getOrDefault(false)

        return SystemStatus(
            timeMillis = System.currentTimeMillis(),
            batteryLevel = batteryLevel,
            isCharging = charging,
            wifiConnected = wifiConnected,
            airplaneMode = airplane,
            bluetoothEnabled = bluetooth,
            mobileSignalLevel = mobileSignal,
            brightness = brightness,
            autoRotate = autoRotate,
        )
    }
}
