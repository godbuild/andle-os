package com.andle.core.common.gestures

import com.andle.core.common.model.DockSide

enum class HomeGesture { NONE, OPEN_PANEL, GO_HOME, OPEN_APP_LIBRARY, OPEN_RECENTS, BACK }

enum class BackAction { CLOSE_PANEL, CLOSE_RECENTS, CLOSE_FOLDER, EXIT_EDIT, GO_HOME_PAGE, NONE }

/** Everything the gesture rules need to know about the current launcher state. */
data class GestureContext(
    val currentPage: Int = 0,
    val panelOpen: Boolean = false,
    val recentsOpen: Boolean = false,
    val folderOpen: Boolean = false,
    val editMode: Boolean = false,
    val sideDockEnabled: Boolean = false,
    val sideDockSide: DockSide = DockSide.RIGHT,
) {
    /** No Andle layer is open and the first home page is showing. */
    val atRoot: Boolean
        get() = currentPage == 0 && !panelOpen && !recentsOpen && !folderOpen && !editMode

    /** Something can be closed or returned from. */
    val hasOpenLayer: Boolean
        get() = panelOpen || recentsOpen || folderOpen || editMode || currentPage > 0
}

/**
 * Andle gesture navigation rules:
 * - swipe up to go Home (App Library when already Home),
 * - swipe up and hold for Recents,
 * - swipe down from the top area for the Andle panel,
 * - inward swipe from a screen edge for Back, unless the Side Dock occupies that edge.
 */
object HomeGestureInterpreter {
    const val HOLD_MILLIS = 320L
    const val SWIPE_UP_THRESHOLD_DP = 56f
    const val SWIPE_DOWN_THRESHOLD_DP = 48f
    const val PANEL_START_ZONE_DP = 160f
    const val EDGE_ZONE_DP = 24f
    const val EDGE_SWIPE_THRESHOLD_DP = 40f

    fun onSwipeUp(context: GestureContext, distanceDp: Float, heldForMillis: Long): HomeGesture = when {
        distanceDp < SWIPE_UP_THRESHOLD_DP -> HomeGesture.NONE
        context.panelOpen || context.recentsOpen -> HomeGesture.GO_HOME
        heldForMillis >= HOLD_MILLIS -> HomeGesture.OPEN_RECENTS
        context.hasOpenLayer -> HomeGesture.GO_HOME
        else -> HomeGesture.OPEN_APP_LIBRARY
    }

    fun onSwipeDown(context: GestureContext, startYDp: Float, distanceDp: Float): HomeGesture = when {
        distanceDp < SWIPE_DOWN_THRESHOLD_DP -> HomeGesture.NONE
        context.panelOpen || context.recentsOpen || context.folderOpen -> HomeGesture.NONE
        startYDp <= PANEL_START_ZONE_DP -> HomeGesture.OPEN_PANEL
        else -> HomeGesture.NONE
    }

    /** Edge-swipe Back is skipped on the edge the floating Side Dock handle uses. */
    fun edgeBackAllowed(context: GestureContext, fromLeftEdge: Boolean): Boolean {
        if (!context.sideDockEnabled) return true
        val dockEdge = if (context.sideDockSide == DockSide.LEFT) true else false
        return fromLeftEdge != dockEdge
    }

    fun onEdgeSwipe(context: GestureContext, fromLeftEdge: Boolean, inwardDistanceDp: Float): HomeGesture =
        if (inwardDistanceDp >= EDGE_SWIPE_THRESHOLD_DP && edgeBackAllowed(context, fromLeftEdge)) {
            HomeGesture.BACK
        } else {
            HomeGesture.NONE
        }

    /** Back closes the top-most Andle layer before anything else. */
    fun backAction(context: GestureContext): BackAction = when {
        context.panelOpen -> BackAction.CLOSE_PANEL
        context.recentsOpen -> BackAction.CLOSE_RECENTS
        context.folderOpen -> BackAction.CLOSE_FOLDER
        context.editMode -> BackAction.EXIT_EDIT
        context.currentPage > 0 -> BackAction.GO_HOME_PAGE
        else -> BackAction.NONE
    }
}
