package com.andle.platform.sidedock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.andle.core.common.model.DockSide
import com.andle.platform.model.SideDockConfig
import kotlin.math.min

/** Slim handle drawn at the selected screen edge; tapping it opens the dock. */
internal class SideDockHandleView(
    context: Context,
    private val side: DockSide,
    handleWidthDp: Int,
    handleHeightDp: Int,
    private val onTap: () -> Unit,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val pillWidth = handleWidthDp * density
    private val pillHeight = handleHeightDp * density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(238, 241, 244, 250)
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.argb(90, 23, 44, 72)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3976C6")
    }
    private val rect = RectF()

    init {
        isClickable = true
        contentDescription = "Open Andle side dock"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        setOnClickListener {
            performClick()
            onTap()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val heightPx = min(pillHeight, height - 8f * density).coerceAtLeast(24f * density)
        val widthPx = min(pillWidth, width.toFloat())
        val left = if (side == DockSide.RIGHT) width - widthPx else 0f
        val top = (height - heightPx) / 2f
        rect.set(left, top, left + widthPx, top + heightPx)
        val radius = widthPx / 2f
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
        val coreWidth = (widthPx * 0.34f).coerceAtLeast(2f * density).coerceAtMost((widthPx - 3f * density).coerceAtLeast(1f))
        val coreLeft = left + (widthPx - coreWidth) / 2f
        rect.set(coreLeft, top + heightPx * 0.24f, coreLeft + coreWidth, top + heightPx * 0.76f)
        canvas.drawRoundRect(rect, coreWidth / 2f, coreWidth / 2f, accentPaint)
    }
}

/** Rounded translucent panel that hosts side dock app shortcuts. */
internal class SideDockPanelView(
    context: Context,
    config: SideDockConfig,
    private val icons: List<ImageBitmap?>,
    private val onSelect: (Int) -> Unit,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val iconSize = ((config.widthDp - 24).coerceIn(36, 56)) * density
    private val iconGap = 10f * density
    private val alpha = (config.opacityPercent.coerceIn(30, 100) * 255 / 100)

    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(alpha, 23, 44, 72)
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = Color.argb(70, 255, 255, 255)
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(70, 255, 255, 255)
    }
    private val panelRect = RectF()
    private val iconRect = RectF()
    private val clipPath = Path()

    init {
        contentDescription = "Andle side dock"
    }

    private fun contentTop(): Float {
        val count = icons.size.coerceAtLeast(1)
        val total = count * iconSize + (count - 1) * iconGap
        return (height - total) / 2f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = 4f * density
        panelRect.set(inset, 0f, width - inset, height.toFloat())
        val radius = min(28f * density, width / 2f)
        canvas.drawRoundRect(panelRect, radius, radius, panelPaint)
        canvas.drawRoundRect(panelRect, radius, radius, borderPaint)

        val centerX = panelRect.centerX()
        var top = contentTop()
        val iconRadius = iconSize * 0.24f
        icons.forEach { bitmap ->
            iconRect.set(centerX - iconSize / 2f, top, centerX + iconSize / 2f, top + iconSize)
            clipPath.reset()
            clipPath.addRoundRect(iconRect, iconRadius, iconRadius, Path.Direction.CW)
            if (bitmap != null) {
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawBitmap(bitmap.asAndroidBitmap(), null, iconRect, iconPaint)
                canvas.restore()
            } else {
                canvas.drawRoundRect(iconRect, iconRadius, iconRadius, placeholderPaint)
            }
            top += iconSize + iconGap
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                if (icons.isNotEmpty()) {
                    val start = contentTop()
                    val total = icons.size * iconSize + (icons.size - 1) * iconGap
                    if (event.y in start..(start + total)) {
                        val index = ((event.y - start) / (iconSize + iconGap)).toInt().coerceIn(0, icons.lastIndex)
                        onSelect(index)
                    }
                }
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/** Transparent full-screen layer: tapping outside or pressing Back closes the dock. */
internal class SideDockCatcherView(
    context: Context,
    private val onDismiss: () -> Unit,
) : View(context) {

    init {
        isClickable = true
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener {
            performClick()
            onDismiss()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onDismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
