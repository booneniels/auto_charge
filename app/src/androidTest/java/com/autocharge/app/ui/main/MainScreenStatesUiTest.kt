package com.autocharge.app.ui.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.autocharge.app.HiltTestActivity
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.data.SecretRepository
import com.autocharge.app.ui.theme.AutoChargeTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies the screen reaches the Content state (switch enabled, thresholds
 * card visible) once URL + API key are persisted.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MainScreenStatesUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var secretRepository: SecretRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            configRepository.setUrls(
                "https://charger.local/start",
                "https://charger.local/stop",
            )
            secretRepository.setApiKey("token-1")
        }
    }

    @Test
    fun configured_main_enables_switch_and_renders_thresholds_card() {
        composeRule.setContent {
            AutoChargeTheme { MainScreen(onOpenSettings = {}) }
        }
        composeRule.onNodeWithTag(MainTestTags.SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(MainTestTags.SWITCH).assertIsEnabled()
        composeRule.onNodeWithTag(MainTestTags.LOW_FIELD).assertIsDisplayed()
        composeRule.onNodeWithTag(MainTestTags.HIGH_FIELD).assertIsDisplayed()
    }
}
