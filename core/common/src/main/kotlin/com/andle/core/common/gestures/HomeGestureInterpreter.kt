package com.andle.core.common.gestures

enum class HomeGesture {
    NONE,
    OPEN_NOTIFICATION_CENTRE,
    OPEN_CONTROL_CENTRE,
    GO_HOME,
    OPEN_APP_LIBRARY,
}

enum class BackAction { CLOSE_PANEL, CLOSE_FOLDER, EXIT_EDIT, GO_HOME_PAGE, NONE }

/** Everything the gesture rules need to know about the current launcher state. */
data class GestureContext(
    val currentPage: Int = 0,
    /** True while the Notification Centre or the Control Centre is open. */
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
 * Andle's on-Home gesture rules. Android owns system navigation (Back, Home, its own Recents
 * screen and edge gestures): Andle draws no navigation buttons and does not intercept edge
 * swipes. These rules only interpret swipes that happen on Andle's own Home surface:
 *
 * - swipe up on the Home page opens the App Library; when a layer is open it returns Home,
 * - swipe down from the top area opens the Control Centre (right half) or the Notification Centre (left half),
 * - Back comes from Android and closes the top-most Andle layer first.
 */
object HomeGestureInterpreter {
    const val SWIPE_UP_THRESHOLD_DP = 56f
    const val SWIPE_DOWN_THRESHOLD_DP = 48f
    const val PANEL_START_ZONE_DP = 160f

    fun onSwipeUp(context: GestureContext, distanceDp: Float): HomeGesture = when {
        distanceDp < SWIPE_UP_THRESHOLD_DP -> HomeGesture.NONE
        context.panelOpen || context.hasOpenLayer -> HomeGesture.GO_HOME
        else -> HomeGesture.OPEN_APP_LIBRARY
    }

    fun onSwipeDown(
        context: GestureContext,
        startYDp: Float,
        distanceDp: Float,
        fromRightHalf: Boolean = false,
    ): HomeGesture = when {
        distanceDp < SWIPE_DOWN_THRESHOLD_DP -> HomeGesture.NONE
        context.panelOpen || context.folderOpen -> HomeGesture.NONE
        startYDp > PANEL_START_ZONE_DP -> HomeGesture.NONE
        fromRightHalf -> HomeGesture.OPEN_CONTROL_CENTRE
        else -> HomeGesture.OPEN_NOTIFICATION_CENTRE
    }

    /** Back closes the top-most Andle layer before anything else. */
    fun backAction(context: GestureContext): BackAction = when {
        context.panelOpen -> BackAction.CLOSE_PANEL
        context.folderOpen -> BackAction.CLOSE_FOLDER
        context.editMode -> BackAction.EXIT_EDIT
        context.currentPage > 0 -> BackAction.GO_HOME_PAGE
        else -> BackAction.NONE
    }
}
