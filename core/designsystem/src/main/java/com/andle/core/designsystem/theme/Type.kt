package com.andle.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AndleFont(val key: String, val label: String) {
    SYSTEM("system", "System"),
    EDITORIAL("serif", "Editorial"),
    TECHNICAL("mono", "Technical"),
}

fun fontFamilyFor(key: String): FontFamily = when (key) {
    AndleFont.EDITORIAL.key -> FontFamily.Serif
    AndleFont.TECHNICAL.key -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}

/**
 * Two-family rule: headings use the selected family with tight tracking,
 * body copy stays at 14sp or larger with relaxed line height.
 */
fun andleTypography(family: FontFamily): Typography {
    fun heading(size: Int, line: Int, weight: FontWeight = FontWeight.Bold, tracking: Double = -0.4) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = tracking.sp,
    )

    fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = 0.sp,
    )

    return Typography(
        displayLarge = heading(46, 50, tracking = -1.0),
        displayMedium = heading(38, 44, tracking = -0.8),
        displaySmall = heading(32, 38, tracking = -0.6),
        headlineLarge = heading(28, 34),
        headlineMedium = heading(24, 30),
        headlineSmall = heading(21, 28, weight = FontWeight.SemiBold),
        titleLarge = heading(19, 26, weight = FontWeight.SemiBold, tracking = -0.2),
        titleMedium = heading(17, 24, weight = FontWeight.SemiBold, tracking = -0.1),
        titleSmall = heading(15, 22, weight = FontWeight.Medium, tracking = 0.0),
        bodyLarge = body(16, 24),
        bodyMedium = body(14, 22),
        bodySmall = body(14, 20),
        labelLarge = body(15, 20, FontWeight.SemiBold),
        labelMedium = body(14, 18, FontWeight.Medium),
        labelSmall = body(14, 18, FontWeight.Medium),
    )
}
