package com.andle.core.common.suggestions

import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.AppUsageStat
import com.andle.core.common.model.InstalledApp

data class SuggestionConfig(
    val maxFrequent: Int = 4,
    val maxRecent: Int = 4,
    val maxContextual: Int = 4,
)

/**
 * Local-only suggestion engine. It never performs I/O; callers provide usage statistics
 * gathered from Android's UsageStatsManager and the current hour.
 * Usage statistics are keyed by package name because Android reports usage per package.
 */
object SuggestionEngine {

    private const val RECENCY_WINDOW_MS = 7L * 24 * 60 * 60 * 1000

    fun contextualCategories(hourOfDay: Int): Set<AppCategory> = when (hourOfDay) {
        in 5..10 -> setOf(AppCategory.COMMUNICATION, AppCategory.PRODUCTIVITY, AppCategory.UTILITIES)
        in 11..13 -> setOf(AppCategory.SOCIAL, AppCategory.COMMUNICATION, AppCategory.PRODUCTIVITY)
        in 14..17 -> setOf(AppCategory.PRODUCTIVITY, AppCategory.EDUCATION, AppCategory.COMMUNICATION)
        in 18..22 -> setOf(AppCategory.ENTERTAINMENT, AppCategory.SOCIAL, AppCategory.GAMES)
        else -> setOf(AppCategory.ENTERTAINMENT, AppCategory.SOCIAL)
    }

    fun greeting(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        in 18..22 -> "Good evening"
        else -> "Good night"
    }

    fun recentApps(apps: List<InstalledApp>, stats: List<AppUsageStat>, limit: Int): List<InstalledApp> {
        val byPackage = apps.associateBy { it.packageName }
        return stats.sortedByDescending { it.lastUsedAt }
            .mapNotNull { byPackage[it.packageName] }
            .distinctBy { it.packageName }
            .take(limit)
    }

    fun frequent(
        apps: List<InstalledApp>,
        stats: List<AppUsageStat>,
        excludePackages: Set<String> = emptySet(),
        limit: Int = 4,
    ): List<InstalledApp> {
        val byPackage = apps.associateBy { it.packageName }
        return stats.sortedByDescending { it.launches }
            .filter { it.launches > 0 && it.packageName !in excludePackages }
            .mapNotNull { stat -> byPackage[stat.packageName] }
            .distinctBy { it.packageName }
            .take(limit)
    }

    /**
     * Weighted score: launch count + recency bonus + contextual category boost.
     */
    fun suggest(
        apps: List<InstalledApp>,
        stats: List<AppUsageStat>,
        hourOfDay: Int,
        nowMillis: Long = System.currentTimeMillis(),
        excludePackages: Set<String> = emptySet(),
        config: SuggestionConfig = SuggestionConfig(),
        maxResults: Int = 6,
    ): List<InstalledApp> {
        if (apps.isEmpty()) return emptyList()
        val byPackage = apps.associateBy { it.packageName }
        val contextual = contextualCategories(hourOfDay)
        val maxLaunches = stats.maxOfOrNull { it.launches }?.coerceAtLeast(1) ?: 1

        val scored = LinkedHashMap<String, Double>()
        stats.forEach { stat ->
            if (stat.packageName in excludePackages) return@forEach
            val app = byPackage[stat.packageName] ?: return@forEach
            val launchScore = stat.launches.toDouble() / maxLaunches
            val age = (nowMillis - stat.lastUsedAt).coerceAtLeast(0L)
            val recencyScore = (1.0 - age.toDouble() / RECENCY_WINDOW_MS).coerceIn(0.0, 1.0)
            val contextScore = if (app.category in contextual) 0.35 else 0.0
            val score = launchScore * 0.6 + recencyScore * 0.5 + contextScore
            if (score > (scored[stat.packageName] ?: 0.0)) scored[stat.packageName] = score
        }

        // Contextual apps the user has not opened yet still surface, but below used apps.
        apps.filter { it.packageName !in excludePackages && it.packageName !in scored && it.category in contextual }
            .forEach { scored[it.packageName] = 0.12 }

        return scored.entries
            .sortedByDescending { it.value }
            .mapNotNull { byPackage[it.key] }
            .take(maxResults)
    }
}
