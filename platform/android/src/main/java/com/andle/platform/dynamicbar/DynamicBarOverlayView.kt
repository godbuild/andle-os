package com.andle.platform.dynamicbar

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.andle.core.common.dynamicbar.BarActivity
import com.andle.core.common.dynamicbar.BarActivityKind
import com.andle.core.common.dynamicbar.DynamicBarPlanner
import com.andle.platform.R
import kotlin.math.min

/** Actions offered when the Dynamic Bar is expanded. */
enum class BarAction { OPEN, PLAY_PAUSE, NEXT, PREVIOUS, HOTSPOT_SETTINGS, OPEN_APP }

/**
 * The Dynamic Bar drawn directly around the front camera cutout: a black capsule that frames the
 * camera with a theme-colored icon on the left and a count, battery level or album art on the
 * right. When several activities are live a small dot shows that more are waiting; tapping the
 * bar expands a card with details and controls, and the card never covers the camera itself.
 *
 * Everything is drawn on a transparent overlay window whose bounds the service resizes between
 * the compact bar and the expanded card, so the rest of the screen keeps receiving touches.
 */
internal class DynamicBarOverlayView(
    context: Context,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onBarTap()
        fun onNextActivity()
        fun onAction(action: BarAction, activity: BarActivity)
        fun onExpandedChanged(expanded: Boolean)
    }

    private val density = resources.displayMetrics.density
    private val sideWidth = 36f * density
    private val iconSize = 17f * density
    private val artSize = 24f * density
    private val dotRadius = 2.6f * density
    private val cardGap = 8f * density
    private val cardPadding = 16f * density
    private val buttonHeight = 34f * density
    private val buttonGap = 8f * density

    private var activities: List<BarActivity> = emptyList()
    private var currentId: String? = null
    private var mediaArt: Bitmap? = null
    private var appIcons: Map<String, Bitmap?> = emptyMap()
    private var accentColor: Int = Color.parseColor("#3976C6")

    private var barWidthPx: Int = 0
    private var barHeightPx: Int = 0
    private var cutoutWidthPx: Int = 0

    private var expanded = false
    private var expandFraction = 0f
    private var contentAlpha = 1f
    private var expandAnimator: ValueAnimator? = null
    private var swapAnimator: ValueAnimator? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(243, 13, 14, 18) }
    private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.argb(46, 255, 255, 255)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val buttonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(40, 255, 255, 255) }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 255, 255) }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 15f * textScale()
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 255, 255, 255)
        textSize = 12.5f * textScale()
    }
    private val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 255, 255, 255)
        textSize = 12f * textScale()
    }
    private val countPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        textSize = 13f * textScale()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val buttonTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12.5f * textScale()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val barRect = RectF()
    private val cardRect = RectF()
    private val tmpRect = RectF()
    private val clipPath = Path()
    private var dotCenter = Pair(0f, 0f)
    private val buttons = mutableListOf<Pair<RectF, BarAction>>()

    private var downX = 0f
    private var downY = 0f
    private var downOnBar = false
    private var downOnDot = false
    private var downAction: Pair<BarAction, BarActivity>? = null

    private fun textScale(): Float = resources.configuration.fontScale.coerceIn(0.85f, 1.3f)

    init {
        setBackgroundColor(Color.TRANSPARENT)
        contentDescription = "Andle Dynamic Bar"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val desired = barHeightPx + if (expanded || expandFraction > 0.01f) expandedCardHeight() else 0
        setMeasuredDimension(width, desired.coerceAtLeast(1))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Touch hit-testing uses this rect, so it must be valid before the first draw.
        updateBarRect(w)
    }

    private fun updateBarRect(widthPx: Int) {
        if (widthPx <= 0 || barWidthPx <= 0) return
        val left = barLeftFor(widthPx)
        barRect.set(left, 0f, left + barWidthPx, barHeightPx.toFloat())
    }

    // ------------------------------------------------------------------ updates

    fun setGeometry(cutoutWidth: Int, cutoutHeight: Int) {
        cutoutWidthPx = cutoutWidth.coerceAtLeast(0)
        barWidthPx = (cutoutWidthPx + sideWidth * 2).toInt().coerceAtLeast((84f * density).toInt())
        barHeightPx = maxOf(cutoutHeight, (26f * density).toInt()) + (8f * density).toInt()
        updateBarRect(width)
        requestLayout()
        invalidate()
    }

    fun barWidth(): Int = barWidthPx
    fun barHeight(): Int = barHeightPx

    fun submit(
        activities: List<BarActivity>,
        currentId: String?,
        mediaArt: Bitmap?,
        appIcons: Map<String, Bitmap?>,
    ) {
        val changedCurrent = currentId != this.currentId || activities.firstOrNull { it.id == currentId }?.title !=
            this.activities.firstOrNull { it.id == this.currentId }?.title
        this.activities = activities
        this.currentId = currentId
        this.mediaArt = mediaArt
        this.appIcons = appIcons
        if (activities.size <= 1 && expanded && activities.isEmpty()) setExpanded(false)
        if (changedCurrent) animateSwap()
        invalidate()
    }

    fun setAccent(color: Int) {
        if (accentColor == color) return
        accentColor = color
        accentPaint.color = color
        countPaint.color = color
        invalidate()
    }

    fun isExpanded(): Boolean = expanded

    fun setExpanded(value: Boolean, notify: Boolean = true) {
        if (expanded == value) return
        expanded = value
        expandAnimator?.cancel()
        expandAnimator = ValueAnimator.ofFloat(expandFraction, if (value) 1f else 0f).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animation ->
                expandFraction = animation.animatedValue as Float
                invalidate()
            }
            start()
        }
        if (notify) listener.onExpandedChanged(value)
        requestLayout()
        invalidate()
    }

    private fun animateSwap() {
        swapAnimator?.cancel()
        swapAnimator = ValueAnimator.ofFloat(0.25f, 1f).apply {
            duration = 170L
            addUpdateListener { animation ->
                contentAlpha = animation.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun current(): BarActivity? = DynamicBarPlanner.current(currentId, activities)

    // ------------------------------------------------------------------ layout math

    private fun barLeftFor(widthPx: Int): Float = ((widthPx - barWidthPx) / 2f).coerceAtLeast(0f)

    private fun cardWidthPx(widthPx: Int): Int = min(widthPx - (12f * density).toInt(), (330f * density).toInt()).coerceAtLeast(barWidthPx)

    private fun buttonsFor(activity: BarActivity?): List<Pair<BarAction, String>> {
        if (activity == null) return emptyList()
        return when (activity.kind) {
            BarActivityKind.MUSIC -> buildList {
                add(BarAction.PREVIOUS to "Prev")
                add(BarAction.PLAY_PAUSE to if (activity.isPlaying) "Pause" else "Play")
                add(BarAction.NEXT to "Next")
                if (!activity.packageName.isNullOrBlank() && activity.title != "Media playing") {
                    add(BarAction.OPEN_APP to "Open app")
                }
            }
            BarActivityKind.NOTIFICATIONS -> buildList {
                add(BarAction.OPEN to "Open notification")
                if (!activity.packageName.isNullOrBlank()) add(BarAction.OPEN_APP to "Open app")
            }
            BarActivityKind.HOTSPOT -> listOf(BarAction.HOTSPOT_SETTINGS to "Hotspot settings")
            BarActivityKind.CALL, BarActivityKind.NAVIGATION -> listOf(BarAction.OPEN to "Open")
            BarActivityKind.CHARGING -> emptyList()
        }
    }

    /** Height of the expanded card for the current activity, including the gap below the bar. */
    fun expandedCardHeight(): Int {
        val activity = current() ?: return 0
        val lines = activity.detail.take(3)
        val buttons = buttonsFor(activity)
        var height = cardPadding * 2 + lineHeight(titlePaint) + lineHeight(bodyPaint)
        height += lines.sumOf { lineHeight(detailPaint).toDouble() }.toFloat()
        if (lines.isNotEmpty()) height += 4f * density
        if (buttons.isNotEmpty()) height += buttonsHeight() + 10f * density
        return (height + cardGap + (6f * density)).toInt()
    }

    private fun lineHeight(paint: TextPaint): Float = paint.textSize * 1.42f

    private fun buttonsHeight(): Float = buttonHeight * (if (buttons.size > 3) 2 else 1) + buttonGap

    private fun layoutButtons(activity: BarActivity, card: RectF): List<Pair<RectF, BarAction>> {
        val specs = buttonsFor(activity)
        if (specs.isEmpty()) return emptyList()
        // Buttons wrap onto a second row when there are more than three.
        val perRow = if (specs.size > 3) ((specs.size + 1) / 2) else specs.size
        val out = mutableListOf<Pair<RectF, BarAction>>()
        val available = card.width() - cardPadding * 2
        val width = (available - buttonGap * (perRow - 1)) / perRow
        specs.forEachIndexed { index, (action, _) ->
            val row = index / perRow
            val col = index % perRow
            val left = card.left + cardPadding + col * (width + buttonGap)
            val top = buttonsTop(card) + row * (buttonHeight + buttonGap)
            out += RectF(left, top, left + width, top + buttonHeight) to action
        }
        return out
    }

    private fun buttonsTop(card: RectF): Float {
        val activity = current() ?: return card.top
        val lines = activity.detail.take(3)
        var y = card.top + cardPadding + lineHeight(titlePaint) + lineHeight(bodyPaint)
        y += lines.sumOf { lineHeight(detailPaint).toDouble() }.toFloat()
        if (lines.isNotEmpty()) y += 4f * density
        return y + 10f * density
    }

    // ------------------------------------------------------------------ drawing

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || barWidthPx <= 0) return
        val activity = current()
        if (activity == null) return

        updateBarRect(width)
        val left = barLeftFor(width)
        val radius = barHeightPx / 2f
        canvas.drawRoundRect(barRect, radius, radius, fillPaint)

        val centerY = barHeightPx / 2f

        // Left side: activity icon (app icon for notifications, glyph otherwise).
        val iconRect = RectF(
            left + sideWidth / 2f - iconSize / 2f,
            centerY - iconSize / 2f,
            left + sideWidth / 2f + iconSize / 2f,
            centerY + iconSize / 2f,
        )
        val leftBitmap = appIcons[activity.packageName]?.takeIf { activity.kind == BarActivityKind.NOTIFICATIONS }
        drawContent(canvas) {
            if (leftBitmap != null) {
                drawRoundedBitmap(canvas, leftBitmap, iconRect, 5f * density)
            } else {
                drawGlyph(canvas, glyphFor(activity), iconRect)
            }

            // Right side: album art for music, otherwise the count or battery level.
            val rightCenterX = left + barWidthPx - sideWidth / 2f
            if (activity.kind == BarActivityKind.MUSIC && mediaArt != null) {
                tmpRect.set(
                    rightCenterX - artSize / 2f,
                    centerY - artSize / 2f,
                    rightCenterX + artSize / 2f,
                    centerY + artSize / 2f,
                )
                drawRoundedBitmap(canvas, mediaArt!!, tmpRect, 6f * density)
            } else {
                val label = DynamicBarPlanner.rightLabel(activity)
                if (label.isNotBlank()) {
                    val fit = label.take((sideWidth / countPaint.textSize).toInt().coerceAtLeast(1))
                    canvas.drawText(
                        fit,
                        rightCenterX,
                        centerY - (countPaint.descent() + countPaint.ascent()) / 2f,
                        countPaint,
                    )
                }
            }
        }

        // Small circular indicator when more than one activity is available.
        if (activities.size > 1) {
            val cx = left + barWidthPx - 5f * density
            val cy = 4.5f * density
            dotCenter = cx to cy
            canvas.drawCircle(cx, cy, dotRadius, accentPaint)
        } else {
            dotCenter = 0f to 0f
        }

        // Expanded card.
        if (expandFraction > 0.001f && activity != null) {
            val cardW = cardWidthPx(width).toFloat()
            val cardLeft = ((width - cardW) / 2f).coerceAtLeast(4f * density)
            val cardTop = barHeightPx + cardGap
            val cardHeight = expandedCardHeight().toFloat() - cardGap - (6f * density)
            cardRect.set(cardLeft, cardTop, cardLeft + cardW, cardTop + cardHeight)
            cardPaint.alpha = (243 * expandFraction).toInt().coerceIn(0, 243)
            cardBorderPaint.alpha = (46 * expandFraction).toInt().coerceIn(0, 46)
            canvas.drawRoundRect(cardRect, 22f * density, 22f * density, cardPaint)

            val textAlpha = (expandFraction * contentAlpha * 255).toInt().coerceIn(0, 255)
            titlePaint.alpha = textAlpha
            bodyPaint.alpha = (textAlpha * 0.82f).toInt()
            detailPaint.alpha = (textAlpha * 0.7f).toInt()
            buttonTextPaint.alpha = textAlpha
            buttonPaint.alpha = (40 * expandFraction * contentAlpha).toInt().coerceIn(0, 40)

            val textLeft = cardRect.left + cardPadding
            val textRight = cardRect.right - cardPadding
            var y = cardRect.top + cardPadding - titlePaint.ascent() * 0.35f

            canvas.drawText(
                TextUtils.ellipsize(activity.title, titlePaint, textRight - textLeft, TextUtils.TruncateAt.END).toString(),
                textLeft,
                y,
                titlePaint,
            )
            y += lineHeight(titlePaint)
            if (activity.subtitle.isNotBlank()) {
                canvas.drawText(
                    TextUtils.ellipsize(activity.subtitle, bodyPaint, textRight - textLeft, TextUtils.TruncateAt.END).toString(),
                    textLeft,
                    y,
                    bodyPaint,
                )
            }
            y += lineHeight(bodyPaint)
            activity.detail.take(3).forEach { line ->
                canvas.drawText(
                    TextUtils.ellipsize(line, detailPaint, textRight - textLeft, TextUtils.TruncateAt.END).toString(),
                    textLeft,
                    y,
                    detailPaint,
                )
                y += lineHeight(detailPaint)
            }

            buttons.clear()
            buttons += layoutButtons(activity, cardRect)
            buttons.forEach { (rect, action) ->
                canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, buttonPaint)
                val label = buttonsFor(activity).firstOrNull { it.first == action }?.second.orEmpty()
                canvas.drawText(
                    label,
                    rect.centerX(),
                    rect.centerY() - (buttonTextPaint.descent() + buttonTextPaint.ascent()) / 2f,
                    buttonTextPaint,
                )
            }
            cardBorderPaint.alpha = (46 * expandFraction).toInt().coerceIn(0, 46)
            canvas.drawRoundRect(cardRect, 22f * density, 22f * density, cardBorderPaint)
        } else {
            buttons.clear()
        }
    }

    private inline fun drawContent(canvas: Canvas, block: () -> Unit) {
        val alpha = (contentAlpha * 255).toInt().coerceIn(0, 255)
        if (alpha < 255) {
            val layer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), barHeightPx.toFloat(), alpha)
            runCatching { block() }
            canvas.restoreToCount(layer)
        } else {
            val saved = canvas.save()
            runCatching { block() }
            canvas.restoreToCount(saved)
        }
    }

    private fun glyphFor(activity: BarActivity): Int = when (activity.kind) {
        BarActivityKind.HOTSPOT -> R.drawable.ic_bar_hotspot
        BarActivityKind.MUSIC -> R.drawable.ic_bar_music
        BarActivityKind.CHARGING -> R.drawable.ic_bar_bolt
        BarActivityKind.CALL -> R.drawable.ic_bar_phone
        BarActivityKind.NAVIGATION -> R.drawable.ic_bar_nav
        BarActivityKind.NOTIFICATIONS -> R.drawable.ic_bar_bell
    }

    private fun drawGlyph(canvas: Canvas, resId: Int, rect: RectF) {
        val drawable: Drawable = context.getDrawable(resId)?.mutate() ?: return
        drawable.setTint(accentColor)
        drawable.setBounds(rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt())
        drawable.draw(canvas)
    }

    private fun drawRoundedBitmap(canvas: Canvas, bitmap: Bitmap, rect: RectF, radius: Float) {
        val source = runCatching {
            if (bitmap.isRecycled) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bitmap
            }
        }.getOrNull() ?: return
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        val saved = canvas.save()
        runCatching {
            canvas.clipPath(clipPath)
            canvas.drawBitmap(source, null, rect, iconPaint)
        }
        canvas.restoreToCount(saved)
    }

    // ------------------------------------------------------------------ touch

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downOnBar = barRect.contains(event.x, event.y)
                downOnDot = activities.size > 1 && dotCenter.first > 0f &&
                    (event.x - dotCenter.first) * (event.x - dotCenter.first) + (event.y - dotCenter.second) * (event.y - dotCenter.second) <=
                    (16f * density) * (16f * density)
                downAction = if (expandFraction > 0.5f) {
                    buttons.firstOrNull { it.first.contains(event.x, event.y) }?.let { pair ->
                        current()?.let { pair.second to it }
                    }
                } else {
                    null
                }
                val inWindow = downOnBar || downOnDot || downAction != null ||
                    (expandFraction > 0.5f && cardRect.contains(event.x, event.y))
                return inWindow || super.onTouchEvent(event)
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (dx * dx + dy * dy <= (14f * density) * (14f * density)) {
                    when {
                        downOnDot -> {
                            performClick()
                            listener.onNextActivity()
                        }
                        downAction != null -> {
                            performClick()
                            listener.onAction(downAction!!.first, downAction!!.second)
                        }
                        downOnBar -> {
                            performClick()
                            listener.onBarTap()
                        }
                        expandFraction > 0.5f && !cardRect.contains(event.x, event.y) -> {
                            performClick()
                            listener.onBarTap()
                        }
                    }
                }
                downAction = null
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                downAction = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
