package com.autocharge.app.ui.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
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
 * Values outside 1–99 must be rejected inline with no save.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MainThresholdRangeUiTest {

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
    fun low_of_zero_is_rejected() {
        composeRule.setContent { AutoChargeTheme { MainScreen(onOpenSettings = {}) } }
        composeRule.onNodeWithTag(MainTestTags.LOW_FIELD).performTextClearance()
        composeRule.onNodeWithTag(MainTestTags.LOW_FIELD).performTextInput("0")
        composeRule.onNodeWithTag(MainTestTags.THRESHOLD_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(MainTestTags.SAVE_THRESHOLDS).assertIsNotEnabled()
    }

    @Test
    fun high_of_one_hundred_is_rejected() {
        composeRule.setContent { AutoChargeTheme { MainScreen(onOpenSettings = {}) } }
        composeRule.onNodeWithTag(MainTestTags.HIGH_FIELD).performTextClearance()
        composeRule.onNodeWithTag(MainTestTags.HIGH_FIELD).performTextInput("100")
        composeRule.onNodeWithTag(MainTestTags.THRESHOLD_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(MainTestTags.SAVE_THRESHOLDS).assertIsNotEnabled()
    }
}
