package com.andle.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.andle.core.designsystem.theme.AndleTheme

/**
 * Calm Andle canvas for settings, setup and library screens. Every stop is derived from the
 * active palette, so theme changes are visible immediately on these screens.
 */
@Composable
fun AndleBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = AndleTheme.colors
    val palette = colors.palette
    val top = if (colors.isDark) colors.wallpaperScrim else palette.background
    val middle = if (colors.isDark) palette.navy else palette.lightBlue.copy(alpha = 0.38f)
    val bottom = if (colors.isDark) Color.Black.copy(alpha = 0.9f) else palette.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, middle, bottom))),
        content = content,
    )
}
