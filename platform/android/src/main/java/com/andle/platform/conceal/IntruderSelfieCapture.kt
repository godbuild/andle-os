package com.andle.platform.conceal

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import java.nio.ByteBuffer

/**
 * Captures one front-camera photo for Conceal's Intruder Selfie feature.
 *
 * It only runs while Conceal's unlock screen is in the foreground and the user has granted the
 * CAMERA permission, exactly as Android's foreground-camera rules require. If the OS refuses
 * (camera in use, permission revoked, no front camera, timeout) the callback receives null and
 * Conceal carries on without a photo.
 */
class IntruderSelfieCapture(private val context: Context) {

    fun isAvailable(): Boolean = runCatching {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
    }.getOrDefault(false)

    fun capture(onResult: (ByteArray?) -> Unit) {
        if (context.checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            onResult(null)
            return
        }
        val manager = runCatching { context.getSystemService(CameraManager::class.java) }.getOrNull()
        if (manager == null) {
            onResult(null)
            return
        }
        val cameraId = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            }
        }.getOrNull()
        if (cameraId == null) {
            onResult(null)
            return
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val thread = HandlerThread("andle-intruder-selfie").apply { start() }
        val cameraHandler = Handler(thread.looper)

        var delivered = false
        var device: CameraDevice? = null
        var session: CameraCaptureSession? = null
        var reader: ImageReader? = null

        lateinit var cleanup: () -> Unit
        val timeout = Runnable {
            if (!delivered) {
                delivered = true
                cleanup()
                onResult(null)
            }
        }

        cleanup = {
            mainHandler.removeCallbacks(timeout)
            runCatching { session?.close() }
            runCatching { device?.close() }
            runCatching { reader?.close() }
            runCatching { thread.quitSafely() }
        }
        mainHandler.postDelayed(timeout, 4_000L)

        fun finish(bytes: ByteArray?) {
            if (delivered) return
            delivered = true
            cleanup()
            onResult(bytes)
        }

        val stateCallback = object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                device = camera
                runCatching {
                    val imageReader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 2)
                    reader = imageReader
                    imageReader.setOnImageAvailableListener({ ready ->
                        val image = runCatching { ready.acquireLatestImage() }.getOrNull()
                        if (image != null) {
                            val buffer: ByteBuffer = image.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            image.close()
                            finish(bytes)
                        } else {
                            finish(null)
                        }
                    }, mainHandler)
                    val target = imageReader.surface
                    @SuppressLint("CameraDeviceSetup")
                    camera.createCaptureSession(
                        listOf(target),
                        object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(configured: CameraCaptureSession) {
                                session = configured
                                runCatching {
                                    val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                        addTarget(target)
                                        set(
                                            CaptureRequest.CONTROL_AF_MODE,
                                            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                                        )
                                    }.build()
                                    configured.setRepeatingRequest(request, null, mainHandler)
                                }.onFailure { finish(null) }
                            }

                            override fun onConfigureFailed(configured: CameraCaptureSession) {
                                finish(null)
                            }
                        },
                        mainHandler,
                    )
                }.onFailure {
                    Log.w(TAG, "Intruder selfie could not start the capture session", it)
                    finish(null)
                }
            }

            override fun onDisconnected(camera: CameraDevice) {
                device = camera
                finish(null)
            }

            override fun onError(camera: CameraDevice, error: Int) {
                device = camera
                Log.w(TAG, "Intruder selfie camera error $error")
                finish(null)
            }
        }

        runCatching { manager.openCamera(cameraId, stateCallback, cameraHandler) }.onFailure {
            Log.w(TAG, "Intruder selfie could not open the front camera", it)
            finish(null)
        }
    }

    private companion object {
        const val TAG = "AndleConceal"
    }
}
