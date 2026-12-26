package com.andle.core.common.setup

/** The nine Setup Assistant screens, in order. */
enum class SetupStep(val title: String) {
    WELCOME("Welcome"),
    DEFAULT_LAUNCHER("Default Home app"),
    NOTIFICATION_ACCESS("Notification access"),
    OVERLAY_ACCESS("Display over other apps"),
    USAGE_ACCESS("Usage access"),
    NAVIGATION("Navigation"),
    APPEARANCE("Appearance"),
    HOME_CONFIGURATION("Home screen"),
    COMPLETE("You're set"),
}

object SetupSteps {
    val all: List<SetupStep> = SetupStep.entries
    val count: Int get() = all.size
    val lastIndex: Int get() = count - 1

    fun clamp(step: Int): Int = step.coerceIn(0, lastIndex)

    fun next(step: Int): Int = clamp(step + 1)

    fun previous(step: Int): Int = clamp(step - 1)

    fun canGoBack(step: Int): Boolean = clamp(step) > 0

    fun isFirst(step: Int): Boolean = clamp(step) == 0

    fun isLast(step: Int): Boolean = clamp(step) == lastIndex

    fun title(step: Int): String = all[clamp(step)].title

    /** Completion from 0f on the first screen to 1f on the last. */
    fun progress(step: Int): Float = if (count <= 1) 1f else clamp(step).toFloat() / lastIndex
}
