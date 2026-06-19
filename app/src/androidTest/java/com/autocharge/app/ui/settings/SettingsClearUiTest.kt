package com.autocharge.app.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.autocharge.app.HiltTestActivity
import com.autocharge.app.R
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.data.SecretRepository
import com.autocharge.app.ui.theme.AutoChargeTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "Clear" (after confirmation) wipes both stores and disables monitoring.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SettingsClearUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var secretRepository: SecretRepository

    private var navigatedBack = false

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            configRepository.setUrls(
                "https://charger.local/start",
                "https://charger.local/stop",
            )
            configRepository.setEnabled(true)
            secretRepository.setApiKey("token-1")
        }
    }

    @Test
    fun clear_after_confirmation_wipes_both_stores() {
        composeRule.setContent {
            AutoChargeTheme {
                SettingsScreen(onNavigateBack = { navigatedBack = true })
            }
        }
        composeRule.onNodeWithTag(SettingsTestTags.CLEAR_BUTTON).performClick()
        // Confirmation dialog appears — find its primary action by string.
        val clearLabel = composeRule.activity.getString(R.string.action_clear)
        composeRule.onNodeWithText(clearLabel).assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 2_000) { navigatedBack }

        runBlocking {
            val cfg = configRepository.config.first()
            assertNull(cfg.startUrl)
            assertNull(cfg.stopUrl)
            assertFalse(cfg.enabled)
            assertFalse(secretRepository.hasApiKey())
        }
    }
}
