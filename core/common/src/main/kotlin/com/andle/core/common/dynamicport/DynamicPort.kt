package com.andle.core.common.dynamicport

import java.util.Locale

/**
 * The kinds of live activity the Dynamic Port can show. Every event comes from a real Android
 * signal (broadcast, audio session, telephony state, tethering callback or an active
 * notification); the port never invents events.
 *
 * The priority decides which event owns the compact pill when several are live at once.
 */
enum class PortEventType(val priority: Int, val transient: Boolean = false) {
    CALL(100),
    NAVIGATION(90),
    TIMER(80),
    STOPWATCH(70),
    MEDIA(60),
    SCREEN_RECORDING(55),
    HOTSPOT(50),
    UNLOCK(40, transient = true),
    NOTIFICATION(30, transient = true),
    CHARGING(20);

    companion object {
        fun fromKey(key: String): PortEventType = entries.firstOrNull { it.name == key } ?: NOTIFICATION
    }
}

/** A single, already-resolved port activity. Pure data so prioritisation is testable on the JVM. */
data class PortEvent(
    val id: String,
    val type: PortEventType,
    val title: String,
    val subtitle: String = "",
    val packageName: String? = null,
    val timestamp: Long = 0L,
    /** Time the event stops being transient; 0 for persistent events. */
    val expiresAt: Long = 0L,
    /** 0..1 fill for the compact pill (timer progress, battery, media position). */
    val progress: Float? = null,
    val isPlaying: Boolean = false,
    /** Number of notifications folded into a notification peek. */
    val count: Int = 1,
    /** Notification key for events that came from an active notification, so tapping can open it. */
    val sourceKey: String? = null,
) {
    val isTransient: Boolean get() = type.transient
}

enum class PortSize { IDLE, COMPACT, EXPANDED }

object DynamicPortPlanner {
    const val NOTIFICATION_PEEK_MILLIS = 4_500L
    const val UNLOCK_PEEK_MILLIS = 2_500L
    const val CHARGING_PEEK_MILLIS = 4_000L

    /** Persistent events first by priority, then transient peaks, newest first inside a priority. */
    fun prioritised(events: List<PortEvent>): List<PortEvent> =
        events.sortedWith(
            compareByDescending<PortEvent> { it.type.priority }
                .thenByDescending { it.timestamp },
        )

    fun primary(events: List<PortEvent>): PortEvent? = prioritised(events).firstOrNull()

    fun secondaryCount(events: List<PortEvent>): Int = (events.size - 1).coerceAtLeast(0)

    /**
     * The port is idle with nothing live; compact when anything is live or peeking; expanded only
     * while the user has it open and there is something to show.
     */
    fun size(events: List<PortEvent>, expanded: Boolean, now: Long): PortSize = when {
        events.isEmpty() -> PortSize.IDLE
        expanded -> PortSize.EXPANDED
        else -> PortSize.COMPACT
    }

    /** True while a transient event (notification, unlock, charging) is still inside its peek window. */
    fun isPeeking(events: List<PortEvent>, now: Long): Boolean =
        events.any { it.isTransient && it.expiresAt > now }

    /** Drops expired transient events; persistent events always stay. */
    fun active(events: List<PortEvent>, now: Long): List<PortEvent> =
        prioritised(events.filter { !it.isTransient || it.expiresAt > now })

    /** Compact pill shows the primary event, with a small "+N" when others wait behind it. */
    fun compactLabel(event: PortEvent): String = when (event.type) {
        PortEventType.CALL -> event.subtitle.ifBlank { event.title }
        PortEventType.NAVIGATION -> event.title
        PortEventType.TIMER, PortEventType.STOPWATCH -> event.subtitle.ifBlank { event.title }
        PortEventType.MEDIA -> event.title
        PortEventType.SCREEN_RECORDING -> "Recording"
        PortEventType.HOTSPOT -> "Hotspot"
        PortEventType.UNLOCK -> "Unlocked"
        PortEventType.NOTIFICATION -> event.title.ifBlank { event.subtitle }
        PortEventType.CHARGING -> event.title
    }

    /** mm:ss for stopwatch and timer, with hours added above 59:59. */
    fun formatDuration(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /** 0f..1f fraction of a countdown that has elapsed. */
    fun timerProgress(remainingMillis: Long, totalMillis: Long): Float {
        if (totalMillis <= 0L) return 0f
        val elapsed = totalMillis - remainingMillis.coerceIn(0L, totalMillis)
        return (elapsed.toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)
    }

    /** 0f..1f battery fill. */
    fun batteryProgress(level: Int): Float = level.coerceIn(0, 100) / 100f

    /** Percent text for the pill. */
    fun percent(level: Int): String = "${level.coerceIn(0, 100)}%"
}

/** A stopwatch that survives recomposition and configuration changes because it stores elapsed time. */
data class StopwatchState(
    val running: Boolean = false,
    val accumulatedMillis: Long = 0L,
    val startedAtElapsed: Long = 0L,
) {
    fun elapsed(nowElapsed: Long): Long = if (running) accumulatedMillis + (nowElapsed - startedAtElapsed).coerceAtLeast(0L) else accumulatedMillis
}

/** A countdown timer driven by the monotonic clock. */
data class CountdownState(
    val totalMillis: Long = 0L,
    val remainingAtPause: Long = 0L,
    val running: Boolean = false,
    val startedAtElapsed: Long = 0L,
    val finished: Boolean = false,
) {
    fun remaining(nowElapsed: Long): Long = when {
        finished -> 0L
        !running -> remainingAtPause.coerceAtLeast(0L)
        else -> (remainingAtPause - (nowElapsed - startedAtElapsed)).coerceAtLeast(0L)
    }
}
