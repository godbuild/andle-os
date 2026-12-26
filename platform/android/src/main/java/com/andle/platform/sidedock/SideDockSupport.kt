package com.andle.platform.sidedock

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.andle.core.common.model.DockSide
import com.andle.core.common.sidedock.SideDockDirective
import com.andle.core.common.sidedock.SideDockRules
import com.andle.core.data.prefs.AndlePreferences
import com.andle.platform.model.SideDockConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

fun encodeShortcutList(list: List<String>): String = JSONArray(list).toString()

fun decodeShortcutList(raw: String): List<String> =
    if (raw.isBlank()) {
        emptyList()
    } else {
        runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index -> array.optString(index).takeIf { it.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

fun AndlePreferences.toSideDockConfig(): SideDockConfig = SideDockConfig(
    enabled = sideDockEnabled,
    side = DockSide.fromKey(sideDockSide),
    opacityPercent = sideDockOpacity,
    widthDp = sideDockWidthDp,
    handleVisible = sideDockHandleVisible,
    handleHeightDp = sideDockHandleHeightDp,
    handleWidthDp = sideDockHandleWidthDp,
    edgeSensitivityDp = sideDockEdgeSensitivity,
    autoHide = sideDockAutoHide,
    shortcuts = decodeShortcutList(sideDockShortcuts)
        .filterNot { it in com.andle.core.data.prefs.decodeAppKeyList(hiddenApps) },
)

@Singleton
class SideDockController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _running = MutableStateFlow(SideDockService.isRunning)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun canDrawOverlays(): Boolean = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    /**
     * Starts the foreground service. Returns true only when Android accepted the start request;
     * the service reports its real state through [updateRunning], so a refused background start
     * never leaves the UI pretending the dock is running.
     */
    fun start(): Boolean {
        if (!canDrawOverlays()) return false
        if (SideDockService.isRunning) {
            _running.value = true
            return true
        }
        val intent = Intent(context, SideDockService::class.java).setAction(SideDockService.ACTION_START)
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.onFailure {
            Log.w(TAG, "Android refused to start the Side Dock service", it)
        }.getOrDefault(false)
    }

    fun stop() {
        val intent = Intent(context, SideDockService::class.java).setAction(SideDockService.ACTION_STOP)
        runCatching { context.startService(intent) }.onFailure {
            Log.w(TAG, "Android refused to stop the Side Dock service", it)
        }
        _running.value = false
    }

    /** Applies the shared Side Dock rules: never run without overlay access, stop on revocation. */
    fun sync(enabled: Boolean) {
        when (SideDockRules.directive(enabled, canDrawOverlays(), SideDockService.isRunning)) {
            SideDockDirective.START -> start()
            SideDockDirective.STOP -> stop()
            SideDockDirective.KEEP -> Unit
        }
    }

    fun updateRunning(value: Boolean) {
        _running.value = value
    }

    private companion object {
        const val TAG = "AndleSideDock"
    }
}
