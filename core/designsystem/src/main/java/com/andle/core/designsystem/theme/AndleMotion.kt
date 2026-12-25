package com.andle.core.designsystem.theme

import androidx.compose.runtime.compositionLocalOf
import kotlin.math.roundToInt

/**
 * Motion scale for Andle transitions. 1f is full motion, 0f snaps instantly.
 *
 * Provided once at the root from the user's "Reduce motion" preference and Android's
 * "Remove animations" (animator duration scale) setting, then read by every animated surface.
 */
val LocalMotionScale = compositionLocalOf { 1f }

object AndleMotion {
    /** Scales a base duration in milliseconds, never below zero. */
    fun millis(baseMillis: Int, scale: Float = 1f): Int = (baseMillis * scale.coerceIn(0f, 1f)).roundToInt().coerceAtLeast(0)

    /** True when the scale is small enough that transitions should snap. */
    fun isReduced(scale: Float): Boolean = scale <= 0.01f
}
