package com.andle.core.common.sidedock

enum class SideDockDirective { START, STOP, KEEP }

/**
 * Pure rules for the floating Side Dock. They keep permission handling honest: the dock never
 * runs without the user-granted overlay permission and stops as soon as it is revoked.
 *
 * Capacity rules:
 * - the dock holds at most [MAX_APPS] applications,
 * - four applications are visible at once and the plus button sits in the fifth slot,
 * - with 13 applications the plus button is the remaining (14th) slot,
 * - with 14 applications the plus button is hidden until an application is removed.
 */
object SideDockRules {

    const val MAX_APPS = 14
    const val DEFAULT_VISIBLE_APPS = 4
    /** Four application slots plus the plus-button slot: the dock's fixed height. */
    const val VISIBLE_SLOTS = DEFAULT_VISIBLE_APPS + 1

    fun directive(enabled: Boolean, overlayAllowed: Boolean, running: Boolean): SideDockDirective = when {
        enabled && overlayAllowed && !running -> SideDockDirective.START
        (!enabled || !overlayAllowed) && running -> SideDockDirective.STOP
        else -> SideDockDirective.KEEP
    }

    /** Invisible but tappable when hidden; dimmed when automatic hiding is on. */
    fun handleAlpha(handleVisible: Boolean, autoHide: Boolean): Float = when {
        !handleVisible -> 0f
        autoHide -> 0.55f
        else -> 1f
    }

    /** True while another application may be added to the dock. */
    fun canAdd(appCount: Int): Boolean = appCount < MAX_APPS

    /** The plus button is shown while there is room for another application. */
    fun showsPlusButton(appCount: Int): Boolean = appCount < MAX_APPS

    /** Zero-based slot that holds the plus button, or -1 when it is hidden. */
    fun plusSlot(appCount: Int): Int = if (showsPlusButton(appCount)) appCount.coerceAtLeast(0) else -1

    /** Applications plus the plus button when shown. */
    fun slotCount(appCount: Int): Int {
        val apps = appCount.coerceIn(0, MAX_APPS)
        return apps + if (showsPlusButton(apps)) 1 else 0
    }

    /** Slots visible without scrolling: at most four apps and the plus button in the fifth slot. */
    fun visibleSlots(slotCount: Int): Int = slotCount.coerceIn(0, VISIBLE_SLOTS)

    /** Returns the list with [key] appended, or null when it is a duplicate or the dock is full. */
    fun addApp(current: List<String>, key: String): List<String>? {
        if (key.isBlank() || key in current || current.size >= MAX_APPS) return null
        return current + key
    }

    fun removeApp(current: List<String>, key: String): List<String> = current.filterNot { it == key }

    /** Moves the application at [from] to [to]; out-of-range moves return the list unchanged. */
    fun moveApp(current: List<String>, from: Int, to: Int): List<String> {
        if (from !in current.indices || to !in current.indices || from == to) return current
        val moved = current.toMutableList()
        val item = moved.removeAt(from)
        moved.add(to, item)
        return moved
    }

    /** Highest number of icons that fit in the dock panel at once (never below the visible slots). */
    fun maxShortcuts(
        screenHeightPx: Int,
        dockWidthDp: Int,
        density: Float,
        gapDp: Float = 10f,
        paddingDp: Float = 14f,
    ): Int {
        if (density <= 0f || screenHeightPx <= 0) return VISIBLE_SLOTS
        val maxHeight = (screenHeightPx * 0.72f).toInt()
        val iconSizePx = ((dockWidthDp - 24).coerceIn(36, 56) * density).toInt()
        val gapPx = (gapDp * density).toInt()
        val verticalPadding = (paddingDp * density).toInt()
        val perItem = (iconSizePx + gapPx).coerceAtLeast(1)
        return ((maxHeight - verticalPadding * 2 + gapPx).coerceAtLeast(0) / perItem)
            .coerceIn(VISIBLE_SLOTS, MAX_APPS)
    }
}
