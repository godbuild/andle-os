package com.andle.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import com.andle.core.designsystem.components.AndleIcons
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.andle.core.common.layout.GridMath
import com.andle.core.common.model.ThemeMode
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.core.designsystem.theme.AndleTheme as AndleThemeTokens

/**
 * Live theme preview rendered with the real Andle theme engine, so palette, dark mode,
 * font family and glass opacity are shown exactly as the launcher draws them.
 */
@Composable
fun ThemePreviewCard(
    paletteId: String,
    themeMode: ThemeMode,
    fontId: String,
    transparency: Int,
    modifier: Modifier = Modifier,
) {
    AndleTheme(
        themeMode = themeMode,
        paletteId = paletteId,
        fontId = fontId,
        transparency = transparency,
    ) {
        val palette = AndleThemeTokens.colors.palette
        val glass = AndleThemeTokens.colors.glass
        val glassStrong = AndleThemeTokens.colors.glassStrong
        val glassBorder = AndleThemeTokens.colors.glassBorder
        val scheme = MaterialTheme.colorScheme
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(168.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(palette.navy, palette.primary, palette.lightBlue)))
                .padding(16.dp),
        ) {
            Column(modifier = Modifier.align(Alignment.TopStart)) {
                Text(text = "9:41", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    text = "Monday, 1 September",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.88f),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 104.dp, height = 58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(glassStrong)
                    .border(1.dp, glassBorder, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "Smart Stack", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Text(
                        text = palette.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.82f),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(22.dp))
                    .background(glass)
                    .border(1.dp, glassBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(4) { index ->
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(percent = 28))
                            .background(
                                when (index) {
                                    0 -> palette.accent
                                    1 -> palette.lightBlue
                                    2 -> scheme.surface
                                    else -> palette.primary
                                },
                            ),
                    )
                }
            }
        }
    }
}

/** Miniature home grid showing icon size, column count, spacing and labels in real time. */
@Composable
fun HomeGridPreviewCard(
    prefs: com.andle.core.data.prefs.AndlePreferences,
    modifier: Modifier = Modifier,
) {
    AndleTheme(
        themeMode = ThemeMode.fromKey(prefs.themeMode),
        paletteId = prefs.accentId,
        fontId = prefs.fontId,
        transparency = prefs.transparency,
    ) {
        val palette = AndleThemeTokens.colors.palette
        val columns = prefs.gridColumns.coerceIn(3, 6)
        val cellWidth = GridMath.cellWidthDp(320f, columns, prefs.horizontalSpacing.toFloat())
        val iconSize = GridMath.effectiveIconSizeDp((prefs.iconSizeDp - 14f).coerceAtLeast(24f), cellWidth).coerceAtMost(34f)
        val rows = 2

        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(palette.navy, palette.primary)))
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(rows) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(prefs.horizontalSpacing.dp),
                        ) {
                            repeat(columns) { col ->
                                val index = row * columns + col
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(iconSize.dp)
                                            .clip(RoundedCornerShape(percent = 28))
                                            .background(
                                                when (index % 4) {
                                                    0 -> palette.lightBlue
                                                    1 -> Color.White.copy(alpha = 0.9f)
                                                    2 -> palette.accent
                                                    else -> palette.primary
                                                },
                                            ),
                                    )
                                    if (prefs.showIconLabels) {
                                        Spacer(Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .height(3.dp)
                                                .fillMaxWidth(0.6f)
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.75f)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = (prefs.transparency / 100f * 0.3f).coerceIn(0.08f, 0.38f)))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(4) { index ->
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(percent = 28))
                                .background(if (index % 2 == 0) Color.White.copy(alpha = 0.9f) else palette.lightBlue),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Gesture reference card. Andle has no navigation buttons of its own: Android's system
 * navigation handles Back, Home and Recents, and these are the swipes on Andle's own Home surface.
 */
@Composable
fun GesturesCard(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(scheme.secondaryContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GestureInfoRow(AndleIcons.Library, "Swipe up on Home", "Opens the app drawer over Home: every app A–Z, with search")
        GestureInfoRow(AndleIcons.Lock, "Two-finger swipe up on Home", "Opens Conceal, the encrypted private vault")
        GestureInfoRow(AndleIcons.Bell, "Swipe down from the top", "Android's native notification shade and Quick Settings")
        GestureInfoRow(AndleIcons.Navigation, "Back, Home and Recents", "Handled by Android's own system navigation")
    }
}

@Composable
private fun GestureInfoRow(icon: ImageVector, title: String, subtitle: String) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.surface.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSecondaryContainer,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSecondaryContainer.copy(alpha = 0.75f),
            )
        }
    }
}
