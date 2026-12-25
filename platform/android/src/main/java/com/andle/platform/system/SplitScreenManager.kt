package com.andle.platform.system

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import com.andle.platform.apps.AppRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class SplitLaunchResult { ADJACENT, SEQUENTIAL, FAILED }

/**
 * Requests Android's multi-window split placement using public APIs only:
 * ActivityOptions.setLaunchBounds() plus FLAG_ACTIVITY_LAUNCH_ADJACENT. Devices or apps that do
 * not support split-screen simply launch the second app normally, so the result reports which
 * behaviour actually happened instead of promising universal split-screen support.
 */
@Singleton
class SplitScreenManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appRepository: AppRepository,
) {
    fun launchSplit(appKeyA: String, appKeyB: String): SplitLaunchResult {
        val intentA = appRepository.launchIntent(appKeyA) ?: return SplitLaunchResult.FAILED
        val intentB = appRepository.launchIntent(appKeyB) ?: return SplitLaunchResult.FAILED
        val metrics = context.resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val startedAdjacent = runCatching {
            val left = ActivityOptions.makeBasic().setLaunchBounds(Rect(0, 0, width / 2, height)).toBundle()
            intentA.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intentA, left)
            val right = ActivityOptions.makeBasic().setLaunchBounds(Rect(width / 2, 0, width, height)).toBundle()
            intentB.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
            )
            context.startActivity(intentB, right)
            true
        }.getOrDefault(false)
        if (startedAdjacent) return SplitLaunchResult.ADJACENT

        val launchedBoth = runCatching {
            context.startActivity(intentA.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            context.startActivity(intentB.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        return if (launchedBoth) SplitLaunchResult.SEQUENTIAL else SplitLaunchResult.FAILED
    }
}
