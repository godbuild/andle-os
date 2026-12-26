package com.andle.platform.dynamicbar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.andle.core.common.dynamicbar.BarActivity
import com.andle.core.common.dynamicbar.BarActivityKind
import com.andle.core.common.dynamicbar.DynamicBarPlanner
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.platform.R
import com.andle.platform.apps.AppRepository
import com.andle.platform.dynamicport.DynamicPortRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Draws the Dynamic Bar around the front camera cutout over other applications using a
 * TYPE_APPLICATION_OVERLAY window. It requires the user-granted "Display over other apps"
 * permission and runs as a foreground service with a low-priority notification.
 *
 * The overlay window is only as large as the bar (or the expanded card), is NOT_FOCUSABLE and
 * NOT_TOUCH_MODAL, so touches anywhere else go to whatever is underneath and Android's native
 * notification shade, Quick Settings, Back gesture and keyboard keep working.
 */
@AndroidEntryPoint
class DynamicBarOverlayService : Service() {

    @Inject
    lateinit var preferencesRepository: AndlePreferencesRepository

    @Inject
    lateinit var dynamicBarRepository: DynamicBarRepository

    @Inject
    lateinit var dynamicPortRepository: DynamicPortRepository

    @Inject
    lateinit var appRepository: AppRepository

    @Inject
    lateinit var dynamicBarController: DynamicBarController

    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayView: DynamicBarOverlayView? = null
    private var params: WindowManager.LayoutParams? = null
    private var foregroundStarted = false
    private var destroyed = false

    private var cutout: Rect? = null
    private var activities: List<BarActivity> = emptyList()
    private var currentId: String? = null
    private var mediaArt: Bitmap? = null
    private var icons: Map<String, Bitmap?> = emptyMap()
    private var expanded = false
    private var density = 1f

    private val cycleRunnable = object : Runnable {
        override fun run() {
            if (destroyed || expanded || activities.size <= 1) return
            advance()
            mainHandler.postDelayed(this, DynamicBarPlanner.CYCLE_MILLIS)
        }
    }

    private val collapseRunnable = Runnable {
        if (!destroyed && expanded) overlayView?.setExpanded(false)
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        dynamicBarController.updateRunning(true)
        windowManager = getSystemService(WindowManager::class.java)
        density = resources.displayMetrics.density
        createChannel()
        cutout = readCutout()
        attachOverlay()
        if (cutout == null && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) probeCutout()

        scope.launch {
            preferencesRepository.preferences.collectLatest { prefs ->
                if (destroyed) return@collectLatest
                if (!prefs.dynamicPortEnabled || !Settings.canDrawOverlays(this@DynamicBarOverlayService)) {
                    stopSelf()
                }
            }
        }
        scope.launch {
            dynamicBarRepository.accentColor.collectLatest { color ->
                if (destroyed) return@collectLatest
                overlayView?.setAccent(color)
            }
        }
        scope.launch {
            combine(dynamicBarRepository.activities, dynamicBarRepository.mediaArtwork) { acts, art -> acts to art }
                .collectLatest { (acts, art) ->
                    if (destroyed) return@collectLatest
                    activities = acts
                    mediaArt = art
                    if (acts.none { it.id == currentId }) currentId = acts.firstOrNull()?.id
                    loadIcons(acts)
                    overlayView?.submit(acts, currentId, art, icons)
                    if (acts.size <= 1 && expanded) overlayView?.setExpanded(false)
                    restartCycle()
                }
        }
        scope.launch {
            dynamicPortRepository.mediaMeta.collectLatest { meta ->
                if (destroyed) return@collectLatest
                // Play state changes refresh the expanded card labels.
                overlayView?.submit(activities, currentId, mediaArt, icons)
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
            Log.e(TAG, "DynamicBarOverlayService could not enter the foreground; stopping", t)
            foregroundStarted = false
            false
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, DynamicBarOverlayService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_andle)
            .setContentTitle("Andle Dynamic Bar")
            .setContentText("Live activities around the front camera")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Turn off", stopPending)
            .build()
    }

    // ------------------------------------------------------------------ cutout and geometry

    private fun readCutout(): Rect? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return runCatching {
                val metrics = windowManager.currentWindowMetrics
                metrics.windowInsets.displayCutout?.boundingRects
                    ?.filter { it.width() > 0 && it.height() > 0 }
                    ?.minByOrNull { it.top }
            }.getOrNull()
        }
        return null
    }

    /** API 29 has no WindowMetrics, so a 1x1 invisible view reads the real cutout from its insets. */
    private fun probeCutout() {
        val probe = View(this)
        val probeParams = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        val added = runCatching { windowManager.addView(probe, probeParams); true }.getOrDefault(false)
        if (!added) return
        probe.post {
            val rect = runCatching {
                probe.rootWindowInsets?.displayCutout?.boundingRects
                    ?.filter { it.width() > 0 && it.height() > 0 }
                    ?.minByOrNull { it.top }
            }.getOrNull()
            runCatching { windowManager.removeView(probe) }
            if (rect != null && !destroyed) {
                cutout = rect
                applyBounds()
            }
        }
    }

    private fun barWidth(): Int {
        val rect = cutout
        val cutoutWidth = rect?.width() ?: (24f * density).toInt()
        return (cutoutWidth + 72f * density).toInt().coerceAtLeast((84f * density).toInt())
    }

    private fun barHeight(): Int {
        val rect = cutout
        val cutoutHeight = rect?.height() ?: (24f * density).toInt()
        return maxOf(cutoutHeight, (26f * density).toInt()) + (8f * density).toInt()
    }

    private fun barCenterX(): Int {
        val width = resources.displayMetrics.widthPixels
        return cutout?.centerX() ?: (width / 2)
    }

    private fun barTop(): Int = (cutout?.top ?: 0).coerceAtLeast(0)

    private fun expandedWidth(): Int = (330f * density).toInt().coerceAtLeast(barWidth())

    private fun attachOverlay() {
        if (destroyed || overlayView != null) return
        val view = DynamicBarOverlayView(this, object : DynamicBarOverlayView.Listener {
            override fun onBarTap() {
                val v = overlayView ?: return
                v.setExpanded(!v.isExpanded())
            }

            override fun onNextActivity() {
                advance()
            }

            override fun onAction(action: BarAction, activity: BarActivity) {
                perform(action, activity)
            }

            override fun onExpandedChanged(isExpanded: Boolean) {
                expanded = isExpanded
                mainHandler.removeCallbacks(collapseRunnable)
                if (isExpanded) {
                    mainHandler.postDelayed(collapseRunnable, DynamicBarPlanner.EXPANDED_RESET_MILLIS)
                }
                applyBounds()
                restartCycle()
            }
        })
        view.setGeometry(cutout?.width() ?: (24f * density).toInt(), cutout?.height() ?: (24f * density).toInt())
        view.submit(activities, currentId, mediaArt, icons)
        overlayView = view

        val width = if (expanded) expandedWidth() else barWidth()
        val layoutParams = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (barCenterX() - width / 2).coerceAtLeast(0)
            y = barTop()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                @Suppress("DEPRECATION")
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val added = runCatching {
            windowManager.addView(view, layoutParams)
            true
        }.onFailure { Log.e(TAG, "Dynamic Bar could not add its window", it) }.getOrDefault(false)
        if (added) {
            params = layoutParams
        } else {
            overlayView = null
            stopSelf()
        }
    }

    private fun applyBounds() {
        val view = overlayView ?: return
        val layoutParams = params ?: return
        if (destroyed) return
        val width = if (expanded) expandedWidth() else barWidth()
        layoutParams.width = width
        layoutParams.x = (barCenterX() - width / 2).coerceAtLeast(0)
        layoutParams.y = barTop()
        runCatching {
            windowManager.updateViewLayout(view, layoutParams)
        }.onFailure { Log.w(TAG, "Dynamic Bar window update skipped", it) }
        view.requestLayout()
        view.invalidate()
    }

    // ------------------------------------------------------------------ behaviour

    private fun advance() {
        val next = DynamicBarPlanner.nextId(currentId, activities) ?: return
        currentId = next
        overlayView?.submit(activities, currentId, mediaArt, icons)
    }

    private fun restartCycle() {
        mainHandler.removeCallbacks(cycleRunnable)
        if (!destroyed && !expanded && activities.size > 1) {
            mainHandler.postDelayed(cycleRunnable, DynamicBarPlanner.CYCLE_MILLIS)
        }
    }

    private fun perform(action: BarAction, activity: BarActivity) {
        when (action) {
            BarAction.PLAY_PAUSE -> dynamicPortRepository.toggleMediaPlayback()
            BarAction.NEXT -> dynamicPortRepository.skipNext()
            BarAction.PREVIOUS -> dynamicPortRepository.skipPrevious()
            BarAction.OPEN -> {
                val opened = activity.notificationKey?.let { dynamicPortRepository.openNotification(it) } == true ||
                    activity.packageName?.let { dynamicPortRepository.openPackage(it) } == true
                if (opened) overlayView?.setExpanded(false)
            }
            BarAction.OPEN_APP -> {
                val opened = activity.packageName?.let { appRepository.launchPackage(it) } == true ||
                    activity.notificationKey?.let { dynamicPortRepository.openNotification(it) } == true
                if (opened) overlayView?.setExpanded(false)
            }
            BarAction.HOTSPOT_SETTINGS -> {
                val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val tether = Intent("android.settings.TETHER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val target = runCatching { packageManager.resolveActivity(tether, 0) }.getOrNull()?.let { tether } ?: intent
                runCatching { startActivity(target) }.onFailure { Log.w(TAG, "Hotspot settings unavailable", it) }
                overlayView?.setExpanded(false)
            }
        }
        if (action == BarAction.PLAY_PAUSE || action == BarAction.NEXT || action == BarAction.PREVIOUS) {
            mainHandler.removeCallbacks(collapseRunnable)
            if (expanded) mainHandler.postDelayed(collapseRunnable, DynamicBarPlanner.EXPANDED_RESET_MILLIS)
        }
    }

    private fun loadIcons(list: List<BarActivity>) {
        val needed = list.filter { it.kind == BarActivityKind.NOTIFICATIONS }.mapNotNull { it.packageName }.distinct()
        val size = (18f * density).toInt().coerceAtLeast(24)
        val updated = icons.toMutableMap()
        var changed = false
        needed.forEach { pkg ->
            if (pkg !in updated) {
                val bitmap = runCatching {
                    appRepository.iconForPackage(pkg, size)?.asAndroidBitmap()?.let { source ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                            source.copy(Bitmap.Config.ARGB_8888, false)
                        } else {
                            source
                        }
                    }
                }.getOrNull()
                updated[pkg] = bitmap
                changed = true
            }
        }
        if (changed) icons = updated
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (destroyed) return
        density = resources.displayMetrics.density
        cutout = readCutout()
        overlayView?.setGeometry(cutout?.width() ?: (24f * density).toInt(), cutout?.height() ?: (24f * density).toInt())
        applyBounds()
    }

    override fun onDestroy() {
        destroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        overlayView?.let { view ->
            if (view.parent != null || view.isAttachedToWindow) {
                runCatching { windowManager.removeView(view) }.onFailure { Log.w(TAG, "Dynamic Bar remove failed", it) }
            }
        }
        overlayView = null
        params = null
        scope.cancel()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        foregroundStarted = false
        isRunning = false
        dynamicBarController.updateRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Dynamic Bar", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Keeps the Dynamic Bar available around the front camera"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.andle.platform.dynamicbar.START"
        const val ACTION_STOP = "com.andle.platform.dynamicbar.STOP"
        private const val CHANNEL_ID = "andle_dynamic_bar"
        private const val NOTIFICATION_ID = 4202
        private const val TAG = "AndleDynamicBar"

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
