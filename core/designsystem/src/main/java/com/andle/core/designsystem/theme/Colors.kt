package com.andle.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * An Andle palette carries the five colors that define a theme:
 * deep navy ink, primary brand color, soft light blue, light canvas and one accent.
 */
@Immutable
data class AndlePalette(
    val id: String,
    val name: String,
    val navy: Color,
    val primary: Color,
    val lightBlue: Color,
    val background: Color,
    val accent: Color,
)

/** Light plate behind the brand mark, so its dark green gradient reads in every theme. */
val AndleLogoPlate: Color = Color(0xFFF6FAF4)

val AndlePalettes: List<AndlePalette> = listOf(
    AndlePalette(
        id = "andle",
        name = "Andle Blue",
        navy = Color(0xFF172C48),
        primary = Color(0xFF3976C6),
        lightBlue = Color(0xFFA9C7F3),
        background = Color(0xFFF1F4FA),
        accent = Color(0xFF2BA6A0),
    ),
    AndlePalette(
        id = "harbor",
        name = "Harbor Teal",
        navy = Color(0xFF12303B),
        primary = Color(0xFF1F7A8C),
        lightBlue = Color(0xFFA9D6DF),
        background = Color(0xFFF0F6F7),
        accent = Color(0xFFD98E3B),
    ),
    AndlePalette(
        id = "ember",
        name = "Ember Coral",
        navy = Color(0xFF3A1E2B),
        primary = Color(0xFFC2455F),
        lightBlue = Color(0xFFF3C3CB),
        background = Color(0xFFFAF3F4),
        accent = Color(0xFFE0823D),
    ),
    AndlePalette(
        id = "grove",
        name = "Grove Green",
        navy = Color(0xFF16302A),
        primary = Color(0xFF2E7D5B),
        lightBlue = Color(0xFFB7DCC9),
        background = Color(0xFFF1F7F3),
        accent = Color(0xFFD9A441),
    ),
    AndlePalette(
        id = "amber",
        name = "Amber Dawn",
        navy = Color(0xFF2C2416),
        primary = Color(0xFFB7791F),
        lightBlue = Color(0xFFF2D9A6),
        background = Color(0xFFFAF6EC),
        accent = Color(0xFF3976C6),
    ),
    AndlePalette(
        id = "graphite",
        name = "Graphite",
        navy = Color(0xFF1B1F26),
        primary = Color(0xFF4A566A),
        lightBlue = Color(0xFFC2CADB),
        background = Color(0xFFF2F3F6),
        accent = Color(0xFF3976C6),
    ),
)

fun paletteById(id: String): AndlePalette {
    AndlePalettes.firstOrNull { it.id == id }?.let { return it }
    // Wallpaper-derived palettes are stored as "custom:<navy>_<primary>_<light>_<background>_<accent>" hex values.
    if (id.startsWith("custom:")) {
        val parts = id.removePrefix("custom:").split("_")
        if (parts.size == 5) {
            val colors = parts.map { hex -> runCatching { Color(android.graphics.Color.parseColor("#$hex")) }.getOrNull() }
            if (colors.all { it != null }) {
                return AndlePalette(
                    id = id,
                    name = "From wallpaper",
                    navy = colors[0]!!,
                    primary = colors[1]!!,
                    lightBlue = colors[2]!!,
                    background = colors[3]!!,
                    accent = colors[4]!!,
                )
            }
        }
    }
    return AndlePalettes.first()
}

@Immutable
data class AndleExtendedColors(
    val palette: AndlePalette,
    val isDark: Boolean,
    val glass: Color,
    val glassStrong: Color,
    val glassBorder: Color,
    val dock: Color,
    val onGlass: Color,
    val onGlassMuted: Color,
    val onWallpaper: Color,
    val wallpaperScrim: Color,
    val cardTints: List<Color>,
    val searchFill: Color,
)

internal fun buildExtendedColors(palette: AndlePalette, dark: Boolean, transparency: Int): AndleExtendedColors {
    val opacity = (transparency.coerceIn(20, 100)) / 100f
    val base = if (dark) lerp(palette.navy, Color(0xFF000000), 0.28f) else Color.White
    val tintedBase = if (dark) lerp(base, palette.lightBlue, 0.06f) else base
    val onGlass = if (dark) lerp(Color.White, palette.lightBlue, 0.3f) else palette.navy
    val cardBase = if (dark) lerp(palette.navy, Color.Black, 0.34f) else Color.White
    val tintAmount = if (dark) 0.72f else 0.84f
    return AndleExtendedColors(
        palette = palette,
        isDark = dark,
        glass = tintedBase.copy(alpha = (opacity * 0.78f).coerceIn(0.18f, 0.92f)),
        glassStrong = tintedBase.copy(alpha = (opacity * 0.95f).coerceIn(0.3f, 0.98f)),
        glassBorder = if (dark) palette.lightBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.55f),
        dock = tintedBase.copy(alpha = (opacity * 0.7f).coerceIn(0.16f, 0.9f)),
        onGlass = onGlass,
        onGlassMuted = onGlass.copy(alpha = 0.68f),
        onWallpaper = Color(0xFFF7FAFF),
        wallpaperScrim = lerp(palette.navy, Color.Black, 0.25f),
        cardTints = listOf(
            lerp(palette.primary, cardBase, tintAmount),
            lerp(palette.lightBlue, cardBase, if (dark) 0.78f else 0.62f),
            lerp(palette.accent, cardBase, tintAmount),
            lerp(palette.navy, cardBase, if (dark) 0.55f else 0.86f),
            lerp(lerp(palette.primary, palette.accent, 0.5f), cardBase, tintAmount),
        ),
        searchFill = if (dark) palette.lightBlue.copy(alpha = 0.12f) else palette.navy.copy(alpha = 0.06f),
    )
}

internal fun buildLightScheme(p: AndlePalette): ColorScheme {
    val surface = Color.White
    val surfaceVariant = lerp(p.lightBlue, p.background, 0.55f)
    val onSurfaceVariant = lerp(p.navy, p.background, 0.3f)
    val outline = lerp(p.navy, p.background, 0.62f)
    val outlineVariant = lerp(p.lightBlue, p.background, 0.45f)
    val error = Color(0xFFB3261E)
    return lightColorScheme(
        primary = p.primary,
        onPrimary = Color.White,
        primaryContainer = p.lightBlue,
        onPrimaryContainer = p.navy,
        inversePrimary = p.lightBlue,
        secondary = p.navy,
        onSecondary = Color.White,
        secondaryContainer = lerp(p.lightBlue, surface, 0.35f),
        onSecondaryContainer = p.navy,
        tertiary = p.accent,
        onTertiary = Color.White,
        tertiaryContainer = lerp(p.accent, surface, 0.8f),
        onTertiaryContainer = lerp(p.accent, p.navy, 0.55f),
        background = p.background,
        onBackground = p.navy,
        surface = surface,
        onSurface = p.navy,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = p.primary,
        inverseSurface = p.navy,
        inverseOnSurface = p.background,
        error = error,
        onError = Color.White,
        errorContainer = lerp(error, surface, 0.85f),
        onErrorContainer = lerp(error, p.navy, 0.5f),
        outline = outline,
        outlineVariant = outlineVariant,
        scrim = p.navy,
        surfaceBright = Color.White,
        surfaceDim = lerp(surface, p.lightBlue, 0.25f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = lerp(surface, p.background, 0.35f),
        surfaceContainer = lerp(surface, p.background, 0.65f),
        surfaceContainerHigh = lerp(surface, surfaceVariant, 0.55f),
        surfaceContainerHighest = surfaceVariant,
    )
}

internal fun buildDarkScheme(p: AndlePalette): ColorScheme {
    val background = lerp(p.navy, Color.Black, 0.52f)
    val surface = lerp(p.navy, Color.Black, 0.34f)
    val onSurface = lerp(Color.White, p.lightBlue, 0.35f)
    val primary = lerp(p.primary, Color.White, 0.38f)
    val onPrimary = lerp(p.navy, Color.Black, 0.55f)
    val surfaceVariant = lerp(p.navy, p.lightBlue, 0.14f)
    val onSurfaceVariant = lerp(Color.White, p.navy, 0.3f)
    val outline = lerp(p.lightBlue, p.navy, 0.5f)
    val outlineVariant = lerp(p.navy, p.lightBlue, 0.26f)
    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = lerp(p.primary, p.navy, 0.52f),
        onPrimaryContainer = lerp(p.lightBlue, Color.White, 0.15f),
        inversePrimary = p.primary,
        secondary = p.lightBlue,
        onSecondary = p.navy,
        secondaryContainer = lerp(p.navy, p.lightBlue, 0.24f),
        onSecondaryContainer = p.lightBlue,
        tertiary = lerp(p.accent, Color.White, 0.25f),
        onTertiary = lerp(p.navy, Color.Black, 0.5f),
        tertiaryContainer = lerp(p.accent, p.navy, 0.55f),
        onTertiaryContainer = lerp(p.accent, Color.White, 0.75f),
        background = background,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        inverseSurface = onSurface,
        inverseOnSurface = surface,
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410),
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFF9DEDC),
        outline = outline,
        outlineVariant = outlineVariant,
        scrim = Color.Black,
        surfaceBright = lerp(p.navy, p.lightBlue, 0.28f),
        surfaceDim = background,
        surfaceContainerLowest = lerp(p.navy, Color.Black, 0.62f),
        surfaceContainerLow = lerp(p.navy, Color.Black, 0.46f),
        surfaceContainer = surface,
        surfaceContainerHigh = lerp(p.navy, Color.Black, 0.2f),
        surfaceContainerHighest = lerp(p.navy, p.lightBlue, 0.1f),
    )
}
