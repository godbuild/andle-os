package com.andle.core.common.dynamicport

/**
 * The kinds of live activity the Dynamic Bar can show. Every event comes from a real Android
 * signal (broadcast, audio session, telephony state, tethering callback or an active
 * notification); the bar never invents events.
 *
 * The priority decides which activity owns the bar first when several are live at once.
 */
enum class PortEventType(val priority: Int, val transient: Boolean = false) {
    CALL(100),
    NAVIGATION(90),
    MEDIA(60),
    HOTSPOT(50),
    NOTIFICATION(30, transient = true),
    CHARGING(20);

    companion object {
        fun fromKey(key: String): PortEventType = entries.firstOrNull { it.name == key } ?: NOTIFICATION
    }
}

/** A single, already-resolved live activity. Pure data so prioritisation is testable on the JVM. */
data class PortEvent(
    val id: String,
    val type: PortEventType,
    val title: String,
    val subtitle: String = "",
    val packageName: String? = null,
    val timestamp: Long = 0L,
    /** Time the event stops being transient; 0 for persistent events. */
    val expiresAt: Long = 0L,
    /** 0..1 fill for the compact bar (battery, media position). */
    val progress: Float? = null,
    val isPlaying: Boolean = false,
    /** Number of items folded into this event (notifications, connected hotspot devices). */
    val count: Int = 1,
    /** Notification key for events that came from an active notification, so tapping can open it. */
    val sourceKey: String? = null,
) {
    val isTransient: Boolean get() = type.transient
}

object DynamicPortPlanner {
    /** Persistent events first by priority, then newest first inside a priority. */
    fun prioritised(events: List<PortEvent>): List<PortEvent> =
        events.sortedWith(
            compareByDescending<PortEvent> { it.type.priority }
                .thenByDescending { it.timestamp },
        )

    fun primary(events: List<PortEvent>): PortEvent? = prioritised(events).firstOrNull()

    fun secondaryCount(events: List<PortEvent>): Int = (events.size - 1).coerceAtLeast(0)

    /** True while a transient event (notification peek) is still inside its peek window. */
    fun isPeeking(events: List<PortEvent>, now: Long): Boolean =
        events.any { it.isTransient && it.expiresAt > now }

    /** Drops expired transient events; persistent events always stay. */
    fun active(events: List<PortEvent>, now: Long): List<PortEvent> =
        prioritised(events.filter { !it.isTransient || it.expiresAt > now })

    /** 0f..1f battery fill. */
    fun batteryProgress(level: Int): Float = level.coerceIn(0, 100) / 100f

    /** Percent text for the bar. */
    fun percent(level: Int): String = "${level.coerceIn(0, 100)}%"
}
