package com.andle.platform.system

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.WindowManager
import com.andle.platform.apps.AppRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The exact text shown whenever the device does not support a multi-window feature. */
const val NOT_SUPPORTED_BY_DEVICE = "This is not supported by your device."

enum class FloatingLaunchResult { REQUESTED, UNSUPPORTED, FAILED }

data class FloatingCapability(
    val supported: Boolean,
    /** Always [NOT_SUPPORTED_BY_DEVICE] when [supported] is false. */
    val message: String,
    val pictureInPicture: Boolean,
    val freeformEnabled: Boolean,
    val lowRamDevice: Boolean,
    val detail: String,
)

/**
 * Detects and requests freeform (floating) windows using only public Android APIs.
 *
 * A normal app cannot switch a device into freeform mode: that is a system/OEM setting. Andle
 * checks whether the build exposes freeform (the `persist.sys.enable_freeform` system property
 * plus a non-low-RAM device) and, when it does, asks Android to open an app in a small
 * `setLaunchBounds` window. When the device does not support it — or Android refuses — the UI
 * shows exactly [NOT_SUPPORTED_BY_DEVICE] and nothing is faked.
 */
@Singleton
class FloatingWindowManager @Inject constructor(
    @ApplicationContext context: Context,
    private val appRepository: AppRepository,
) {
    private val appContext = context.applicationContext

    fun capability(): FloatingCapability {
        val pictureInPicture = runCatching {
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        }.getOrDefault(false)
        val lowRam = runCatching {
            appContext.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        }.getOrDefault(false)
        val freeformEnabled = readFreeformSetting()
        val supported = freeformEnabled && !lowRam
        val detail = when {
            supported -> "This device allows floating windows. Andle can ask Android to open an app in a small window."
            lowRam -> "This is a low-RAM device, so Android disables floating windows here."
            else -> "Floating windows are turned off in the system. Some manufacturers only enable them in Developer options."
        }
        return FloatingCapability(
            supported = supported,
            message = if (supported) "" else NOT_SUPPORTED_BY_DEVICE,
            pictureInPicture = pictureInPicture,
            freeformEnabled = freeformEnabled,
            lowRamDevice = lowRam,
            detail = detail,
        )
    }

    /** Requests a floating window for the app. Never claims success beyond asking Android. */
    fun launchFloating(appKey: String): FloatingLaunchResult {
        if (!capability().supported) return FloatingLaunchResult.UNSUPPORTED
        val intent = appRepository.launchIntent(appKey) ?: return FloatingLaunchResult.FAILED
        val bounds = windowBounds()
        val width = (bounds.width() * 0.72f).toInt()
        val height = (bounds.height() * 0.56f).toInt()
        val left = (bounds.width() - width) / 2
        val top = (bounds.height() - height) / 3
        val options = runCatching {
            ActivityOptions.makeBasic().setLaunchBounds(Rect(left, top, left + width, top + height)).toBundle()
        }.getOrNull() ?: return FloatingLaunchResult.UNSUPPORTED
        intent.addFlags(Intent_FLAGS_NEW_TASK or Intent_FLAGS_MULTIPLE_TASK)
        return runCatching {
            appContext.startActivity(intent, options)
            FloatingLaunchResult.REQUESTED
        }.onFailure { Log.w(TAG, "Floating window request was refused", it) }.getOrDefault(FloatingLaunchResult.UNSUPPORTED)
    }

    private fun readFreeformSetting(): Boolean = runCatching {
        val systemProperties = Class.forName("android.os.SystemProperties")
        val get = systemProperties.getMethod("get", String::class.java)
        val raw = (get.invoke(null, "persist.sys.enable_freeform") as? String).orEmpty()
        raw == "1" || raw.equals("true", ignoreCase = true)
    }.getOrDefault(false)

    private fun windowBounds(): Rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        appContext.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
    } else {
        @Suppress("DEPRECATION")
        val metrics = appContext.resources.displayMetrics
        Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private companion object {
        const val TAG = "AndleFloating"
        const val Intent_FLAGS_NEW_TASK = 0x10000000
        const val Intent_FLAGS_MULTIPLE_TASK = 0x08000000
    }
}
