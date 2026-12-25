package com.andle.launcher

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.home.AndleNavBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndleNavBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun navBarButtonsInvokeBackHomeAndRecents() {
        var back = 0
        var home = 0
        var recents = 0
        composeRule.setContent {
            AndleTheme {
                AndleNavBar(
                    onBack = { back++ },
                    onHome = { home++ },
                    onRecents = { recents++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithContentDescription("Home").performClick()
        composeRule.onNodeWithContentDescription("Recents").performClick()

        assertEquals(1, back)
        assertEquals(1, home)
        assertEquals(1, recents)
    }
}
