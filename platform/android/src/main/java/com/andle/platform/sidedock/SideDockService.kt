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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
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
 *
 * Crash-hardening notes (see the platform README for the investigation):
 * - startForeground() is always attempted and failures stop the service immediately instead of
 *   being swallowed (a swallowed failure makes Android throw RemoteServiceException),
 * - every addView/removeView goes through guarded helpers that check attachment state and log,
 * - the outside-tap layer is non-focusable, so no focus is stolen from the app underneath and
 *   Android's Back gesture is never intercepted,
 * - dock views are removed after the touching frame completes (posted to the main looper), never
 *   inside the touch dispatch that is using them,
 * - a configuration change or preference edit can never attach a second handle or panel.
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var handleView: SideDockHandleView? = null
    private var panelView: SideDockPanelView? = null
    private var catcherView: SideDockCatcherView? = null
    private var config = SideDockConfig()
    private var appliedConfig: SideDockConfig? = null
    private var dockOpen = false
    private var foregroundStarted = false
    private var destroyed = false

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        sideDockController.updateRunning(true)
        windowManager = getSystemService(WindowManager::class.java)
        createChannel()
        scope.launch {
            preferencesRepository.preferences.collectLatest { prefs ->
                val updated = prefs.toSideDockConfig()
                if (destroyed) return@collectLatest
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
            stopSelf()
            return START_NOT_STICKY
        }
        if (!ensureForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    /**
     * Returns true only when the notification is really up. If Android refuses (for example a
     * background foreground-service start restriction or a missing type permission) the service
     * stops itself right away so the system never raises "did not call startForeground()".
     */
    private fun ensureForeground(): Boolean {
        if (foregroundStarted) return true
        if (destroyed) return false
        return try {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), serviceType)
            foregroundStarted = true
            true
        } catch (t: Throwable) {
            Log.e(TAG, "SideDockService could not enter the foreground; stopping", t)
            foregroundStarted = false
            false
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
        if (destroyed) return
        closeDock(animated = false)
        removeHandle()
        addHandle()
        appliedConfig = config
    }

    private fun addHandle() {
        if (destroyed || handleView != null) return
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
        if (safeAddView(handle, params, "handle")) {
            handleView = handle
        }
    }

    private fun removeHandle() {
        val handle = handleView ?: return
        handleView = null
        safeRemoveView(handle, "handle")
    }

    private fun openDock() {
        runCatching { openDockInternal() }.onFailure {
            // A dock that cannot open must never take the launcher down with it.
            Log.e(TAG, "Side Dock could not open; cleaning up", it)
            runCatching { closeDock(animated = false) }
        }
    }

    private fun openDockInternal() {
        if (destroyed || dockOpen) return
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission revoked; stopping Side Dock")
            stopSelf()
            return
        }
        val density = resources.displayMetrics.density
        val iconSizePx = ((config.widthDp - 24).coerceIn(36, 56) * density).toInt()
        // Up to 14 applications; the plus button is the last slot and is hidden at 14.
        val shortcutKeys = config.shortcuts.take(com.andle.core.common.sidedock.SideDockRules.MAX_APPS)
        val icons = shortcutKeys.map { key -> appRepository.iconFor(key, iconSizePx) }
        val panelWidth = (config.widthDp * density).toInt() + (8f * density).toInt()
        val sideGravity = if (config.side == DockSide.RIGHT) Gravity.END else Gravity.START

        // Non-focusable on purpose: never takes input focus, never intercepts Back.
        val catcher = SideDockCatcherView(this) { closeDock() }
        val catcherParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val panel = SideDockPanelView(
            context = this,
            config = config,
            icons = icons,
            onSelect = { index -> onShortcut(shortcutKeys, index) },
            onPlus = { openSideDockEditor() },
        )
        // The dock keeps its original dimensions whatever the application count: four visible
        // app slots plus the plus button; further apps scroll inside the same panel.
        val panelHeight = panel.fixedPanelHeight()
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

        if (!safeAddView(catcher, catcherParams, "catcher")) return
        if (!safeAddView(panel, panelParams, "panel")) {
            safeRemoveView(catcher, "catcher")
            return
        }

        catcherView = catcher
        panelView = panel
        dockOpen = true
        handleView?.visibility = View.INVISIBLE

        val direction = if (config.side == DockSide.RIGHT) 1f else -1f
        panel.translationX = panelWidth * direction
        panel.alpha = 0f
        runCatching {
            panel.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(220L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }.onFailure { Log.w(TAG, "Dock open animation skipped", it) }
    }

    private fun closeDock(animated: Boolean = true) {
        if (!dockOpen) return
        dockOpen = false
        val panel = panelView
        val catcher = catcherView
        panelView = null
        catcherView = null
        handleView?.visibility = View.VISIBLE
        if (catcher != null) safeRemoveView(catcher, "catcher")
        if (panel != null) {
            if (animated && !destroyed) {
                val direction = if (config.side == DockSide.RIGHT) 1f else -1f
                val endAction = Runnable { safeRemoveView(panel, "panel") }
                runCatching {
                    panel.animate()
                        .translationX(panel.width * direction)
                        .alpha(0f)
                        .setDuration(170L)
                        .withEndAction(endAction)
                        .start()
                }.onFailure {
                    Log.w(TAG, "Dock close animation skipped", it)
                    safeRemoveView(panel, "panel")
                }
            } else {
                safeRemoveView(panel, "panel")
            }
        }
    }

    private fun onShortcut(shortcutKeys: List<String>, index: Int) {
        val key = shortcutKeys.getOrNull(index) ?: return
        // Leave the panel's own touch dispatch before removing it from the window manager.
        mainHandler.post {
            if (destroyed) return@post
            closeDock(animated = false)
            appRepository.launchApp(key)
        }
    }

    /** The plus button opens Andle's own Side Dock editor (the Settings section). */
    private fun openSideDockEditor() {
        mainHandler.post {
            if (destroyed) return@post
            closeDock(animated = false)
            val editor = packageManager.getLaunchIntentForPackage(packageName) ?: return@post
            editor.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            editor.putExtra(EXTRA_OPEN_SIDE_DOCK, true)
            runCatching { startActivity(editor) }.onFailure { Log.w(TAG, "Could not open the Side Dock editor", it) }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (destroyed) return
        closeDock(animated = false)
        removeHandle()
        addHandle()
    }

    override fun onDestroy() {
        destroyed = true
        closeDock(animated = false)
        removeHandle()
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        foregroundStarted = false
        isRunning = false
        sideDockController.updateRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun safeAddView(view: View, params: WindowManager.LayoutParams, label: String): Boolean {
        if (destroyed) return false
        if (view.parent != null || view.isAttachedToWindow) {
            Log.w(TAG, "Side Dock $label already attached; skipping add")
            return true
        }
        return try {
            windowManager.addView(view, params)
            true
        } catch (t: Throwable) {
            // BadTokenException, SecurityException, IllegalStateException and friends: keep the
            // service alive and report instead of crashing the launcher.
            Log.e(TAG, "Side Dock could not add $label window", t)
            false
        }
    }

    private fun safeRemoveView(view: View, label: String) {
        if (view.parent == null && !view.isAttachedToWindow) return
        try {
            windowManager.removeView(view)
        } catch (t: Throwable) {
            Log.w(TAG, "Side Dock could not remove $label window", t)
        }
    }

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
        const val EXTRA_OPEN_SIDE_DOCK = "com.andle.platform.sidedock.OPEN_EDITOR"
        private const val CHANNEL_ID = "andle_side_dock"
        private const val NOTIFICATION_ID = 4201
        private const val TAG = "AndleSideDock"

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
