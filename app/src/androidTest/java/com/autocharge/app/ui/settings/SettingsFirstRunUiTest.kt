package com.autocharge.app.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.autocharge.app.HiltTestActivity
import com.autocharge.app.ui.theme.AutoChargeTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fresh-install state: Settings screen renders the Empty phase, Save is
 * disabled, and the Test connection button is disabled — per
 * [contracts/ui-contracts.md → Screen 2 state matrix].
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SettingsFirstRunUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun fresh_install_disables_save_and_test_buttons() {
        composeRule.setContent {
            AutoChargeTheme { SettingsScreen(onNavigateBack = {}) }
        }
        composeRule.onNodeWithTag(SettingsTestTags.SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsTestTags.SAVE_BUTTON).assertIsNotEnabled()
        composeRule.onNodeWithTag(SettingsTestTags.TEST_BUTTON).assertIsNotEnabled()
    }
}
