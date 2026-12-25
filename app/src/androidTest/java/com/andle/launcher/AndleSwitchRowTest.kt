package com.andle.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.andle.core.designsystem.components.AndleSwitchRow
import com.andle.core.designsystem.theme.AndleTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndleSwitchRowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun switchRowTogglesWhenTheRowIsClicked() {
        var checked by mutableStateOf(false)
        composeRule.setContent {
            AndleTheme {
                AndleSwitchRow(
                    title = "Show app labels",
                    checked = checked,
                    onCheckedChange = { checked = it },
                )
            }
        }

        composeRule.onNodeWithText("Show app labels").assertIsDisplayed()
        composeRule.onNodeWithText("Show app labels").performClick()

        assertTrue(checked)
    }
}
