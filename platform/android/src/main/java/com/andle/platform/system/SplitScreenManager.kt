package com.andle.platform.system

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import com.andle.platform.apps.AppRepository
import com.andle.core.common.model.appKeyActivity
import com.andle.core.common.model.appKeyPackage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class SplitSupport { SUPPORTED, DEVICE_UNSUPPORTED, APP_UNSUPPORTED }

data class SplitCapability(val support: SplitSupport, val message: String, val detail: String = "") {
    val isSupported: Boolean get() = support == SplitSupport.SUPPORTED
}

/**
 * REQUESTED means Android accepted the multi-window launch request. It does not assert that the
 * two apps are visibly side by side: only the system can decide that, and Andle never reports a
 * split it cannot observe as a success.
 */
enum class SplitLaunchResult { REQUESTED, UNSUPPORTED, FAILED }

/**
 * Requests Android's multi-window split placement using public APIs only:
 * ActivityOptions.setLaunchBounds() plus FLAG_ACTIVITY_LAUNCH_ADJACENT.
 *
 * Before asking, [capability] checks the device (low-RAM devices disable multi-window) and each
 * app's manifest (`android:resizeableActivity`). When split-screen is not possible the UI explains
 * why instead of launching the apps or pretending it worked.
 */
@Singleton
class SplitScreenManager @Inject constructor(
    @ApplicationContext context: Context,
    private val appRepository: AppRepository,
) {
    private val appContext = context.applicationContext

    /** True when Android offers split-screen on this device (low-RAM devices disable it). */
    fun deviceSupportsSplit(): Boolean =
        appContext.getSystemService(ActivityManager::class.java)?.isLowRamDevice != true

    /** True when the app's manifest allows multi-window (assumed true when Android 16 hides the flag). */
    fun appSupportsMultiWindow(appKey: String): Boolean =
        activityInfo(appKey)?.let { supportsMultiWindow(it) } ?: true

    fun capability(appKeyA: String, appKeyB: String): SplitCapability {
        val activityManager = appContext.getSystemService(ActivityManager::class.java)
        if (activityManager?.isLowRamDevice == true) {
            return SplitCapability(
                support = SplitSupport.DEVICE_UNSUPPORTED,
                message = NOT_SUPPORTED_BY_DEVICE,
                detail = "This is a low-RAM device, so Android does not offer split-screen here.",
            )
        }
        if (appKeyA == appKeyB) {
            return SplitCapability(
                support = SplitSupport.APP_UNSUPPORTED,
                message = "Pick two different apps to place side by side.",
            )
        }
        listOf(appKeyA, appKeyB).forEach { key ->
            val info = activityInfo(key) ?: return@forEach
            if (!supportsMultiWindow(info)) {
                val label = appRepository.appLabel(key.appKeyPackage)
                return SplitCapability(
                    support = SplitSupport.APP_UNSUPPORTED,
                    message = NOT_SUPPORTED_BY_DEVICE,
                    detail = "$label does not support multi-window, so Android would open it full screen. Pick another app or open them normally.",
                )
            }
        }
        return SplitCapability(SplitSupport.SUPPORTED, "Ready to ask Android for side-by-side placement.")
    }

    fun launchSplit(appKeyA: String, appKeyB: String): SplitLaunchResult {
        if (!capability(appKeyA, appKeyB).isSupported) return SplitLaunchResult.UNSUPPORTED
        val intentA = appRepository.launchIntent(appKeyA) ?: return SplitLaunchResult.FAILED
        val intentB = appRepository.launchIntent(appKeyB) ?: return SplitLaunchResult.FAILED
        val bounds = windowBounds()
        val started = runCatching {
            val left = ActivityOptions.makeBasic()
                .setLaunchBounds(Rect(bounds.left, bounds.top, bounds.centerX(), bounds.bottom))
                .toBundle()
            intentA.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intentA, left)

            val right = ActivityOptions.makeBasic()
                .setLaunchBounds(Rect(bounds.centerX(), bounds.top, bounds.right, bounds.bottom))
                .toBundle()
            intentB.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
            )
            appContext.startActivity(intentB, right)
            true
        }.getOrDefault(false)
        return if (started) SplitLaunchResult.REQUESTED else SplitLaunchResult.FAILED
    }

    private fun activityInfo(appKey: String): ActivityInfo? {
        val pkg = appKey.appKeyPackage
        val activity = appKey.appKeyActivity
        return runCatching {
            appContext.packageManager.getActivityInfo(ComponentName(pkg, activity), 0)
        }.getOrNull() ?: runCatching {
            appKeyForPackage(pkg)?.let { key ->
                appContext.packageManager.getActivityInfo(ComponentName(key.appKeyPackage, key.appKeyActivity), 0)
            }
        }.getOrNull()
    }

    private fun appKeyForPackage(packageName: String): String? {
        val intent = appContext.packageManager.getLaunchIntentForPackage(packageName) ?: return null
        val component = intent.component ?: return null
        return "${component.packageName}/${component.className}"
    }

    private fun supportsMultiWindow(info: ActivityInfo): Boolean {
        // Android 16 (API 36) no longer publishes the manifest opt-out field in its SDK stubs
        // and makes apps resizable by default, so the field is read reflectively when the running
        // Android version still has it (Android 7-15). Missing field => assume supported.
        val declared = runCatching {
            val field = ActivityInfo::class.java.getField("resizeableActivity")
            field.getBoolean(info)
        }.getOrNull()
        if (declared != null) {
            if (declared) return true
            return runCatching {
                ActivityInfo::class.java.getField("supportsPictureInPicture").getBoolean(info)
            }.getOrDefault(false)
        }
        return true
    }

    private fun windowBounds(): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = appContext.getSystemService(WindowManager::class.java)
            wm.currentWindowMetrics.bounds
        } else {
            @Suppress("DEPRECATION")
            val metrics = appContext.resources.displayMetrics
            Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
    }
}
