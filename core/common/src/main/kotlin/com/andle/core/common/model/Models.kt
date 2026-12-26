package com.andle.core.common.model

enum class AppCategory(val key: String, val displayName: String) {
    SOCIAL("social", "Social"),
    PRODUCTIVITY("productivity", "Productivity"),
    ENTERTAINMENT("entertainment", "Entertainment"),
    GAMES("games", "Games"),
    EDUCATION("education", "Education"),
    FINANCE("finance", "Finance"),
    UTILITIES("utilities", "Utilities"),
    PHOTOGRAPHY("photography", "Photography"),
    COMMUNICATION("communication", "Communication"),
    OTHER("other", "Other");

    companion object {
        fun fromKey(key: String): AppCategory = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val category: AppCategory,
    val isSystem: Boolean,
) {
    val appKey: String get() = appKey(packageName, activityName)
}

fun appKey(packageName: String, activityName: String): String = "$packageName/$activityName"

val String.appKeyPackage: String get() = substringBefore('/')

val String.appKeyActivity: String get() = substringAfter('/', missingDelimiterValue = "")

enum class ThemeMode { SYSTEM, LIGHT, DARK;
    companion object {
        fun fromKey(key: String): ThemeMode = entries.firstOrNull { it.name == key } ?: SYSTEM
    }
}

enum class NavigationMode { GESTURES, THREE_BUTTON;
    companion object {
        fun fromKey(key: String): NavigationMode = entries.firstOrNull { it.name == key } ?: GESTURES
    }
}

enum class DockSide { LEFT, RIGHT;
    companion object {
        fun fromKey(key: String): DockSide = entries.firstOrNull { it.name == key } ?: RIGHT
    }
}

enum class HomeItemType { APP, FOLDER, WIDGET, SMART_STACK }

enum class FolderStyle { GLASS, SOLID, OUTLINED;
    companion object {
        fun fromKey(key: String): FolderStyle = entries.firstOrNull { it.name == key } ?: GLASS
    }
}

enum class ClockStyle { STACKED, INLINE;
    companion object {
        fun fromKey(key: String): ClockStyle = entries.firstOrNull { it.name == key } ?: STACKED
    }
}

enum class WidgetRotation { OFF, MINUTES_5, MINUTES_15, MINUTES_30, HOURLY;
    companion object {
        fun fromKey(key: String): WidgetRotation = entries.firstOrNull { it.name == key } ?: MINUTES_15

        /** Rotation choices in the order they are offered; five minutes comes before fifteen. */
        val selectable: List<WidgetRotation> = listOf(OFF, MINUTES_5, MINUTES_15, MINUTES_30, HOURLY)
    }

    fun label(): String = when (this) {
        OFF -> "Off"
        MINUTES_5 -> "5 min"
        MINUTES_15 -> "15 min"
        MINUTES_30 -> "30 min"
        HOURLY -> "Hourly"
    }

    val intervalSeconds: Int
        get() = when (this) {
            OFF -> 0
            MINUTES_5 -> 5 * 60
            MINUTES_15 -> 15 * 60
            MINUTES_30 -> 30 * 60
            HOURLY -> 60 * 60
        }
}

enum class SmartStackStyle { GLASS, SOLID;
    companion object {
        fun fromKey(key: String): SmartStackStyle = entries.firstOrNull { it.name == key } ?: GLASS
    }
}

