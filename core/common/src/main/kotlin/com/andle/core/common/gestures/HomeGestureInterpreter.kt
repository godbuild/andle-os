package com.andle.core.common.gestures

enum class HomeGesture {
    NONE,
    GO_HOME,
    OPEN_APP_LIBRARY,
}

enum class BackAction { CLOSE_PANEL, CLOSE_FOLDER, EXIT_EDIT, GO_HOME_PAGE, NONE }

/** Everything the gesture rules need to know about the current launcher state. */
data class GestureContext(
    val currentPage: Int = 0,
    /** Kept for source compatibility with callers; Andle no longer has its own panels. */
    val panelOpen: Boolean = false,
    val folderOpen: Boolean = false,
    val editMode: Boolean = false,
) {
    /** No Andle layer is open and the first home page is showing. */
    val atRoot: Boolean
        get() = currentPage == 0 && !panelOpen && !folderOpen && !editMode

    /** Something can be closed or returned from. */
    val hasOpenLayer: Boolean
        get() = panelOpen || folderOpen || editMode || currentPage > 0
}

/**
 * Andle's on-Home gesture rules. Android owns system navigation and the native notification
 * shade / Quick Settings: Andle does not intercept edge swipes or top-edge pull-downs, so the
 * native shade always opens. These rules only interpret swipes on Andle's own Home surface:
 *
 * - swipe up opens the App Library (the page after the app pages); with a layer open it returns Home,
 * - the two-finger upward swipe opens Conceal and is handled separately by the Home screen,
 * - Back comes from Android and closes the top-most Andle layer first.
 */
object HomeGestureInterpreter {
    const val SWIPE_UP_THRESHOLD_DP = 56f
    const val TWO_FINGER_SWIPE_UP_THRESHOLD_DP = 64f

    fun onSwipeUp(context: GestureContext, distanceDp: Float): HomeGesture = when {
        distanceDp < SWIPE_UP_THRESHOLD_DP -> HomeGesture.NONE
        context.panelOpen || context.hasOpenLayer -> HomeGesture.GO_HOME
        else -> HomeGesture.OPEN_APP_LIBRARY
    }

    /** True when a two-finger upward swipe is long enough to open Conceal. */
    fun isConcealSwipe(pointerCount: Int, distanceDp: Float): Boolean =
        pointerCount >= 2 && distanceDp >= TWO_FINGER_SWIPE_UP_THRESHOLD_DP

    /** Back closes the top-most Andle layer before anything else. */
    fun backAction(context: GestureContext): BackAction = when {
        context.panelOpen -> BackAction.CLOSE_PANEL
        context.folderOpen -> BackAction.CLOSE_FOLDER
        context.editMode -> BackAction.EXIT_EDIT
        context.currentPage > 0 -> BackAction.GO_HOME_PAGE
        else -> BackAction.NONE
    }
}
