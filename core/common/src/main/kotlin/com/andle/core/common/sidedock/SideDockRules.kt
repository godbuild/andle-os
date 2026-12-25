package com.andle.core.common.sidedock

enum class SideDockDirective { START, STOP, KEEP }

/**
 * Pure rules for the floating Side Dock. They keep permission handling honest: the dock never
 * runs without the user-granted overlay permission and stops as soon as it is revoked.
 */
object SideDockRules {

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

    /** How many shortcuts fit on the dock, clamped to 1..8. */
    fun maxShortcuts(
        screenHeightPx: Int,
        dockWidthDp: Int,
        density: Float,
        gapDp: Float = 10f,
        paddingDp: Float = 14f,
    ): Int {
        if (density <= 0f || screenHeightPx <= 0) return 1
        val maxHeight = (screenHeightPx * 0.72f).toInt()
        val iconSizePx = ((dockWidthDp - 24).coerceIn(36, 56) * density).toInt()
        val gapPx = (gapDp * density).toInt()
        val verticalPadding = (paddingDp * density).toInt()
        val perItem = (iconSizePx + gapPx).coerceAtLeast(1)
        return ((maxHeight - verticalPadding * 2 + gapPx).coerceAtLeast(0) / perItem).coerceIn(1, 8)
    }
}
