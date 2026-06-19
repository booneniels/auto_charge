package com.autocharge.app.ui.main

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
 * Without a configured charger, the Main switch must render as disabled and
 * the "Charger not configured" CTA must surface (FR-018: explain why).
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MainSwitchPermissionUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun unconfigured_main_shows_disabled_switch_and_settings_cta() {
        composeRule.setContent {
            AutoChargeTheme { MainScreen(onOpenSettings = {}) }
        }
        composeRule.onNodeWithTag(MainTestTags.SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(MainTestTags.SWITCH).assertIsNotEnabled()
        composeRule.onNodeWithTag(MainTestTags.SETTINGS_CTA).assertIsDisplayed()
    }
}
