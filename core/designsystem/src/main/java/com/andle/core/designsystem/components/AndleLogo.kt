package com.andle.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.andle.core.designsystem.theme.paletteById

/**
 * The Andle mark: a rounded tile with a rising "A" drawn with two strokes and an accent dot,
 * so it stays crisp at any size and in both light and dark themes.
 */
@Composable
fun AndleLogo(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    paletteId: String = "andle",
) {
    val palette = paletteById(paletteId)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(percent = 28))
            .background(Brush.linearGradient(colors = listOf(palette.navy, palette.primary))),
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.30f, h * 0.73f)
                lineTo(w * 0.50f, h * 0.28f)
                lineTo(w * 0.70f, h * 0.73f)
            }
            drawPath(path, color = Color.White, style = stroke)
            drawLine(
                color = Color.White,
                start = Offset(w * 0.395f, h * 0.575f),
                end = Offset(w * 0.605f, h * 0.575f),
                strokeWidth = w * 0.085f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = palette.accent,
                radius = w * 0.075f,
                center = Offset(w * 0.705f, h * 0.285f),
            )
        }
    }
}
