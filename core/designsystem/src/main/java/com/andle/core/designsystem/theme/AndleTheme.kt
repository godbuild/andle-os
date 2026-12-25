package com.andle.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.andle.core.common.model.ThemeMode

val LocalAndleColors = staticCompositionLocalOf<AndleExtendedColors> {
    error("AndleTheme colors are not available outside of AndleTheme")
}

@Composable
fun AndleTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    paletteId: String = "andle",
    fontId: String = "system",
    transparency: Int = 70,
    customPalette: AndlePalette? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = customPalette ?: paletteById(paletteId)
    val scheme = remember(palette, dark) { if (dark) buildDarkScheme(palette) else buildLightScheme(palette) }
    val extended = remember(palette, dark, transparency) { buildExtendedColors(palette, dark, transparency) }
    val typography = remember(fontId) { andleTypography(fontFamilyFor(fontId)) }

    CompositionLocalProvider(LocalAndleColors provides extended) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

object AndleTheme {
    val colors: AndleExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAndleColors.current
}
