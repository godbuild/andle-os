package com.andle.feature.home

import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.InstalledApp
import com.andle.core.data.prefs.AndlePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDrawerRowsTest {

    private fun app(label: String, pkg: String) = InstalledApp(
        packageName = pkg,
        activityName = "$pkg.Main",
        label = label,
        category = AppCategory.OTHER,
        isSystem = false,
    )

    private val camera = app("Camera", "com.example.camera")
    private val calendar = app("Calendar", "com.example.calendar")
    private val whatsapp = app("WhatsApp", "com.example.whatsapp")

    private val quietPrefs = AndlePreferences(
        showSuggestionsInLibrary = false,
        showRecentsRowInLibrary = false,
    )

    @Test
    fun `alphabetical sections become letter headers followed by app rows`() {
        val state = AppDrawerUiState(
            loaded = true,
            alphabetical = listOf(
                DrawerAlphabetSection('C', listOf(calendar, camera)),
                DrawerAlphabetSection('W', listOf(whatsapp)),
            ),
            prefs = quietPrefs,
        )

        val rows = buildDrawerRows(state)

        assertEquals(DrawerRow.Header("All apps", "3 apps installed"), rows.first())
        val letters = rows.filterIsInstance<DrawerRow.LetterHeader>().map { it.letter }
        assertEquals(listOf('C', 'W'), letters)
        val grids = rows.filterIsInstance<DrawerRow.AppGrid>()
        assertEquals(listOf(calendar, camera), grids[0].apps)
        assertEquals(listOf(whatsapp), grids[1].apps)
    }

    @Test
    fun `the A-Z rail points at the letter headers`() {
        val state = AppDrawerUiState(
            loaded = true,
            alphabetical = listOf(
                DrawerAlphabetSection('C', listOf(camera)),
                DrawerAlphabetSection('W', listOf(whatsapp)),
            ),
            prefs = quietPrefs,
        )

        val rows = buildDrawerRows(state)
        val index = drawerLetterIndex(rows)

        assertEquals(setOf('C', 'W'), index.keys)
        index.forEach { (letter, position) ->
            assertEquals(letter, (rows[position] as DrawerRow.LetterHeader).letter)
        }
    }

    @Test
    fun `category cards and an empty recents note are listed when enabled`() {
        val state = AppDrawerUiState(
            loaded = true,
            groups = listOf(DrawerCategoryGroup(AppCategory.OTHER, listOf(camera, calendar))),
            prefs = AndlePreferences(showSuggestionsInLibrary = false, showRecentsRowInLibrary = true),
        )

        val rows = buildDrawerRows(state)

        assertTrue(rows.any { it is DrawerRow.Header && it.title == "Recently used" })
        assertTrue(rows.any { it is DrawerRow.RecentEmpty })
        assertTrue(rows.any { it is DrawerRow.CategoryRow })
    }

    @Test
    fun `a loading drawer shows a placeholder instead of an empty list`() {
        val rows = buildDrawerRows(AppDrawerUiState(prefs = quietPrefs))
        assertEquals(listOf(DrawerRow.Loading), rows)
    }
}
