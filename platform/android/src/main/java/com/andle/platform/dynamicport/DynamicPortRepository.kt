package com.andle.platform.dynamicport

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.TetheringInterface
import android.net.TetheringManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.andle.core.common.dynamicbar.DynamicBarPlanner
import com.andle.core.common.dynamicport.DynamicPortPlanner
import com.andle.core.common.dynamicport.PortEvent
import com.andle.core.common.dynamicport.PortEventType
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Collects the real, live activities the Dynamic Bar displays. Nothing here is simulated:
 *
 * - charging : BATTERY_CHANGED / power broadcasts and BatteryManager (charging, fully charged,
 *              low battery and plugged states),
 * - calls    : telephony call state when READ_PHONE_STATE is granted, otherwise AudioManager's
 *              audio mode plus dialer notifications,
 * - media    : MediaSessionManager active sessions (title, artist, album art, play state) with
 *              transport controls; AudioManager.isMusicActive is the fallback signal,
 * - hotspot  : TetheringManager's interface callback (Android 11+), with connected-device count
 *              when the Android build exposes it to apps,
 * - navigation: Google Maps / Waze turn-by-turn notification.
 *
 * Notification activity itself (icon + per-app count) is built by DynamicBarRepository directly
 * from the NotificationListenerService list, so clearing a notification in Android's shade
 * immediately lowers the count and a dismissed notification is never recreated.
 */
@Singleton
class DynamicPortRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val notificationRepository: NotificationRepository,
    private val appRepository: AppRepository,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var mediaController: MediaController? = null

    private val _mediaArtwork = MutableStateFlow<Bitmap?>(null)
    /** Album art of the active media session, or null when there is none. */
    val mediaArtwork: StateFlow<Bitmap?> = _mediaArtwork.asStateFlow()

    private val _mediaMeta = MutableStateFlow(MediaMeta())
    /** Title/artist/playing state of the active media session for the expanded bar. */
    val mediaMeta: StateFlow<MediaMeta> = _mediaMeta.asStateFlow()

    private val coreFlow: Flow<List<PortEvent>> = combine(
        chargingFlow(),
        callFlow(),
        hotspotFlow(),
        mediaFlow(),
    ) { charging, calls, hotspot, media -> charging + calls + hotspot + media }

    /** Every live activity, already prioritised and with expired peeks removed. */
    val events: Flow<List<PortEvent>> = combine(
        coreFlow,
        navigationFlow(),
    ) { core, navigation ->
        val merged = core + navigation
        val calls = merged.filter { it.type == PortEventType.CALL }
        val bestCall = calls.firstOrNull { it.sourceKey != null } ?: calls.firstOrNull()
        val rest = merged.filter { it.type != PortEventType.CALL }
        val withCall = if (bestCall != null) rest + bestCall else rest
        val withMedia = if (withCall.none { it.type == PortEventType.MEDIA && it.title != FALLBACK_MEDIA_TITLE }) {
            fallbackMediaEvent()?.let { withCall + it } ?: withCall
        } else {
            withCall
        }
        DynamicPortPlanner.active(withMedia, System.currentTimeMillis())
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

    fun skipPrevious(): Boolean {
        val controller = mediaController ?: return false
        return runCatching { controller.transportControls.skipToPrevious(); true }.getOrDefault(false)
    }

    fun openNotification(key: String): Boolean = notificationRepository.activate(key)

    fun openPackage(packageName: String): Boolean = appRepository.launchPackage(packageName)

    // ------------------------------------------------------------------ sources

    private fun chargingFlow(): Flow<List<PortEvent>> = callbackFlow {
        fun emitState() {
            val status = SystemStatusRepository.readStatus(appContext)
            val indicator = DynamicBarPlanner.chargingIndicator(
                level = status.batteryLevel,
                plugged = status.plugged,
                charging = status.isCharging,
            )
            val event = if (indicator == com.andle.core.common.dynamicbar.ChargingIndicator.NONE) {
                null
            } else {
                PortEvent(
                    id = "charging",
                    type = PortEventType.CHARGING,
                    title = DynamicBarPlanner.chargingTitle(indicator),
                    subtitle = DynamicBarPlanner.chargingLabel(indicator, status.batteryLevel),
                    timestamp = System.currentTimeMillis(),
                    progress = DynamicPortPlanner.batteryProgress(status.batteryLevel),
                    count = status.batteryLevel,
                )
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
            addAction(Intent.ACTION_BATTERY_OKAY)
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
                while (true) {
                    trySend(listOfNotNull(audioModeEvent(audio?.mode)))
                    kotlinx.coroutines.delay(1_500)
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
        var clients: Int = -1
        fun publish(interfaces: Set<TetheringInterface>) {
            if (interfaces.isEmpty()) {
                trySend(emptyList())
                return
            }
            val wifi = interfaces.count { it.type == TetheringManager.TETHERING_WIFI }
            val type = if (wifi > 0) "Wi-Fi hotspot" else "Tethering"
            trySend(
                listOf(
                    PortEvent(
                        id = "hotspot",
                        type = PortEventType.HOTSPOT,
                        title = "Hotspot on",
                        subtitle = type,
                        timestamp = System.currentTimeMillis(),
                        count = clients,
                    ),
                ),
            )
        }
        val callback = object : TetheringManager.TetheringEventCallback {
            override fun onTetheredInterfacesChanged(interfaces: MutableSet<TetheringInterface>) {
                publish(interfaces)
                HotspotClientCounter.request(appContext) { count -> clients = count }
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

    private fun navigationFlow(): Flow<List<PortEvent>> = callbackFlow {
        val job = launch {
            notificationRepository.notifications.collect { list ->
                val visible = list.filter { it.packageName != appContext.packageName && !it.isGroupSummary }
                val navigation = visible.firstOrNull { NavigationRules.isNavigation(it) }
                val call = visible.firstOrNull { NavigationRules.isCall(it) }
                val events = buildList {
                    navigation?.let { item ->
                        add(
                            PortEvent(
                                id = "navigation",
                                type = PortEventType.NAVIGATION,
                                title = item.title.ifBlank { "Navigation" },
                                subtitle = item.text,
                                packageName = item.packageName,
                                timestamp = System.currentTimeMillis(),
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
                                timestamp = System.currentTimeMillis(),
                                sourceKey = item.key,
                            ),
                        )
                    }
                }
                trySend(events)
            }
        }
        awaitClose { job.cancel() }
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
            if (chosen == null) {
                _mediaArtwork.value = null
                _mediaMeta.value = MediaMeta()
            } else {
                val meta = chosen.metadata
                _mediaArtwork.value = artworkFrom(meta)
                _mediaMeta.value = MediaMeta(
                    title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "",
                    artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "",
                    packageName = chosen.packageName,
                    isPlaying = chosen.playbackState?.state == PlaybackState.STATE_PLAYING ||
                        chosen.playbackState?.state == PlaybackState.STATE_BUFFERING,
                )
            }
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
            _mediaArtwork.value = null
            _mediaMeta.value = MediaMeta()
        }
    }

    private fun artworkFrom(meta: MediaMetadata?): Bitmap? {
        if (meta == null) return null
        val raw = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return null
        return runCatching {
            val size = 256
            val scale = size.toFloat() / raw.width.coerceAtLeast(1)
            val height = (raw.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, size, height, true)
        }.getOrNull()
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
            title = FALLBACK_MEDIA_TITLE,
            subtitle = "Open the app to control it",
            timestamp = System.currentTimeMillis(),
            isPlaying = true,
        )
    }

    private companion object {
        const val TAG = "AndleDynamicPort"
        const val FALLBACK_MEDIA_TITLE = "Media playing"
    }
}

/** Title, artist and play state of the active media session. */
data class MediaMeta(
    val title: String = "",
    val artist: String = "",
    val packageName: String? = null,
    val isPlaying: Boolean = false,
)

/**
 * Asks Android for the number of devices connected to the hotspot.
 *
 * The client list is a system API (`TetheringManager.requestConnectedClients`), so a normal app
 * only gets it on builds that leave the method reachable. When it is not available the callback
 * returns -1 and the bar shows the hotspot icon without inventing a device count.
 */
object HotspotClientCounter {
    fun request(context: Context, onResult: (Int) -> Unit) {
        val manager = runCatching { context.getSystemService(TetheringManager::class.java) }.getOrNull()
        if (manager == null) {
            onResult(-1)
            return
        }
        val invoked = runCatching {
            val listenerClass = Class.forName("android.net.TetheringManager\$ConnectedClientsListener")
            val proxy = java.lang.reflect.Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass),
            ) { _, method, args ->
                if (method.name == "onClients") {
                    val clients = args?.firstOrNull() as? Collection<*>
                    onResult(clients?.size ?: 0)
                }
                null
            }
            val method = TetheringManager::class.java.getMethod(
                "requestConnectedClients",
                java.util.concurrent.Executor::class.java,
                listenerClass,
            )
            method.invoke(manager, context.mainExecutor, proxy)
            true
        }.isSuccess
        if (!invoked) onResult(-1)
    }
}

/** Pure-ish recognisers for the notifications the Dynamic Bar treats specially. */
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
