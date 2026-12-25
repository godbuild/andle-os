package com.andle.platform.sidedock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.andle.core.common.model.DockSide
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.platform.R
import com.andle.platform.apps.AppRepository
import com.andle.platform.model.SideDockConfig
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Floating Side Dock shown over other applications through a legitimate
 * TYPE_APPLICATION_OVERLAY window. It requires the user-granted "Display over other apps"
 * permission and runs as a foreground service with a low-priority notification.
 */
@AndroidEntryPoint
class SideDockService : Service() {

    @Inject
    lateinit var preferencesRepository: AndlePreferencesRepository

    @Inject
    lateinit var appRepository: AppRepository

    @Inject
    lateinit var sideDockController: SideDockController

    private lateinit var windowManager: WindowManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var handleView: View? = null
    private var panelView: SideDockPanelView? = null
    private var catcherView: SideDockCatcherView? = null
    private var config = SideDockConfig()
    private var appliedConfig: SideDockConfig? = null
    private var dockOpen = false
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(WindowManager::class.java)
        createChannel()
        scope.launch {
            preferencesRepository.preferences.collectLatest { prefs ->
                val updated = prefs.toSideDockConfig()
                if (!updated.enabled || !Settings.canDrawOverlays(this@SideDockService)) {
                    stopSelf()
                    return@collectLatest
                }
                config = updated
                if (updated != appliedConfig) applyConfig()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        ensureForeground()
        return START_STICKY
    }

    private fun ensureForeground() {
        if (foregroundStarted) return
        foregroundStarted = true
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), serviceType)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, SideDockService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_andle)
            .setContentTitle("Andle Side Dock")
            .setContentText("Side Dock handle is active over other apps")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Turn off", stopPending)
            .build()
    }

    private fun applyConfig() {
        closeDock(animated = false)
        removeHandle()
        addHandle()
        appliedConfig = config
    }

    private fun addHandle() {
        val density = resources.displayMetrics.density
        val pillWidthPx = config.handleWidthDp * density
        val tapPadding = 16f * density
        val width = (pillWidthPx + tapPadding).toInt().coerceAtLeast((24f * density).toInt())
        val height = ((config.handleHeightDp + 24) * density).toInt()
        val handle = SideDockHandleView(
            context = this,
            side = config.side,
            handleWidthDp = config.handleWidthDp,
            handleHeightDp = config.handleHeightDp,
            onTap = { openDock() },
        )
        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = (if (config.side == DockSide.RIGHT) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
        }
        handle.alpha = config.handleAlpha
        runCatching { windowManager.addView(handle, params) }
        handleView = handle
    }

    private fun removeHandle() {
        handleView?.let { view -> runCatching { windowManager.removeView(view) } }
        handleView = null
    }

    private fun openDock() {
        if (dockOpen) return
        val density = resources.displayMetrics.density
        val screenHeight = screenHeightPx()
        val maxHeight = (screenHeight * 0.72f).toInt()
        val iconSizePx = ((config.widthDp - 24).coerceIn(36, 56) * density).toInt()
        val gapPx = (10f * density).toInt()
        val verticalPadding = (14f * density).toInt()
        val maxIcons = com.andle.core.common.sidedock.SideDockRules.maxShortcuts(screenHeight, config.widthDp, density)
        val shortcutKeys = config.shortcuts.take(maxIcons)
        val icons = shortcutKeys.map { key -> appRepository.iconFor(key, iconSizePx) }
        val panelHeight = (verticalPadding * 2 + icons.size.coerceAtLeast(1) * iconSizePx +
            (icons.size - 1).coerceAtLeast(0) * gapPx).coerceAtMost(maxHeight)
        val panelWidth = (config.widthDp * density).toInt() + (8f * density).toInt()
        val sideGravity = if (config.side == DockSide.RIGHT) Gravity.END else Gravity.START

        val catcher = SideDockCatcherView(this) { closeDock() }
        val catcherParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val panel = SideDockPanelView(this, config, icons) { index -> onShortcut(shortcutKeys, index) }
        val panelParams = WindowManager.LayoutParams(
            panelWidth,
            panelHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = sideGravity or Gravity.CENTER_VERTICAL
        }

        val addedCatcher = runCatching { windowManager.addView(catcher, catcherParams) }.isSuccess
        if (!addedCatcher) return
        catcher.requestFocus()
        val addedPanel = runCatching { windowManager.addView(panel, panelParams) }.isSuccess
        if (!addedPanel) {
            runCatching { windowManager.removeView(catcher) }
            return
        }

        catcherView = catcher
        panelView = panel
        dockOpen = true
        handleView?.visibility = View.INVISIBLE

        val direction = if (config.side == DockSide.RIGHT) 1f else -1f
        panel.translationX = panelWidth * direction
        panel.alpha = 0f
        panel.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun closeDock(animated: Boolean = true) {
        if (!dockOpen) return
        dockOpen = false
        val panel = panelView
        val catcher = catcherView
        panelView = null
        catcherView = null
        handleView?.visibility = View.VISIBLE
        if (catcher != null) runCatching { windowManager.removeView(catcher) }
        if (panel != null) {
            if (animated) {
                val direction = if (config.side == DockSide.RIGHT) 1f else -1f
                panel.animate()
                    .translationX(panel.width * direction)
                    .alpha(0f)
                    .setDuration(170L)
                    .withEndAction { runCatching { windowManager.removeView(panel) } }
                    .start()
            } else {
                runCatching { windowManager.removeView(panel) }
            }
        }
    }

    private fun onShortcut(shortcutKeys: List<String>, index: Int) {
        val key = shortcutKeys.getOrNull(index) ?: return
        closeDock(animated = false)
        appRepository.launchApp(key)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        closeDock(animated = false)
        removeHandle()
        addHandle()
    }

    override fun onDestroy() {
        closeDock(animated = false)
        removeHandle()
        scope.cancel()
        isRunning = false
        sideDockController.updateRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun screenHeightPx(): Int {
        val wm = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.currentWindowMetrics.bounds.height()
        } else {
            @Suppress("DEPRECATION")
            resources.displayMetrics.heightPixels
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Side Dock", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Keeps the Side Dock handle available over other apps"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.andle.platform.sidedock.START"
        const val ACTION_STOP = "com.andle.platform.sidedock.STOP"
        private const val CHANNEL_ID = "andle_side_dock"
        private const val NOTIFICATION_ID = 4201

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
