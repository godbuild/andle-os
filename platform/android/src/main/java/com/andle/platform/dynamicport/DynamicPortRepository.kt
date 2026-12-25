package com.andle.platform.dynamicport

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.TetheringInterface
import android.net.TetheringManager
import android.os.Build
import android.os.SystemClock
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.andle.core.common.dynamicport.CountdownState
import com.andle.core.common.dynamicport.DynamicPortPlanner
import com.andle.core.common.dynamicport.PortEvent
import com.andle.core.common.dynamicport.PortEventType
import com.andle.core.common.dynamicport.StopwatchState
import com.andle.platform.R
import com.andle.platform.apps.AppRepository
import com.andle.platform.model.AndleNotification
import com.andle.platform.notifications.AndleNotificationListenerService
import com.andle.platform.notifications.NotificationRepository
import com.andle.platform.system.SystemStatusRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Collects the real, live activities the Dynamic Port displays. Nothing here is simulated:
 *
 * - charging  : BATTERY_CHANGED / POWER_CONNECTED broadcasts and BatteryManager,
 * - calls     : telephony call state when READ_PHONE_STATE is granted, otherwise AudioManager's
 *               audio mode (MODE_RINGTONE / MODE_IN_CALL / MODE_IN_COMMUNICATION) plus dialer
 *               notifications,
 * - media     : MediaSessionManager active sessions (media title, artist, play state) with
 *               transport controls; AudioManager.isMusicActive is the fallback signal,
 * - hotspot   : TetheringManager's onTetheredInterfacesChanged callback (Android 11+),
 * - navigation: Google Maps / Waze turn-by-turn notification (navigation category or ongoing),
 * - recording : the system screen-recorder notification,
 * - reminders : active notifications from installed apps, unlocked device (ACTION_USER_PRESENT),
 * - timer and stopwatch: Andle's own monotonic-clock timer/stopwatch, shown in the port and
 *               controlled from it.
 *
 * Android does not expose face-unlock events to third-party apps, so the unlock activity is the
 * real device-unlock signal (ACTION_USER_PRESENT) that fires after face, fingerprint or PIN unlock.
 */
@Singleton
class DynamicPortRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val notificationRepository: NotificationRepository,
    private val appRepository: AppRepository,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val timerState = MutableStateFlow(CountdownState())
    private val stopwatchState = MutableStateFlow(StopwatchState())

    @Volatile
    private var mediaController: MediaController? = null

    private val coreFlow: Flow<List<PortEvent>> = combine(
        chargingFlow(),
        callFlow(),
        hotspotFlow(),
        mediaFlow(),
    ) { charging, calls, hotspot, media -> charging + calls + hotspot + media }

    /** Every live port activity, already prioritised and with expired peeks removed. */
    val events: Flow<List<PortEvent>> = combine(
        coreFlow,
        notificationFlow(),
        unlockFlow(),
        tickerFlow(),
    ) { core, notifications, unlock, _ ->
        val now = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val merged = core + notifications + unlock
        val calls = merged.filter { it.type == PortEventType.CALL }
        val bestCall = calls.firstOrNull { it.sourceKey != null } ?: calls.firstOrNull()
        val rest = merged.filter { it.type != PortEventType.CALL }
        val withCall = if (bestCall != null) rest + bestCall else rest
        val withMedia = if (withCall.none { it.type == PortEventType.MEDIA }) {
            fallbackMediaEvent()?.let { withCall + it } ?: withCall
        } else {
            withCall
        }
        val owned = listOfNotNull(timerEvent(nowElapsed), stopwatchEvent(nowElapsed))
        DynamicPortPlanner.active(withMedia + owned, now)
    }

    // ------------------------------------------------------------------ actions

    /** Play/pause the active media session. Returns false when there is nothing to control. */
    fun toggleMediaPlayback(): Boolean {
        val controller = mediaController ?: return false
        val state = controller.playbackState?.state
        return runCatching {
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            true
        }.getOrDefault(false)
    }

    fun skipNext(): Boolean {
        val controller = mediaController ?: return false
        return runCatching { controller.transportControls.skipToNext(); true }.getOrDefault(false)
    }

    fun openNotification(key: String): Boolean = notificationRepository.activate(key)

    fun openPackage(packageName: String): Boolean = appRepository.launchPackage(packageName)

    fun startTimer(minutes: Int) {
        val duration = minutes.coerceIn(1, 180) * 60_000L
        timerState.value = CountdownState(
            totalMillis = duration,
            remainingAtPause = duration,
            running = true,
            startedAtElapsed = SystemClock.elapsedRealtime(),
            finished = false,
        )
    }

    fun toggleTimer() {
        val now = SystemClock.elapsedRealtime()
        val current = timerState.value
        if (current.totalMillis <= 0L) return
        timerState.value = if (current.running) {
            current.copy(running = false, remainingAtPause = current.remaining(now))
        } else {
            if (current.finished || current.remainingAtPause <= 0L) return
            current.copy(running = true, startedAtElapsed = now)
        }
    }

    fun cancelTimer() {
        timerState.value = CountdownState()
    }

    fun toggleStopwatch() {
        val now = SystemClock.elapsedRealtime()
        val current = stopwatchState.value
        stopwatchState.value = if (current.running) {
            current.copy(running = false, accumulatedMillis = current.elapsed(now))
        } else {
            current.copy(running = true, startedAtElapsed = now)
        }
    }

    fun resetStopwatch() {
        stopwatchState.value = StopwatchState()
    }

    // ------------------------------------------------------------------ sources

    private fun chargingFlow(): Flow<List<PortEvent>> = callbackFlow {
        fun emitState() {
            val status = SystemStatusRepository.readStatus(appContext)
            val event = if (status.plugged) {
                PortEvent(
                    id = "charging",
                    type = PortEventType.CHARGING,
                    title = if (status.isCharging) "Charging" else "Plugged in",
                    subtitle = DynamicPortPlanner.percent(status.batteryLevel),
                    timestamp = System.currentTimeMillis(),
                    progress = DynamicPortPlanner.batteryProgress(status.batteryLevel),
                )
            } else {
                null
            }
            trySend(listOfNotNull(event))
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = emitState()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        emitState()
        awaitClose { runCatching { appContext.unregisterReceiver(receiver) } }
    }

    @Suppress("DEPRECATION")
    private fun callFlow(): Flow<List<PortEvent>> = callbackFlow {
        val hasPhoneState = ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPhoneState) {
            val telephony = appContext.getSystemService(TelephonyManager::class.java)
            val listener = object : PhoneStateListener() {
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    val event = when (state) {
                        TelephonyManager.CALL_STATE_RINGING -> PortEvent(
                            id = "call",
                            type = PortEventType.CALL,
                            title = "Incoming call",
                            subtitle = phoneNumber?.takeIf { it.isNotBlank() } ?: "Calling",
                            timestamp = System.currentTimeMillis(),
                        )
                        TelephonyManager.CALL_STATE_OFFHOOK -> PortEvent(
                            id = "call",
                            type = PortEventType.CALL,
                            title = "On a call",
                            subtitle = phoneNumber?.takeIf { it.isNotBlank() } ?: "Call in progress",
                            timestamp = System.currentTimeMillis(),
                        )
                        else -> null
                    }
                    trySend(listOfNotNull(event))
                }
            }
            runCatching { telephony?.listen(listener, PhoneStateListener.LISTEN_CALL_STATE) }
            val initial = runCatching { telephony?.callState }.getOrDefault(TelephonyManager.CALL_STATE_IDLE)
            if (initial != TelephonyManager.CALL_STATE_IDLE) {
                trySend(
                    listOf(
                        PortEvent(
                            id = "call",
                            type = PortEventType.CALL,
                            title = if (initial == TelephonyManager.CALL_STATE_RINGING) "Incoming call" else "On a call",
                            subtitle = if (initial == TelephonyManager.CALL_STATE_RINGING) "Calling" else "Call in progress",
                            timestamp = System.currentTimeMillis(),
                        ),
                    ),
                )
            }
            awaitClose { runCatching { telephony?.listen(listener, PhoneStateListener.LISTEN_NONE) } }
        } else {
            // No phone-state permission: AudioManager's audio mode is still a genuine call signal.
            val audio = appContext.getSystemService(AudioManager::class.java)
            val pollJob = launch {
                while (isActive) {
                    trySend(listOfNotNull(audioModeEvent(audio?.mode)))
                    delay(1_500)
                }
            }
            awaitClose { pollJob.cancel() }
        }
    }

    private fun audioModeEvent(mode: Int?): PortEvent? = when (mode) {
        AudioManager.MODE_RINGTONE -> PortEvent(
            id = "call",
            type = PortEventType.CALL,
            title = "Incoming call",
            subtitle = "Calling",
            timestamp = System.currentTimeMillis(),
        )
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> PortEvent(
            id = "call",
            type = PortEventType.CALL,
            title = "On a call",
            subtitle = "Call in progress",
            timestamp = System.currentTimeMillis(),
        )
        else -> null
    }

    private fun hotspotFlow(): Flow<List<PortEvent>> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val manager = runCatching { appContext.getSystemService(TetheringManager::class.java) }.getOrNull()
        if (manager == null) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : TetheringManager.TetheringEventCallback {
            override fun onTetheredInterfacesChanged(interfaces: MutableSet<TetheringInterface>) {
                val wifi = interfaces.count { it.type == TetheringManager.TETHERING_WIFI }
                val event = if (interfaces.isNotEmpty()) {
                    PortEvent(
                        id = "hotspot",
                        type = PortEventType.HOTSPOT,
                        title = "Hotspot on",
                        subtitle = when {
                            wifi > 0 -> "Sharing Wi-Fi with nearby devices"
                            interfaces.size == 1 -> {
                                val name = runCatching { interfaces.first().getInterface() }.getOrNull().orEmpty()
                                "Tethering over ${name.ifBlank { "USB" }}"
                            }
                            else -> "${interfaces.size} tethered interfaces"
                        },
                        timestamp = System.currentTimeMillis(),
                    )
                } else {
                    null
                }
                trySend(listOfNotNull(event))
            }
        }
        val registered = runCatching {
            manager.registerTetheringEventCallback(appContext.mainExecutor, callback)
            true
        }.onFailure { Log.w(TAG, "Tethering events unavailable", it) }.getOrDefault(false)
        if (!registered) trySend(emptyList())
        awaitClose {
            if (registered) runCatching { manager.unregisterTetheringEventCallback(callback) }
        }
    }

    private fun mediaFlow(): Flow<List<PortEvent>> = callbackFlow {
        val sessionManager = appContext.getSystemService(MediaSessionManager::class.java)
        val component = ComponentName(appContext, AndleNotificationListenerService::class.java)
        if (sessionManager == null) {
            awaitClose { }
            return@callbackFlow
        }

        val observedSessions = mutableSetOf<Int>()
        var latestControllers: List<MediaController> = emptyList()

        fun choose(controllers: List<MediaController>?): MediaController? = controllers.orEmpty()
            .filter { controller ->
                val state = controller.playbackState?.state
                state != null && state != PlaybackState.STATE_NONE && state != PlaybackState.STATE_STOPPED
            }
            .let { active -> active.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: active.firstOrNull() }

        fun publish() {
            val chosen = choose(latestControllers)
            mediaController = chosen
            trySend(listOfNotNull(chosen?.toPortEvent()))
        }

        fun snapshot(controllers: List<MediaController>?) {
            latestControllers = controllers.orEmpty()
            latestControllers.forEach { controller ->
                val token = controller.sessionToken.hashCode()
                if (observedSessions.add(token)) {
                    controller.registerCallback(object : MediaController.Callback() {
                        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                        override fun onSessionDestroyed() = publish()
                    })
                }
            }
            publish()
        }

        val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers -> snapshot(controllers) }
        val registered = runCatching {
            sessionManager.addOnActiveSessionsChangedListener(listener, component)
            true
        }.onFailure { Log.w(TAG, "Media session listener needs notification access", it) }.getOrDefault(false)
        if (registered) {
            snapshot(runCatching { sessionManager.getActiveSessions(component) }.getOrNull())
        } else {
            trySend(emptyList())
        }
        awaitClose {
            if (registered) runCatching { sessionManager.removeOnActiveSessionsChangedListener(listener) }
            mediaController = null
            latestControllers = emptyList()
        }
    }

    private fun MediaController.toPortEvent(): PortEvent? {
        val state = playbackState?.state ?: return null
        val meta = metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: packageName?.let { appRepository.appLabel(it) }
            ?: "Media playing"
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: ""
        val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        return PortEvent(
            id = "media",
            type = PortEventType.MEDIA,
            title = title,
            subtitle = artist,
            packageName = packageName,
            timestamp = System.currentTimeMillis(),
            isPlaying = playing,
        )
    }

    /** Media signal when no MediaSession is exposed (e.g. notification access is off). */
    private fun fallbackMediaEvent(): PortEvent? {
        val audio = appContext.getSystemService(AudioManager::class.java) ?: return null
        val active = runCatching { audio.isMusicActive }.getOrDefault(false)
        if (!active) return null
        return PortEvent(
            id = "media",
            type = PortEventType.MEDIA,
            title = "Media playing",
            subtitle = "Open the app to control it",
            timestamp = System.currentTimeMillis(),
            isPlaying = true,
        )
    }

    private fun notificationFlow(): Flow<List<PortEvent>> = callbackFlow {
        fun map(list: List<AndleNotification>) {
            val now = System.currentTimeMillis()
            val visible = list.filter { it.packageName != appContext.packageName && !it.isGroupSummary }

            val navigation = visible.firstOrNull { NavigationRules.isNavigation(it) }
            val recording = visible.firstOrNull { NavigationRules.isScreenRecording(it) }
            val call = visible.firstOrNull { NavigationRules.isCall(it) }

            val peekable = visible.filter { item ->
                val fresh = now - item.timestamp <= DynamicPortPlanner.NOTIFICATION_PEEK_MILLIS
                fresh && !item.isOngoing && !NavigationRules.isNavigation(item) &&
                    !NavigationRules.isScreenRecording(item) && !NavigationRules.isCall(item) && !item.isMediaStyle
            }
            val newest = peekable.maxByOrNull { it.timestamp }

            val events = buildList {
                navigation?.let { item ->
                    add(
                        PortEvent(
                            id = "navigation",
                            type = PortEventType.NAVIGATION,
                            title = item.title,
                            subtitle = item.text,
                            packageName = item.packageName,
                            timestamp = now,
                            sourceKey = item.key,
                        ),
                    )
                }
                recording?.let { item ->
                    add(
                        PortEvent(
                            id = "recording",
                            type = PortEventType.SCREEN_RECORDING,
                            title = item.title.ifBlank { "Screen recording" },
                            subtitle = item.text.ifBlank { "Recording the screen" },
                            packageName = item.packageName,
                            timestamp = now,
                            sourceKey = item.key,
                        ),
                    )
                }
                call?.let { item ->
                    add(
                        PortEvent(
                            id = "call-notification",
                            type = PortEventType.CALL,
                            title = item.title.ifBlank { "Call" },
                            subtitle = item.text,
                            packageName = item.packageName,
                            timestamp = now,
                            sourceKey = item.key,
                        ),
                    )
                }
                newest?.let { item ->
                    add(
                        PortEvent(
                            id = "notification:${item.key}",
                            type = PortEventType.NOTIFICATION,
                            title = item.title,
                            subtitle = item.appLabel,
                            packageName = item.packageName,
                            timestamp = item.timestamp,
                            expiresAt = item.timestamp + DynamicPortPlanner.NOTIFICATION_PEEK_MILLIS,
                            count = peekable.size.coerceAtLeast(1),
                            sourceKey = item.key,
                        ),
                    )
                }
            }
            trySend(events)
        }
        val job = launch {
            notificationRepository.notifications.collect { list -> map(list) }
        }
        awaitClose { job.cancel() }
    }

    private fun unlockFlow(): Flow<List<PortEvent>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_USER_PRESENT -> {
                        val now = System.currentTimeMillis()
                        trySend(
                            listOf(
                                PortEvent(
                                    id = "unlock:$now",
                                    type = PortEventType.UNLOCK,
                                    title = "Unlocked",
                                    subtitle = "Welcome back",
                                    timestamp = now,
                                    expiresAt = now + DynamicPortPlanner.UNLOCK_PEEK_MILLIS,
                                ),
                            ),
                        )
                    }
                    Intent.ACTION_SCREEN_OFF -> trySend(emptyList())
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(emptyList())
        awaitClose { runCatching { appContext.unregisterReceiver(receiver) } }
    }

    /** Recomputed every second by the ticker so the countdown text always moves. */
    private fun timerEvent(nowElapsed: Long): PortEvent? {
        val state = timerState.value
        if (state.totalMillis <= 0L) return null
        val remaining = state.remaining(nowElapsed)
        if (state.running && remaining <= 0L && !state.finished) {
            timerState.value = state.copy(running = false, remainingAtPause = 0L, finished = true)
            notifyTimerFinished(state.totalMillis)
            return PortEvent(
                id = "timer-done",
                type = PortEventType.TIMER,
                title = "Timer finished",
                subtitle = DynamicPortPlanner.formatDuration(state.totalMillis),
                timestamp = System.currentTimeMillis(),
            )
        }
        if (state.finished) {
            return PortEvent(
                id = "timer-done",
                type = PortEventType.TIMER,
                title = "Timer finished",
                subtitle = DynamicPortPlanner.formatDuration(state.totalMillis),
                timestamp = System.currentTimeMillis(),
            )
        }
        return PortEvent(
            id = "timer",
            type = PortEventType.TIMER,
            title = if (state.running) "Timer" else "Timer paused",
            subtitle = DynamicPortPlanner.formatDuration(remaining),
            timestamp = state.startedAtElapsed,
            progress = DynamicPortPlanner.timerProgress(remaining, state.totalMillis),
        )
    }

    private fun stopwatchEvent(nowElapsed: Long): PortEvent? {
        val state = stopwatchState.value
        val elapsed = state.elapsed(nowElapsed)
        if (elapsed <= 0L && !state.running) return null
        return PortEvent(
            id = "stopwatch",
            type = PortEventType.STOPWATCH,
            title = if (state.running) "Stopwatch" else "Stopwatch paused",
            subtitle = DynamicPortPlanner.formatDuration(elapsed),
            timestamp = state.startedAtElapsed,
            progress = ((elapsed % 60_000L) / 60_000f),
        )
    }

    private fun tickerFlow(): Flow<List<PortEvent>> = flow {
        while (true) {
            emit(emptyList())
            delay(1_000)
        }
    }

    private fun notifyTimerFinished(totalMillis: Long) {
        runCatching {
            val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(TIMER_CHANNEL_ID, "Timer", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts when an Andle Dynamic Port timer finishes"
            }
            manager.createNotificationChannel(channel)
            val launchIntent = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
            val contentIntent = launchIntent?.let {
                PendingIntent.getActivity(
                    appContext,
                    TIMER_NOTIFICATION_ID,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val notification = NotificationCompat.Builder(appContext, TIMER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_andle)
                .setContentTitle("Timer finished")
                .setContentText("Your ${DynamicPortPlanner.formatDuration(totalMillis)} timer is done")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .apply { if (contentIntent != null) setContentIntent(contentIntent) }
                .build()
            NotificationManagerCompat.from(appContext).notify(TIMER_NOTIFICATION_ID, notification)
        }.onFailure { Log.w(TAG, "Could not post the timer notification", it) }
    }

    private companion object {
        const val TIMER_CHANNEL_ID = "andle_timer"
        const val TIMER_NOTIFICATION_ID = 4301
        const val TAG = "AndleDynamicPort"
    }
}

/** Pure-ish recognisers for the notifications the Dynamic Port treats specially. */
object NavigationRules {
    private val navigationPackages = setOf(
        "com.google.android.apps.maps",
        "com.waze",
        "com.garmin.android.apps.navlite",
        "com.mapfactor.navigator",
    )
    private val dialerPackages = setOf(
        "com.google.android.dialer",
        "com.android.dialer",
        "com.android.incallui",
        "com.samsung.android.dialer",
        "com.oneplus.dialer",
        "com.coloros.safecenter",
    )

    fun isNavigation(item: AndleNotification): Boolean {
        if (item.packageName !in navigationPackages) return false
        val category = item.category.orEmpty().lowercase()
        val haystack = "${item.title} ${item.text}".lowercase()
        return category == "navigation" ||
            item.isOngoing ||
            haystack.contains("navigation") ||
            haystack.contains("navigating") ||
            haystack.contains("turn")
    }

    fun isScreenRecording(item: AndleNotification): Boolean {
        val haystack = "${item.title} ${item.text}".lowercase()
        val looksLikeRecording = haystack.contains("screen record") ||
            haystack.contains("screen record") ||
            haystack.contains("screenrecorder") ||
            haystack.contains("recording screen") ||
            haystack.contains("screen cast") ||
            haystack.contains("screencast")
        if (!looksLikeRecording) return false
        return item.packageName.contains("systemui", ignoreCase = true) ||
            item.packageName.contains("screenrecord", ignoreCase = true) ||
            item.packageName.contains("screencast", ignoreCase = true) ||
            item.packageName.contains("screenrecorder", ignoreCase = true)
    }

    fun isCall(item: AndleNotification): Boolean {
        val category = item.category.orEmpty().lowercase()
        if (category == "call") return true
        val haystack = "${item.title} ${item.text}".lowercase()
        val looksLikeCall = haystack.contains("incoming call") ||
            haystack.contains("ongoing call") ||
            haystack.contains("call in progress") ||
            haystack.contains("on hold") ||
            haystack.contains("return to call")
        return looksLikeCall && item.packageName in dialerPackages
    }
}
