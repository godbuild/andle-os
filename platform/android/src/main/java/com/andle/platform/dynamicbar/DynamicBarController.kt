package com.andle.platform.dynamicbar

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.andle.core.common.sidedock.SideDockDirective
import com.andle.core.common.sidedock.SideDockRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts and stops the Dynamic Bar overlay. It follows the same honest permission rules as the
 * Side Dock: the bar never runs without the user-granted "Display over other apps" permission and
 * stops as soon as that permission is revoked. Without the permission the bar still appears
 * inside Andle's own screens (Home, App Library, Settings).
 */
@Singleton
class DynamicBarController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _running = MutableStateFlow(DynamicBarOverlayService.isRunning)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun canDrawOverlays(): Boolean = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    fun start(): Boolean {
        if (!canDrawOverlays()) return false
        if (DynamicBarOverlayService.isRunning) {
            _running.value = true
            return true
        }
        val intent = Intent(context, DynamicBarOverlayService::class.java).setAction(DynamicBarOverlayService.ACTION_START)
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.onFailure {
            Log.w(TAG, "Android refused to start the Dynamic Bar service", it)
        }.getOrDefault(false)
    }

    fun stop() {
        val intent = Intent(context, DynamicBarOverlayService::class.java).setAction(DynamicBarOverlayService.ACTION_STOP)
        runCatching { context.startService(intent) }.onFailure {
            Log.w(TAG, "Android refused to stop the Dynamic Bar service", it)
        }
        _running.value = false
    }

    /** Applies the shared overlay rules: never run without overlay access, stop on revocation. */
    fun sync(enabled: Boolean) {
        when (SideDockRules.directive(enabled, canDrawOverlays(), DynamicBarOverlayService.isRunning)) {
            SideDockDirective.START -> start()
            SideDockDirective.STOP -> stop()
            SideDockDirective.KEEP -> Unit
        }
    }

    fun updateRunning(value: Boolean) {
        _running.value = value
    }

    private companion object {
        const val TAG = "AndleDynamicBar"
    }
}
