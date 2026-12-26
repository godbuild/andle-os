package com.andle.platform.system

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class ExtractedPalette(
    val navy: Int,
    val primary: Int,
    val lightBlue: Int,
    val background: Int,
    val accent: Int,
)

/**
 * Derives a five color Andle palette from the device's current wallpaper.
 * Colors are computed locally from a small sampled bitmap; nothing is uploaded.
 */
@Singleton
class WallpaperPaletteExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun extract(): ExtractedPalette? = withContext(Dispatchers.IO) {
        runCatching {
            val drawable = WallpaperManager.getInstance(context).drawable ?: return@runCatching null
            val source = (drawable as? BitmapDrawable)?.bitmap
                ?: drawable.toBitmap(36, 64)
            val sample: Bitmap = if (source.width > 64 || source.height > 128) {
                Bitmap.createScaledBitmap(source, 32, 56, true)
            } else {
                source
            }
            val pixels = IntArray(sample.width * sample.height)
            sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
            val parsed = pixels.filter { Color.alpha(it) > 200 }
            if (parsed.isEmpty()) return@runCatching null

            val avgR = parsed.sumOf { Color.red(it) } / parsed.size
            val avgG = parsed.sumOf { Color.green(it) } / parsed.size
            val avgB = parsed.sumOf { Color.blue(it) } / parsed.size
            val average = Color.rgb(avgR, avgG, avgB)

            val hsv = FloatArray(3)
            var bestScore = -1f
            var dominant = average
            val buckets = HashMap<Int, IntArray>()
            parsed.forEach { pixel ->
                val h = Color.colorToHSV(pixel, hsv)
                val key = ((Color.red(pixel) / 32) shl 16) or ((Color.green(pixel) / 32) shl 8) or (Color.blue(pixel) / 32)
                val entry = buckets.getOrPut(key) { intArrayOf(0, 0, 0, 0) }
                entry[0] += Color.red(pixel)
                entry[1] += Color.green(pixel)
                entry[2] += Color.blue(pixel)
                entry[3] += 1
            }
            buckets.values.forEach { entry ->
                val count = entry[3]
                val color = Color.rgb(entry[0] / count, entry[1] / count, entry[2] / count)
                Color.colorToHSV(color, hsv)
                val score = hsv[1] * 1.6f + (1f - abs(hsv[2] - 0.55f)) * 0.8f + (count.toFloat() / parsed.size) * 0.6f
                if (score > bestScore) {
                    bestScore = score
                    dominant = color
                }
            }

            val base = if (Color.colorToHSV(dominant, hsv).let { hsv[1] } < 0.12f) average else dominant
            Color.colorToHSV(base, hsv)
            val hue = hsv[0]
            val primary = Color.HSVToColor(floatArrayOf(hue, hsv[1].coerceIn(0.42f, 0.82f), hsv[2].coerceIn(0.45f, 0.78f)))
            val navy = Color.HSVToColor(floatArrayOf(hue, (hsv[1] * 0.9f + 0.15f).coerceAtMost(0.8f), 0.2f))
            val lightBlue = Color.HSVToColor(floatArrayOf(hue, (hsv[1] * 0.55f).coerceAtLeast(0.12f), 0.92f))
            val background = Color.HSVToColor(floatArrayOf(hue, (hsv[1] * 0.16f).coerceAtLeast(0.03f), 0.97f))
            val accentHue = (hue + 165f) % 360f
            val accent = Color.HSVToColor(floatArrayOf(accentHue, 0.62f, 0.74f))
            ExtractedPalette(navy = navy, primary = primary, lightBlue = lightBlue, background = background, accent = accent)
        }.getOrNull()
    }
}
