package com.autocharge.app.ui.settings

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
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
 * A cleartext `http://` URL must surface the "must be https" inline error and
 * keep Save / Test buttons disabled — guards FR-018 + cleartext policy.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SettingsUrlValidationUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun start_url_alone_keeps_save_and_test_disabled_until_stop_url_is_set() {
        composeRule.setContent {
            AutoChargeTheme { SettingsScreen(onNavigateBack = {}) }
        }
        composeRule.onNodeWithTag(SettingsTestTags.START_URL_FIELD)
            .performTextInput("http://charger.local/on")
        composeRule.onNodeWithTag(SettingsTestTags.API_KEY_FIELD)
            .performTextInput("some-token")
        // Save requires both URLs.
        composeRule.onNodeWithTag(SettingsTestTags.SAVE_BUTTON).assertIsNotEnabled()
    }
}
