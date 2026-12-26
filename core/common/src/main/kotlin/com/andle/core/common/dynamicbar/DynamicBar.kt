package com.andle.core.common.dynamicbar

/**
 * One live activity shown in the Dynamic Bar around the front camera.
 *
 * The bar shows an icon on one side and a count, battery level or album art on the other; when
 * expanded it shows [detail]. Everything here is pure data so ordering, cycling and labels are
 * unit-testable on the JVM.
 */
enum class BarActivityKind(val priority: Int) {
    CALL(100),
    NAVIGATION(90),
    HOTSPOT(80),
    NOTIFICATIONS(70),
    MUSIC(60),
    CHARGING(20),
}

data class BarActivity(
    val id: String,
    val kind: BarActivityKind,
    val title: String,
    val subtitle: String = "",
    val detail: List<String> = emptyList(),
    /** Count shown on the opposite side (notifications from one app, connected hotspot devices). */
    val count: Int = 0,
    /** Short text shown on the opposite side when [count] is not the right thing to show. */
    val countLabel: String = "",
    val packageName: String? = null,
    val notificationKey: String? = null,
    val isPlaying: Boolean = false,
    /** 0f..1f (battery level for charging). */
    val progress: Float? = null,
    val updatedAt: Long = 0L,
)

/** Battery states the charging activity represents. */
enum class ChargingIndicator { NONE, LOW, CHARGING, PLUGGED, FULL }

object DynamicBarPlanner {
    /** How long one activity stays on the bar before switching to the next when several are live. */
    const val CYCLE_MILLIS = 4_200L
    /** An expanded bar collapses by itself after this long. */
    const val EXPANDED_RESET_MILLIS = 7_000L
    const val LOW_BATTERY_LEVEL = 15

    fun ordered(activities: List<BarActivity>): List<BarActivity> =
        activities.sortedWith(compareByDescending<BarActivity> { it.kind.priority }.thenByDescending { it.updatedAt })

    fun hasMultiple(activities: List<BarActivity>): Boolean = activities.size > 1

    /** Next activity id in priority order, wrapping around; null when nothing is live. */
    fun nextId(currentId: String?, activities: List<BarActivity>): String? {
        val ordered = ordered(activities)
        if (ordered.isEmpty()) return null
        val index = ordered.indexOfFirst { it.id == currentId }
        if (index == -1) return ordered.first().id
        return ordered[(index + 1) % ordered.size].id
    }

    /** The activity to draw: the chosen one when it is still live, otherwise the top-priority one. */
    fun current(currentId: String?, activities: List<BarActivity>): BarActivity? {
        val ordered = ordered(activities)
        return ordered.firstOrNull { it.id == currentId } ?: ordered.firstOrNull()
    }

    /** Text on the opposite side of the bar (count, battery level, or nothing). */
    fun rightLabel(activity: BarActivity): String = when (activity.kind) {
        BarActivityKind.NOTIFICATIONS -> if (activity.count > 1) activity.count.toString() else if (activity.count == 1) "1" else activity.countLabel
        BarActivityKind.HOTSPOT -> activity.countLabel.ifBlank { if (activity.count > 0) activity.count.toString() else "" }
        else -> activity.countLabel
    }

    /** Charging states: charging, fully charged, low battery, plugged in, or nothing. */
    fun chargingIndicator(
        level: Int,
        plugged: Boolean,
        charging: Boolean,
        full: Boolean = level >= 100,
    ): ChargingIndicator = when {
        plugged && (full || level >= 100) -> ChargingIndicator.FULL
        charging -> ChargingIndicator.CHARGING
        plugged -> ChargingIndicator.PLUGGED
        level <= LOW_BATTERY_LEVEL -> ChargingIndicator.LOW
        else -> ChargingIndicator.NONE
    }

    fun chargingTitle(indicator: ChargingIndicator): String = when (indicator) {
        ChargingIndicator.FULL -> "Fully charged"
        ChargingIndicator.CHARGING -> "Charging"
        ChargingIndicator.PLUGGED -> "Plugged in"
        ChargingIndicator.LOW -> "Battery low"
        ChargingIndicator.NONE -> ""
    }

    fun chargingLabel(indicator: ChargingIndicator, level: Int): String =
        if (indicator == ChargingIndicator.FULL) "100%" else "${level.coerceIn(0, 100)}%"

    fun percent(level: Int): String = "${level.coerceIn(0, 100)}%"

    /** Short label shown next to a notification icon when expanded. */
    fun notificationSummary(count: Int, appLabel: String): String =
        if (count == 1) "1 notification from $appLabel" else "$count notifications from $appLabel"
}
