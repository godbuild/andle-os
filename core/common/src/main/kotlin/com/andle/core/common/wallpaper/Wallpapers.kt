package com.andle.core.common.wallpaper

/** Built-in Andle wallpapers. They ship as JPEG assets so the launcher works offline. */
data class BuiltInWallpaper(val id: String, val name: String, val asset: String)

object BuiltInWallpapers {
    const val SYSTEM_ID = "system"
    const val CUSTOM_ID = "custom"
    const val BUILT_IN_PREFIX = "builtin:"

    val all: List<BuiltInWallpaper> = listOf(
        BuiltInWallpaper("andle", "Andle Blue", "wallpapers/andle.jpg"),
        BuiltInWallpaper("dune", "Dune", "wallpapers/dune.jpg"),
        BuiltInWallpaper("tide", "Tide", "wallpapers/tide.jpg"),
        BuiltInWallpaper("grove", "Grove", "wallpapers/grove.jpg"),
        BuiltInWallpaper("night", "Night", "wallpapers/night.jpg"),
    )

    fun byId(id: String): BuiltInWallpaper? = all.firstOrNull { it.id == id }

    fun builtInKey(id: String): String = BUILT_IN_PREFIX + id

    /** Parses a stored wallpaper preference: "system", "custom" or "builtin:<id>". */
    fun fromKey(key: String): BuiltInWallpaper? =
        if (key.startsWith(BUILT_IN_PREFIX)) byId(key.removePrefix(BUILT_IN_PREFIX)) else null

    fun isCustom(key: String): Boolean = key == CUSTOM_ID

    fun isSystem(key: String): Boolean = key.isBlank() || key == SYSTEM_ID
}

/** The resolved accent colors used where Compose's MaterialTheme is not available (overlay views). */
object ThemeAccents {
    private val primaries: Map<String, Long> = mapOf(
        "andle" to 0xFF3976C6,
        "harbor" to 0xFF1F7A8C,
        "ember" to 0xFFC2455F,
        "grove" to 0xFF2E7D5B,
        "amber" to 0xFFB7791F,
        "graphite" to 0xFF4A566A,
    )

    /** ARGB color of the primary brand color for a palette id, including wallpaper-derived palettes. */
    fun primary(accentId: String): Long {
        primaries[accentId]?.let { return it }
        if (accentId.startsWith("custom:")) {
            val parts = accentId.removePrefix("custom:").split("_")
            if (parts.size == 5) {
                parts[1].toLongOrNull(16)?.let { return 0xFF000000L or it }
            }
        }
        return primaries.getValue("andle")
    }
}
