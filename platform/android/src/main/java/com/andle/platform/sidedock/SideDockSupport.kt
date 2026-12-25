package com.andle.platform.sidedock

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.andle.core.common.model.DockSide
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
    shortcuts = decodeShortcutList(sideDockShortcuts),
)

@Singleton
class SideDockController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _running = MutableStateFlow(SideDockService.isRunning)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun start(): Boolean {
        if (!canDrawOverlays()) return false
        val intent = Intent(context, SideDockService::class.java).setAction(SideDockService.ACTION_START)
        val started = runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrDefault(false)
        if (started) _running.value = true
        return started
    }

    fun stop() {
        val intent = Intent(context, SideDockService::class.java).setAction(SideDockService.ACTION_STOP)
        runCatching { context.startService(intent) }
        _running.value = false
    }

    fun updateRunning(value: Boolean) {
        _running.value = value
    }
}
