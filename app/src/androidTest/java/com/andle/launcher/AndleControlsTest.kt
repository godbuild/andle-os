package com.andle.launcher

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.andle.core.designsystem.components.AndleChoiceField
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleValueRow
import com.andle.core.designsystem.theme.AndleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndleControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun themeModeChoiceReportsTheSelectedOption() {
        var selected = -1
        composeRule.setContent {
            AndleTheme {
                AndleChoiceField(
                    title = "Theme mode",
                    options = listOf("Automatic", "Light", "Dark"),
                    selectedIndex = 0,
                    onSelect = { selected = it },
                )
            }
        }

        composeRule.onNodeWithText("Theme mode").assertExists()
        composeRule.onNodeWithText("Dark").performClick()

        assertEquals(2, selected)
    }

    @Test
    fun filterChipInvokesItsCallback() {
        var clicks = 0
        composeRule.setContent {
            AndleTheme {
                AndleFilterChip(text = "Wi-Fi", selected = true, onClick = { clicks++ })
            }
        }

        composeRule.onNodeWithText("Wi-Fi").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun valueRowShowsItsValueAndHandlesClicks() {
        var clicked = false
        composeRule.setContent {
            AndleTheme {
                AndleValueRow(
                    title = "Clear local usage data",
                    value = "Clear",
                    onClick = { clicked = true },
                )
            }
        }

        composeRule.onNodeWithText("Clear").assertExists()
        composeRule.onNodeWithText("Clear local usage data").performClick()
        assertTrue(clicked)
    }
}
