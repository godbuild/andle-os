package com.andle.core.common

import com.andle.core.common.backup.AndleBackup
import com.andle.core.common.backup.BackupFolder
import com.andle.core.common.backup.BackupJson
import com.andle.core.common.backup.BackupPreferences
import com.andle.core.common.classifier.AppCategoryClassifier
import com.andle.core.common.layout.GridMath
import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.AppUsageStat
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.suggestions.SuggestionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCategoryClassifierTest {

    @Test
    fun `known packages map to curated categories`() {
        assertEquals(AppCategory.COMMUNICATION, AppCategoryClassifier.classify("com.whatsapp", "WhatsApp"))
        assertEquals(AppCategory.SOCIAL, AppCategoryClassifier.classify("com.instagram.android", "Instagram"))
        assertEquals(AppCategory.FINANCE, AppCategoryClassifier.classify("com.revolut.revolut", "Revolut"))
        assertEquals(AppCategory.ENTERTAINMENT, AppCategoryClassifier.classify("com.spotify.music", "Spotify"))
    }

    @Test
    fun `platform category is used before keyword heuristics`() {
        assertEquals(
            AppCategory.GAMES,
            AppCategoryClassifier.classify("com.example.unknown", "My App", AppCategoryClassifier.PLATFORM_GAME),
        )
    }

    @Test
    fun `label keywords classify unknown packages`() {
        assertEquals(AppCategory.PHOTOGRAPHY, AppCategoryClassifier.classify("com.vendor.camera", "Camera"))
        assertEquals(AppCategory.FINANCE, AppCategoryClassifier.classify("com.vendor.money", "Money Bank"))
        assertEquals(AppCategory.OTHER, AppCategoryClassifier.classify("com.vendor.zzz", "Zzz"))
    }
}

class GridMathTest {

    @Test
    fun `cell width accounts for spacing`() {
        val width = GridMath.cellWidthDp(availableWidthDp = 380f, columns = 4, horizontalSpacingDp = 8f)
        assertEquals((380f - 24f) / 4f, width, 0.001f)
    }

    @Test
    fun `icon size never exceeds cell width`() {
        val cell = GridMath.cellWidthDp(300f, 6, 4f)
        val icon = GridMath.effectiveIconSizeDp(72f, cell)
        assertTrue(icon <= cell)
    }

    @Test
    fun `rows adapt to available height`() {
        val rows = GridMath.rowsThatFit(availableHeightDp = 500f, cellHeightDp = 88f, otherSectionsHeightDp = 100f)
        assertEquals(4, rows)
    }

    @Test
    fun `configured rows override adaptive rows`() {
        val spec = GridMath.gridSpec(
            availableWidthDp = 380f,
            availableHeightDp = 700f,
            columns = 4,
            configuredRows = 6,
            iconSizeDp = 56,
            horizontalSpacingDp = 6,
            verticalSpacingDp = 10,
            showLabels = true,
            otherSectionsHeightDp = 200f,
        )
        assertEquals(6, spec.rows)
        assertEquals(24, spec.itemsPerPage)
    }

    @Test
    fun `page count rounds up and never returns zero`() {
        assertEquals(1, GridMath.pageCount(0, 20))
        assertEquals(2, GridMath.pageCount(21, 20))
        assertEquals(3, GridMath.pageCount(41, 20))
    }
}

class SuggestionEngineTest {

    private val apps = listOf(
        app("com.whatsapp", AppCategory.COMMUNICATION),
        app("com.instagram.android", AppCategory.SOCIAL),
        app("com.spotify.music", AppCategory.ENTERTAINMENT),
        app("com.notion.id", AppCategory.PRODUCTIVITY),
    )

    private fun app(pkg: String, category: AppCategory) =
        InstalledApp(pkg, "$pkg.Main", pkg.substringAfterLast('.'), category, false)

    @Test
    fun `excluded apps are not suggested`() {
        val now = 1_000_000_000L
        val stats = listOf(AppUsageStat("com.whatsapp", 40, now - 1000))
        val result = SuggestionEngine.suggest(
            apps = apps,
            stats = stats,
            hourOfDay = 9,
            nowMillis = now,
            excludePackages = setOf("com.whatsapp"),
        )
        assertTrue(result.none { it.packageName == "com.whatsapp" })
    }

    @Test
    fun `frequently used apps rank above unused contextual apps`() {
        val now = 1_000_000_000L
        val stats = listOf(AppUsageStat("com.spotify.music", 30, now - 60_000))
        val result = SuggestionEngine.suggest(apps = apps, stats = stats, hourOfDay = 20, nowMillis = now)
        assertEquals("com.spotify.music", result.first().packageName)
    }

    @Test
    fun `recent apps follow last used time`() {
        val now = 1_000_000_000L
        val stats = listOf(
            AppUsageStat("com.whatsapp", 2, now - 10_000),
            AppUsageStat("com.notion.id", 9, now - 500),
        )
        val recent = SuggestionEngine.recentApps(apps, stats, 2)
        assertEquals("com.notion.id", recent.first().packageName)
    }

    @Test
    fun `greeting follows the hour of day`() {
        assertEquals("Good morning", SuggestionEngine.greeting(8))
        assertEquals("Good evening", SuggestionEngine.greeting(19))
        assertEquals("Good night", SuggestionEngine.greeting(2))
    }
}

class BackupJsonTest {

    @Test
    fun `backup round trips through json`() {
        val backup = AndleBackup(
            appVersion = "1.0.0",
            exportedAt = 123L,
            preferences = BackupPreferences(accentId = "ocean", gridColumns = 5),
            folders = listOf(BackupFolder(name = "Social", appKeys = listOf("com.instagram.android/com.instagram.android.Main"))),
        )
        val encoded = BackupJson.encode(backup)
        val decoded = BackupJson.decode(encoded)
        assertTrue(decoded.isSuccess)
        assertEquals("ocean", decoded.getOrThrow().preferences.accentId)
        assertEquals(5, decoded.getOrThrow().preferences.gridColumns)
        assertEquals(1, decoded.getOrThrow().folders.size)
    }

    @Test
    fun `invalid schema is rejected`() {
        val raw = BackupJson.encode(AndleBackup()).replace("\"schema\": 1", "\"schema\": 99")
        val decoded = BackupJson.decode(raw)
        assertTrue(decoded.isFailure)
        assertNotNull(decoded.exceptionOrNull())
    }
}
