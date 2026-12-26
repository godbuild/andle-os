package com.andle.core.common.gestures

import kotlin.math.abs

enum class HomeGesture {
    NONE,
    GO_HOME,
    OPEN_APP_DRAWER,
}

enum class BackAction { CLOSE_DRAWER, CLOSE_PANEL, CLOSE_FOLDER, EXIT_EDIT, GO_HOME_PAGE, NONE }

/** Everything the gesture rules need to know about the current launcher state. */
data class GestureContext(
    val currentPage: Int = 0,
    /** Kept for source compatibility with callers; Andle no longer has its own panels. */
    val panelOpen: Boolean = false,
    val folderOpen: Boolean = false,
    val editMode: Boolean = false,
    /** True while the swipe-up app drawer is showing over Home. */
    val drawerOpen: Boolean = false,
) {
    /** No Andle layer is open and the first home page is showing. */
    val atRoot: Boolean
        get() = currentPage == 0 && !panelOpen && !folderOpen && !editMode && !drawerOpen

    /** Something can be closed or returned from. */
    val hasOpenLayer: Boolean
        get() = panelOpen || folderOpen || editMode || drawerOpen || currentPage > 0
}

/**
 * Andle's on-Home gesture rules. Android owns system navigation and the native notification
 * shade / Quick Settings: Andle does not intercept edge swipes or top-edge pull-downs, so the
 * native shade always opens. These rules only interpret swipes on Andle's own Home surface:
 *
 * - a swipe up on the first Home page opens the app drawer (as in 1.2.2); on any other page, or
 *   with a layer open, it returns to the first page,
 * - the two-finger upward swipe opens Conceal and is handled separately by the Home screen,
 * - Back closes the top-most Andle layer first.
 */
object HomeGestureInterpreter {
    const val SWIPE_UP_THRESHOLD_DP = 56f
    const val TWO_FINGER_SWIPE_UP_THRESHOLD_DP = 64f

    /**
     * True only for a genuinely upward swipe: it must have travelled at least as far up as it
     * travelled sideways. A horizontal page swipe that drifts upward never opens the drawer.
     */
    fun isUpwardSwipe(verticalDp: Float, horizontalDp: Float): Boolean =
        verticalDp > 0f && verticalDp >= abs(horizontalDp)

    fun onSwipeUp(context: GestureContext, distanceDp: Float): HomeGesture = when {
        distanceDp < SWIPE_UP_THRESHOLD_DP -> HomeGesture.NONE
        context.drawerOpen -> HomeGesture.NONE
        context.panelOpen || context.hasOpenLayer -> HomeGesture.GO_HOME
        else -> HomeGesture.OPEN_APP_DRAWER
    }

    /** True when a two-finger upward swipe is long enough to open Conceal. */
    fun isConcealSwipe(pointerCount: Int, distanceDp: Float): Boolean =
        pointerCount >= 2 && distanceDp >= TWO_FINGER_SWIPE_UP_THRESHOLD_DP

    /** Back closes the top-most Andle layer before anything else. */
    fun backAction(context: GestureContext): BackAction = when {
        context.drawerOpen -> BackAction.CLOSE_DRAWER
        context.panelOpen -> BackAction.CLOSE_PANEL
        context.folderOpen -> BackAction.CLOSE_FOLDER
        context.editMode -> BackAction.EXIT_EDIT
        context.currentPage > 0 -> BackAction.GO_HOME_PAGE
        else -> BackAction.NONE
    }
}
