package com.andle.core.common.layout

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class GridSpec(
    val columns: Int,
    val rows: Int,
    val cellWidthDp: Float,
    val cellHeightDp: Float,
    val iconSizeDp: Float,
    val horizontalSpacingDp: Float,
    val verticalSpacingDp: Float,
    val showLabels: Boolean,
) {
    val itemsPerPage: Int get() = columns * rows
}

/**
 * Pure layout calculations for the adaptive home grid. Kept free of Android types
 * so the behaviour can be unit-tested.
 */
object GridMath {
    const val LABEL_HEIGHT_DP = 20f
    const val MIN_ICON_DP = 36f
    const val MAX_ICON_DP = 80f
    const val MIN_SPACING_DP = 0f
    const val MAX_SPACING_DP = 24f

    fun cellWidthDp(availableWidthDp: Float, columns: Int, horizontalSpacingDp: Float): Float {
        val cols = columns.coerceIn(2, 6)
        return ((availableWidthDp - horizontalSpacingDp * (cols - 1)) / cols).coerceAtLeast(1f)
    }

    /** Icon size never exceeds the cell width, so large sliders cannot overlap neighbouring icons. */
    fun effectiveIconSizeDp(iconSizeDp: Float, cellWidthDp: Float): Float =
        iconSizeDp.coerceIn(MIN_ICON_DP, MAX_ICON_DP).coerceAtMost((cellWidthDp - 2f).coerceAtLeast(MIN_ICON_DP))

    fun cellHeightDp(iconSizeDp: Float, verticalSpacingDp: Float, showLabels: Boolean): Float =
        iconSizeDp + (if (showLabels) LABEL_HEIGHT_DP else 6f) + verticalSpacingDp.coerceIn(MIN_SPACING_DP, MAX_SPACING_DP)

    fun rowsThatFit(
        availableHeightDp: Float,
        cellHeightDp: Float,
        otherSectionsHeightDp: Float,
        minRows: Int = 2,
        maxRows: Int = 8,
    ): Int {
        if (cellHeightDp <= 0f) return minRows
        val usable = availableHeightDp - otherSectionsHeightDp
        val fit = floor(usable / cellHeightDp).toInt()
        return fit.coerceIn(minRows, maxRows)
    }

    fun gridSpec(
        availableWidthDp: Float,
        availableHeightDp: Float,
        columns: Int,
        configuredRows: Int,
        iconSizeDp: Int,
        horizontalSpacingDp: Int,
        verticalSpacingDp: Int,
        showLabels: Boolean,
        otherSectionsHeightDp: Float,
    ): GridSpec {
        val hSpace = horizontalSpacingDp.coerceIn(MIN_SPACING_DP.toInt(), MAX_SPACING_DP.toInt()).toFloat()
        val vSpace = verticalSpacingDp.coerceIn(MIN_SPACING_DP.toInt(), MAX_SPACING_DP.toInt()).toFloat()
        val cellW = cellWidthDp(availableWidthDp, columns, hSpace)
        val icon = effectiveIconSizeDp(iconSizeDp.toFloat(), cellW)
        val cellH = cellHeightDp(icon, vSpace, showLabels)
        val rows = if (configuredRows > 0) {
            configuredRows.coerceIn(2, 8)
        } else {
            rowsThatFit(availableHeightDp, cellH, otherSectionsHeightDp)
        }
        return GridSpec(
            columns = columns.coerceIn(2, 6),
            rows = rows,
            cellWidthDp = cellW,
            cellHeightDp = cellH,
            iconSizeDp = icon,
            horizontalSpacingDp = hSpace,
            verticalSpacingDp = vSpace,
            showLabels = showLabels,
        )
    }

    fun pageCount(itemCount: Int, itemsPerPage: Int): Int {
        if (itemsPerPage <= 0) return 1
        return max(1, ceil(itemCount.toFloat() / itemsPerPage).toInt())
    }

    fun dockCapacity(availableWidthDp: Float, iconSizeDp: Float, spacingDp: Float, maxCapacity: Int = 6): Int {
        if (availableWidthDp <= 0f) return 4
        val perIcon = iconSizeDp + spacingDp
        if (perIcon <= 0f) return 4
        return (availableWidthDp / perIcon).toInt().coerceIn(2, maxCapacity)
    }

    fun widgetColumns(columnSpan: Int, columns: Int): Int = columnSpan.coerceIn(1, columns)

    fun snapToIconSize(value: Float): Int = value.coerceIn(MIN_ICON_DP, MAX_ICON_DP).roundToInt()
}
