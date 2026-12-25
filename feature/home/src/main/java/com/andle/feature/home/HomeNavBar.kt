package com.andle.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.andle.core.designsystem.theme.AndleTheme

/**
 * Andle three-button navigation: an original set of shapes (chevron wave for Back, a luminous
 * capsule for Home, stacked cards for Recents) with press feedback. Home returns to the launcher;
 * Recents opens Andle's recent-apps switcher using local usage data.
 */
@Composable
fun AndleNavBar(
    onBack: () -> Unit,
    onHome: () -> Unit,
    onRecents: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = AndleTheme.colors.onWallpaper
    val accent = AndleTheme.colors.palette.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        NavGlyphButton(
            contentDescription = "Back",
            onClick = onBack,
            modifier = Modifier.size(width = 72.dp, height = 44.dp),
        ) {
            Canvas(modifier = Modifier.size(22.dp)) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.68f, h * 0.16f)
                    lineTo(w * 0.28f, h * 0.5f)
                    lineTo(w * 0.68f, h * 0.84f)
                }
                drawPath(path, color = tint, style = Stroke(width = w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        NavGlyphButton(
            contentDescription = "Home",
            onClick = onHome,
            modifier = Modifier.size(width = 104.dp, height = 44.dp),
        ) {
            Canvas(modifier = Modifier.size(width = 56.dp, height = 20.dp)) {
                drawRoundRect(
                    color = tint.copy(alpha = 0.95f),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                )
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(size.width * 0.3f, size.height * 0.36f),
                    size = Size(size.width * 0.4f, size.height * 0.28f),
                    cornerRadius = CornerRadius(size.height * 0.14f, size.height * 0.14f),
                )
            }
        }
        NavGlyphButton(
            contentDescription = "Recents",
            onClick = onRecents,
            modifier = Modifier.size(width = 72.dp, height = 44.dp),
        ) {
            Canvas(modifier = Modifier.size(22.dp)) {
                val w = size.width
                val stroke = Stroke(width = w * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawRoundRect(
                    color = tint.copy(alpha = 0.55f),
                    topLeft = Offset(w * 0.26f, w * 0.08f),
                    size = Size(w * 0.5f, w * 0.56f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                    style = stroke,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.08f, w * 0.32f),
                    size = Size(w * 0.5f, w * 0.56f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                    style = stroke,
                )
            }
        }
    }
}

@Composable
private fun NavGlyphButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (pressed) 0.84f else 1f, label = "andleNavScale")
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        glyph()
    }
}

/** Slim gesture hint used when Android gesture navigation is active. */
@Composable
fun GestureHintBar(modifier: Modifier = Modifier) {
    val tint = AndleTheme.colors.onWallpaper
    Box(modifier = modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(width = 108.dp, height = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(tint.copy(alpha = 0.55f)),
        )
    }
}
