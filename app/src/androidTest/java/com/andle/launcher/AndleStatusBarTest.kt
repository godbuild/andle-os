package com.andle.launcher

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.home.HomeStatusBar
import com.andle.platform.model.SystemStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndleStatusBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun statusBarShowsDeviceStateWithoutNotificationOrControlCentreButtons() {
        composeRule.setContent {
            AndleTheme {
                HomeStatusBar(
                    status = SystemStatus(
                        timeMillis = 1_700_000_000_000L,
                        batteryLevel = 12,
                        isCharging = false,
                        wifiConnected = true,
                    ),
                    prefs = AndlePreferences(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Status", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Open Notification Centre", substring = true).assertDoesNotExist()
    }
}
