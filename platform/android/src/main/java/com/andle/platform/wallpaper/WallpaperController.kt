package com.andle.platform.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.util.Log
import androidx.core.graphics.scale
import com.andle.core.common.wallpaper.BuiltInWallpapers
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

sealed class DepthEffectResult {
    data object Applied : DepthEffectResult()
    data object NoCustomWallpaper : DepthEffectResult()
    data class Unavailable(val reason: String) : DepthEffectResult()
}

/**
 * Applies wallpapers and builds the depth effect.
 *
 * Built-in wallpapers ship as assets; custom wallpapers are copied into app-private storage so
 * the launcher can draw them behind its own UI and set them as the system wallpaper.
 *
 * The depth effect uses on-device ML Kit selfie segmentation to separate the subject from the
 * background. The background is softened and stored separately from the cut-out foreground; the
 * Home screen draws the clock between the two layers so the subject overlaps the clock. When no
 * reliable subject can be found the caller falls back to a normal wallpaper.
 */
@Singleton
class WallpaperController @Inject constructor(
    @ApplicationContext context: Context,
    private val preferencesRepository: AndlePreferencesRepository,
) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "wallpaper").apply { mkdirs() }
    private val currentFile = File(dir, "current.jpg")
    private val depthForegroundFile = File(dir, "depth_fg.png")
    private val depthBackgroundFile = File(dir, "depth_bg.jpg")

    @Volatile
    private var cachedKey: String? = null
    @Volatile
    private var cachedBitmap: Bitmap? = null
    @Volatile
    private var cachedDepth: Boolean? = null
    @Volatile
    private var cachedFg: Bitmap? = null
    @Volatile
    private var cachedBg: Bitmap? = null

    fun hasCustomWallpaper(): Boolean = currentFile.exists()

    fun hasDepthEffect(): Boolean = depthForegroundFile.exists() && depthBackgroundFile.exists() && currentFile.exists()

    /** Decodes the in-app background for a stored wallpaper preference (null = system wallpaper). */
    fun loadWallpaper(key: String): Bitmap? {
        if (cachedKey == key) cachedBitmap?.let { if (!it.isRecycled) return it }
        val bitmap = when {
            BuiltInWallpapers.isSystem(key) -> null
            BuiltInWallpapers.isCustom(key) -> if (currentFile.exists()) decodeFile(currentFile, MAX_DIMENSION) else null
            else -> BuiltInWallpapers.fromKey(key)?.let { wallpaper ->
                runCatching {
                    appContext.assets.open(wallpaper.asset).use { stream ->
                        decodeStream(stream, MAX_DIMENSION)
                    }
                }.getOrNull()
            }
        }
        cachedKey = key
        cachedBitmap = bitmap
        cachedDepth = null
        cachedFg = null
        cachedBg = null
        return bitmap
    }

    /** Foreground subject layer for the depth effect, or null when there is none. */
    fun loadDepthForeground(key: String): Bitmap? {
        if (!BuiltInWallpapers.isCustom(key) || !hasDepthEffect()) return null
        cachedFg?.let { if (!it.isRecycled) return it }
        val fg = decodeFile(depthForegroundFile, MAX_DIMENSION)
        cachedFg = fg
        return fg
    }

    /** Softened background layer for the depth effect. */
    fun loadDepthBackground(key: String): Bitmap? {
        if (!BuiltInWallpapers.isCustom(key) || !hasDepthEffect()) return null
        cachedBg?.let { if (!it.isRecycled) return it }
        val bg = decodeFile(depthBackgroundFile, MAX_DIMENSION) ?: loadWallpaper(key)
        cachedBg = bg
        return bg
    }

    /** Applies a built-in wallpaper to the system and stores it for Andle's own screens. */
    suspend fun applyBuiltIn(id: String): Boolean = withContext(Dispatchers.IO) {
        val wallpaper = BuiltInWallpapers.byId(id) ?: return@withContext false
        clearDepth()
        preferencesRepository.setWallpaperId(BuiltInWallpapers.builtInKey(id))
        val bitmap = runCatching {
            appContext.assets.open(wallpaper.asset).use { decodeStream(it, MAX_DIMENSION) }
        }.getOrNull()
        cachedKey = null
        if (bitmap != null) setSystemWallpaper(bitmap) else false
    }

    /** Copies the chosen image into private storage and applies it. */
    suspend fun applyCustom(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use { decodeStream(it, MAX_DIMENSION) }
        }.getOrNull() ?: return@withContext false
        clearDepth()
        val saved = runCatching {
            FileOutputStream(currentFile).use { decoded.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }.getOrDefault(false)
        if (!saved) return@withContext false
        preferencesRepository.setWallpaperId(BuiltInWallpapers.CUSTOM_ID)
        cachedKey = null
        setSystemWallpaper(decoded)
    }

    /** Returns to Android's own wallpaper. */
    suspend fun applySystem(): Boolean = withContext(Dispatchers.IO) {
        clearDepth()
        preferencesRepository.setWallpaperId(BuiltInWallpapers.SYSTEM_ID)
        cachedKey = null
        true
    }

    /**
     * Runs subject separation on the custom wallpaper. Must be called with the custom wallpaper
     * already applied. Produces a foreground cut-out and a softened background.
     */
    suspend fun buildDepthEffect(): DepthEffectResult = withContext(Dispatchers.Default) {
        if (!BuiltInWallpapers.isCustom(preferencesRepository.snapshot().wallpaperId) && !currentFile.exists()) {
            return@withContext DepthEffectResult.NoCustomWallpaper
        }
        val original = decodeFile(currentFile, DEPTH_RESOLUTION)
            ?: return@withContext DepthEffectResult.NoCustomWallpaper
        val width = original.width
        val height = original.height
        if (width < 64 || height < 64) {
            return@withContext DepthEffectResult.Unavailable("This photo is too small for a depth effect.")
        }

        val segmenter = Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build(),
        )
        val mask: SegmentationMaskData? = try {
            val inputScale = min(1f, 512f / max(width, height))
            val inputBitmap = if (inputScale < 1f) {
                original.scale((width * inputScale).toInt().coerceAtLeast(1), (height * inputScale).toInt().coerceAtLeast(1))
            } else {
                original
            }
            val image = InputImage.fromBitmap(inputBitmap, 0)
            val result = suspendCancellableCoroutine<SegmentationMaskData?> { continuation ->
                segmenter.process(image)
                    .addOnSuccessListener { segmentationMask ->
                        val data = runCatching {
                            val buffer = segmentationMask.buffer
                            buffer.rewind()
                            val floats = FloatArray(buffer.remaining() / 4)
                            buffer.asFloatBuffer().get(floats)
                            SegmentationMaskData(segmentationMask.width, segmentationMask.height, floats)
                        }.getOrNull()
                        if (continuation.isActive) continuation.resume(data)
                    }
                    .addOnFailureListener { error ->
                        Log.w(TAG, "Depth segmentation failed", error)
                        if (continuation.isActive) continuation.resume(null)
                    }
            }
            result
        } catch (error: Throwable) {
            Log.w(TAG, "Depth segmentation unavailable", error)
            null
        } finally {
            runCatching { segmenter.close() }
        }

        if (mask == null || mask.width <= 0 || mask.height <= 0 || mask.confidence.isEmpty()) {
            return@withContext DepthEffectResult.Unavailable("Subject separation isn't available for this photo.")
        }

        // Find the subject bounds and reject photos without one.
        var strong = 0
        var minX = mask.width
        var minY = mask.height
        var maxX = -1
        var maxY = -1
        mask.confidence.forEachIndexed { index, value ->
            if (value > 0.6f) {
                strong++
                val x = index % mask.width
                val y = index / mask.width
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
        }
        val coverage = strong.toFloat() / mask.confidence.size.toFloat()
        if (coverage < 0.02f || coverage > 0.97f) {
            return@withContext DepthEffectResult.Unavailable("No clear subject was found in this photo.")
        }

        // Foreground cut-out with a feathered edge.
        val foregroundPixels = IntArray(width * height)
        val sourcePixels = IntArray(width * height)
        original.getPixels(sourcePixels, 0, width, 0, 0, width, height)
        for (y in 0 until height) {
            val maskY = (y.toFloat() / height * mask.height).toInt().coerceIn(0, mask.height - 1)
            for (x in 0 until width) {
                val maskX = (x.toFloat() / width * mask.width).toInt().coerceIn(0, mask.width - 1)
                val confidence = mask.confidence[maskY * mask.width + maskX]
                val alpha = ((confidence - 0.35f) / 0.4f).coerceIn(0f, 1f)
                val color = sourcePixels[y * width + x]
                foregroundPixels[y * width + x] = if (alpha <= 0.01f) {
                    Color.TRANSPARENT
                } else {
                    (Color.alpha(color) * alpha).toInt().coerceIn(0, 255).shl(24) or (color and 0x00FFFFFF)
                }
            }
        }
        val foreground = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        foreground.setPixels(foregroundPixels, 0, width, 0, 0, width, height)

        // Background: the whole photo with a soft blur so the subject stands out.
        val smallW = (width / 10).coerceAtLeast(1)
        val smallH = (height / 10).coerceAtLeast(1)
        val softened = original.scale(smallW, smallH).scale(width, height, filter = true)
        val background = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(background)
        canvas.drawBitmap(softened, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))

        val saved = runCatching {
            FileOutputStream(depthForegroundFile).use { foreground.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileOutputStream(depthBackgroundFile).use { background.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            true
        }.getOrDefault(false)

        if (!saved) {
            return@withContext DepthEffectResult.Unavailable("The depth effect couldn't be saved on this device.")
        }
        preferencesRepository.setWallpaperDepthEffect(true)
        cachedDepth = true
        cachedFg = null
        cachedBg = null
        DepthEffectResult.Applied
    }

    suspend fun disableDepthEffect() {
        clearDepth()
        preferencesRepository.setWallpaperDepthEffect(false)
    }

    private fun clearDepth() {
        runCatching { depthForegroundFile.delete() }
        runCatching { depthBackgroundFile.delete() }
        cachedDepth = false
        cachedFg = null
        cachedBg = null
    }

    private fun setSystemWallpaper(bitmap: Bitmap): Boolean = runCatching {
        val manager = WallpaperManager.getInstance(appContext)
        manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
        true
    }.onFailure { Log.w(TAG, "System wallpaper could not be set", it) }.getOrDefault(false)

    private fun decodeFile(file: File, maxDimension: Int): Bitmap? = runCatching {
        file.inputStream().use { decodeStream(it, maxDimension) }
    }.getOrNull()

    private fun decodeStream(stream: java.io.InputStream, maxDimension: Int): Bitmap? {
        // Streams from SAF or assets may not support mark/reset, so read into memory once.
        val bytes = stream.readBytes()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxDimension) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private data class SegmentationMaskData(val width: Int, val height: Int, val confidence: FloatArray)

    private companion object {
        const val TAG = "AndleWallpaper"
        const val MAX_DIMENSION = 2400
        const val DEPTH_RESOLUTION = 1280
    }
}
