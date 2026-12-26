package com.andle.platform.sidedock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.andle.core.common.model.DockSide
import com.andle.core.common.sidedock.SideDockRules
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
    }

    /**
     * Handled directly instead of through setOnClickListener: View.performClick() invokes a
     * registered listener, so a listener that calls performClick() again recurses until the
     * stack overflows and the launcher crashes the moment the handle is tapped.
     */
    override fun performClick(): Boolean {
        super.performClick()
        onTap()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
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

/**
 * Rounded translucent panel that hosts side dock app shortcuts.
 *
 * The panel always keeps the same height: four application slots plus the plus button in the
 * fifth slot. With more applications the list scrolls inside the panel (up to 14 applications).
 * The plus button is the last slot and disappears only when the dock holds 14 applications.
 */
internal class SideDockPanelView(
    context: Context,
    config: SideDockConfig,
    icons: List<ImageBitmap?>,
    private val onSelect: (Int) -> Unit,
    private val onPlus: () -> Unit,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val iconSize = ((config.widthDp - 24).coerceIn(36, 56)) * density
    private val iconGap = 10f * density
    private val verticalPadding = 14f * density
    private val alpha = (config.opacityPercent.coerceIn(30, 100) * 255 / 100)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    /**
     * Icon bitmaps are copied into software bitmaps up front. A software Canvas cannot draw
     * Bitmap.Config.HARDWARE bitmaps (some adaptive icons and icon packs produce them), which
     * would throw inside onDraw and take the whole process down.
     */
    private val bitmaps: List<Bitmap?> = icons.take(SideDockRules.MAX_APPS).map { image ->
        runCatching {
            val source = image?.asAndroidBitmap() ?: return@runCatching null
            if (source.isRecycled) return@runCatching null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                source
            }
        }.getOrNull()
    }
    private val appCount = bitmaps.size
    private val showPlus = SideDockRules.showsPlusButton(appCount)
    private val slotCount = SideDockRules.slotCount(appCount)
    private val visibleSlots = SideDockRules.visibleSlots(slotCount).coerceAtLeast(1)

    private val step = iconSize + iconGap
    private val maxScroll: Float
        get() = (contentHeight() - viewportHeight()).coerceAtLeast(0f)
    private var scrollY = 0f
    private var downY = 0f
    private var lastY = 0f
    private var downScroll = 0f
    private var dragging = false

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
    private val plusFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 255, 255, 255)
    }
    private val plusStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val scrollTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 255, 255, 255)
    }
    private val scrollThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 255, 255, 255)
    }
    private val panelRect = RectF()
    private val iconRect = RectF()
    private val clipPath = Path()

    init {
        contentDescription = "Andle side dock"
        isClickable = true
    }

    private fun viewportHeight(): Float {
        val slots = visibleSlots.coerceAtLeast(1)
        return verticalPadding * 2 + slots * iconSize + (slots - 1) * iconGap
    }

    private fun contentHeight(): Float {
        val slots = slotCount.coerceAtLeast(1)
        return verticalPadding * 2 + slots * iconSize + (slots - 1) * iconGap
    }

    /** Fixed height for the dock panel so its dimensions never change with the app count. */
    fun fixedPanelHeight(): Int = viewportHeight().toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, fixedPanelHeight())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val inset = 4f * density
        panelRect.set(inset, 0f, width - inset, height.toFloat())
        val radius = min(28f * density, width / 2f)
        canvas.drawRoundRect(panelRect, radius, radius, panelPaint)

        val clip = canvas.save()
        canvas.clipRect(panelRect)
        val centerX = panelRect.centerX()
        val start = verticalPadding - scrollY
        val iconRadius = iconSize * 0.24f

        for (slot in 0 until slotCount) {
            val top = start + slot * step
            if (top + iconSize < 0f || top > height) continue
            iconRect.set(centerX - iconSize / 2f, top, centerX + iconSize / 2f, top + iconSize)
            if (slot < appCount) {
                val bitmap = bitmaps[slot]
                clipPath.reset()
                clipPath.addRoundRect(iconRect, iconRadius, iconRadius, Path.Direction.CW)
                if (bitmap != null) {
                    val saved = canvas.save()
                    runCatching {
                        canvas.clipPath(clipPath)
                        canvas.drawBitmap(bitmap, null, iconRect, iconPaint)
                    }
                    if (saved >= 0) canvas.restoreToCount(saved)
                } else {
                    canvas.drawRoundRect(iconRect, iconRadius, iconRadius, placeholderPaint)
                }
            } else if (showPlus && slot == appCount) {
                canvas.drawRoundRect(iconRect, iconRadius, iconRadius, plusFillPaint)
                val cx = iconRect.centerX()
                val cy = iconRect.centerY()
                val arm = iconSize * 0.22f
                canvas.drawLine(cx - arm, cy, cx + arm, cy, plusStrokePaint)
                canvas.drawLine(cx, cy - arm, cx, cy + arm, plusStrokePaint)
            }
        }
        canvas.restoreToCount(clip)

        // Scroll indicator when more slots exist than fit.
        if (maxScroll > 0f) {
            val trackLeft = panelRect.right - 3.4f * density
            val trackTop = verticalPadding
            val trackBottom = height - verticalPadding
            val trackHeight = trackBottom - trackTop
            val ratio = viewportHeight() / contentHeight()
            val thumbHeight = (trackHeight * ratio).coerceAtLeast(18f * density)
            val thumbTop = trackTop + (trackHeight - thumbHeight) * (scrollY / maxScroll)
            canvas.drawRoundRect(trackLeft, trackTop, trackLeft + 2f * density, trackBottom, 1f * density, 1f * density, scrollTrackPaint)
            canvas.drawRoundRect(trackLeft, thumbTop, trackLeft + 2f * density, thumbTop + thumbHeight, 1f * density, 1f * density, scrollThumbPaint)
        }

        canvas.drawRoundRect(panelRect, radius, radius, borderPaint)
    }

    private fun slotAt(y: Float): Int {
        val contentY = y + scrollY - verticalPadding
        if (contentY < 0f) return -1
        val index = (contentY / step).toInt()
        if (index !in 0 until slotCount) return -1
        // Taps in the gap between icons do nothing.
        val within = contentY - index * step
        return if (within in 0f..iconSize) index else -1
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = event.y
                lastY = event.y
                downScroll = scrollY
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val total = downY - event.y
                if (!dragging && kotlin.math.abs(total) > touchSlop) dragging = true
                if (dragging) {
                    scrollY = (downScroll + total).coerceIn(0f, maxScroll)
                    invalidate()
                }
                lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    val slot = slotAt(event.y)
                    if (slot in 0 until appCount) {
                        onSelect(slot)
                    } else if (showPlus && slot == appCount) {
                        onPlus()
                    }
                }
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/**
 * Transparent full-screen layer: tapping outside the dock closes it.
 *
 * It is deliberately NOT focusable. A focusable overlay window grabs input focus from the app
 * underneath, which breaks the soft keyboard and Android's Back gesture; keeping it non-focusable
 * means Back behaves normally in whatever app the user is looking at while the dock is open.
 */
internal class SideDockCatcherView(
    context: Context,
    private val onDismiss: () -> Unit,
) : View(context) {

    init {
        isClickable = true
        isFocusable = false
        isFocusableInTouchMode = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Same reason as the handle: no OnClickListener, so performClick() never calls itself. */
    override fun performClick(): Boolean {
        super.performClick()
        onDismiss()
        return true
    }
}
