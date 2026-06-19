package com.autocharge.app.ui.settings

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.autocharge.app.HiltTestActivity
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.data.SecretRepository
import com.autocharge.app.ui.theme.AutoChargeTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Filling in a valid URL + API key and tapping Save persists both stores and
 * navigates back. The persisted URL is normalized (trailing slash trimmed).
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SettingsSaveUiTest {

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
            configRepository.setUrls(null, null)
            secretRepository.setApiKey(null)
        }
    }

    @Test
    fun save_persists_url_and_key_and_navigates_back() {
        composeRule.setContent {
            AutoChargeTheme {
                SettingsScreen(onNavigateBack = { navigatedBack = true })
            }
        }
        composeRule.onNodeWithTag(SettingsTestTags.START_URL_FIELD)
            .performTextInput("https://charger.local/start/")
        composeRule.onNodeWithTag(SettingsTestTags.STOP_URL_FIELD)
            .performTextInput("https://charger.local/stop/")
        composeRule.onNodeWithTag(SettingsTestTags.API_KEY_FIELD)
            .performTextInput("token-1")
        composeRule.onNodeWithTag(SettingsTestTags.SAVE_BUTTON).assertIsEnabled()
        composeRule.onNodeWithTag(SettingsTestTags.SAVE_BUTTON).performClick()
        composeRule.waitUntil(timeoutMillis = 2_000) { navigatedBack }

        runBlocking {
            val persisted = configRepository.config.first()
            assertEquals("https://charger.local/start", persisted.startUrl)
            assertEquals("https://charger.local/stop", persisted.stopUrl)
            assertTrue(secretRepository.hasApiKey())
        }
    }
}
