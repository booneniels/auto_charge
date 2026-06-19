package com.autocharge.app.ui.settings

import app.cash.turbine.test
import com.autocharge.app.data.ChargingPointTester
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.data.SecretRepository
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.domain.LatchState
import com.autocharge.app.domain.MonitoringConfig
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val configRepo: ConfigRepository = mockk(relaxed = true)
    private val secretRepo: SecretRepository = mockk(relaxed = true)
    private val tester: ChargingPointTester = mockk(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { configRepo.config } returns MutableStateFlow(MonitoringConfig())
        coEvery { secretRepo.hasApiKey() } returns false
        coEvery { secretRepo.apiKey() } returns null
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun newVm() = SettingsViewModel(configRepo, secretRepo, tester)

    @Test
    fun `fresh install starts in Empty phase`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.state.test {
            val item = expectMostRecentItem()
            assertEquals(SettingsUiState.Phase.Empty, item.phase)
            assertEquals("", item.startUrl)
            assertEquals("", item.stopUrl)
            assertEquals("", item.apiKey)
            assertFalse(item.hasPersistedKey)
            assertFalse(item.canSave)
            assertFalse(item.canTest)
        }
    }

    @Test
    fun `existing config starts in Content phase with masked key`() = runTest(dispatcher) {
        coEvery { configRepo.config } returns MutableStateFlow(
            MonitoringConfig(
                startUrl = "https://charger.local/start",
                stopUrl = "https://charger.local/stop",
            ),
        )
        coEvery { secretRepo.hasApiKey() } returns true
        val vm = newVm()
        advanceUntilIdle()
        vm.state.test {
            val item = expectMostRecentItem()
            assertEquals(SettingsUiState.Phase.Content, item.phase)
            assertEquals("https://charger.local/start", item.startUrl)
            assertEquals("https://charger.local/stop", item.stopUrl)
            assertEquals("", item.apiKey, "API key must NEVER be hydrated into state")
            assertTrue(item.hasPersistedKey)
        }
    }

    @Test
    fun `http URL is accepted for both endpoints`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("http://charger.local/on")
        vm.onStopUrlChange("http://charger.local/off")
        vm.state.test {
            val item = expectMostRecentItem()
            assertNull(item.startUrlError)
            assertNull(item.stopUrlError)
            assertTrue(item.canSave)
            assertTrue(item.canTest)
        }
    }

    @Test
    fun `unsupported scheme is rejected on start URL`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("ftp://charger.local")
        vm.state.test {
            val item = expectMostRecentItem()
            // OkHttp's parser rejects non-http(s) schemes as malformed, so we
            // surface that — either way, the URL is invalid and Save is off.
            assertEquals(SettingsUiState.UrlError.Malformed, item.startUrlError)
            assertFalse(item.canSave)
            assertFalse(item.canTest)
        }
    }

    @Test
    fun `malformed start URL is rejected`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("not a url")
        vm.state.test {
            assertEquals(SettingsUiState.UrlError.Malformed, expectMostRecentItem().startUrlError)
        }
    }

    @Test
    fun `both valid URLs enable Save and Test`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("https://charger.local/on")
        vm.onStopUrlChange("https://charger.local/off")
        vm.onApiKeyChange("k")
        vm.state.test {
            val item = expectMostRecentItem()
            assertNull(item.startUrlError)
            assertNull(item.stopUrlError)
            assertNull(item.apiKeyError)
            assertTrue(item.canSave)
            assertTrue(item.canTest)
        }
    }

    @Test
    fun `onSave persists both URLs and API key and emits Saved transient`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("https://charger.local/on/")
        vm.onStopUrlChange("https://charger.local/off/")
        vm.onApiKeyChange("token-1")
        vm.onSave()
        advanceUntilIdle()
        coVerify {
            configRepo.setUrls(
                "https://charger.local/on",
                "https://charger.local/off",
            )
        }
        coVerify { secretRepo.setApiKey("token-1") }
        vm.state.test {
            val item = expectMostRecentItem()
            assertEquals("", item.apiKey, "API key value must be cleared from state after save")
            assertFalse(item.isDirty)
            assertEquals(SettingsUiState.TransientMessage.Saved, item.transient)
            assertEquals(SettingsUiState.Phase.Content, item.phase)
            assertTrue(item.hasPersistedKey)
        }
    }

    @Test
    fun `onSave with invalid URL surfaces FixErrorsAbove and does NOT persist`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("not a url")
        vm.onStopUrlChange("https://charger.local/off")
        vm.onApiKeyChange("token-1")
        vm.onSave()
        advanceUntilIdle()
        coVerify(exactly = 0) { configRepo.setUrls(any(), any()) }
        coVerify(exactly = 0) { secretRepo.setApiKey(any()) }
        vm.state.test {
            assertEquals(
                SettingsUiState.TransientMessage.FixErrorsAbove,
                expectMostRecentItem().transient,
            )
        }
    }

    @Test
    fun `onClear resets state and turns monitoring off`() = runTest(dispatcher) {
        coEvery { configRepo.config } returns MutableStateFlow(
            MonitoringConfig(
                enabled = true,
                startUrl = "https://charger.local/start",
                stopUrl = "https://charger.local/stop",
                latchState = LatchState.BetweenThresholds,
            ),
        )
        coEvery { secretRepo.hasApiKey() } returns true
        val vm = newVm()
        advanceUntilIdle()
        vm.onClear()
        advanceUntilIdle()
        coVerify { configRepo.setUrls(null, null) }
        coVerify { configRepo.setEnabled(false) }
        coVerify { secretRepo.setApiKey(null) }
        vm.state.test {
            val item = expectMostRecentItem()
            assertEquals(SettingsUiState.Phase.Empty, item.phase)
            assertEquals("", item.startUrl)
            assertEquals("", item.stopUrl)
            assertFalse(item.hasPersistedKey)
            assertEquals(SettingsUiState.TransientMessage.Cleared, item.transient)
        }
    }

    @Test
    fun `onTestConnection success emits TestSuccess and does NOT touch repositories`() =
        runTest(dispatcher) {
            coEvery { tester.testConnection(any(), any()) } returns
                ChargingPointTester.Result(success = true, httpStatus = 204)
            val vm = newVm()
            advanceUntilIdle()
            vm.onStartUrlChange("https://charger.local/on")
            vm.onApiKeyChange("k")
            vm.onTestConnection()
            advanceUntilIdle()
            coVerify(exactly = 0) { configRepo.setUrls(any(), any()) }
            coVerify(exactly = 0) { secretRepo.setApiKey(any()) }
            vm.state.test {
                assertEquals(
                    SettingsUiState.TransientMessage.TestSuccess,
                    expectMostRecentItem().transient,
                )
            }
        }

    @Test
    fun `onTestConnection unauthorized surfaces failure reason`() = runTest(dispatcher) {
        coEvery { tester.testConnection(any(), any()) } returns
            ChargingPointTester.Result(
                success = false,
                httpStatus = 401,
                failureCode = FailureCode.UNAUTHORIZED,
            )
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("https://charger.local/on")
        vm.onApiKeyChange("k")
        vm.onTestConnection()
        advanceUntilIdle()
        vm.state.test {
            val item = expectMostRecentItem()
            val transient = item.transient
            assertTrue(transient is SettingsUiState.TransientMessage.TestFailure)
            assertTrue((transient as SettingsUiState.TransientMessage.TestFailure)
                .reason.contains("unauthorized"))
        }
    }

    @Test
    fun `onTestConnection is no-op when fields are invalid`() = runTest(dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onStartUrlChange("not a url")
        vm.onApiKeyChange("k")
        vm.onTestConnection()
        advanceUntilIdle()
        coVerify(exactly = 0) { tester.testConnection(any(), any()) }
    }
}
