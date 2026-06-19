package com.autocharge.app.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.autocharge.app.domain.LatchState
import com.autocharge.app.domain.MonitoringConfig
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ConfigRepositoryTest {

    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var repo: ConfigRepository
    private lateinit var file: File

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        file = ctx.preferencesDataStoreFile("test_config_${System.nanoTime()}")
        dataStore = PreferenceDataStoreFactory.create { file }
        repo = ConfigRepository(dataStore)
    }

    @After
    fun tearDown() {
        if (file.exists()) file.delete()
    }

    @Test
    fun `default config has sensible defaults`() = runTest {
        repo.config.test {
            val first = awaitItem()
            assertFalse(first.enabled)
            assertEquals(MonitoringConfig.DEFAULT_LOW, first.lowThreshold)
            assertEquals(MonitoringConfig.DEFAULT_HIGH, first.highThreshold)
            assertNull(first.startUrl)
            assertNull(first.stopUrl)
            assertNull(first.lastObservedPercent)
            assertTrue(first.latchState is LatchState.Unknown)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setThresholds updates values and resets latch`() = runTest {
        repo.setLatch(LatchState.BelowLow)
        repo.setThresholds(low = 25, high = 75)
        repo.config.test {
            val item = awaitItem()
            assertEquals(25, item.lowThreshold)
            assertEquals(75, item.highThreshold)
            assertTrue(item.latchState is LatchState.Unknown)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setEnabled true persists and resets latch`() = runTest {
        repo.setLatch(LatchState.AboveHigh)
        repo.setEnabled(true)
        repo.config.test {
            val item = awaitItem()
            assertTrue(item.enabled)
            assertTrue(item.latchState is LatchState.Unknown)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setUrls persists trimmed values for both endpoints`() = runTest {
        repo.setUrls(
            startUrl = "https://charger.local/start  ",
            stopUrl = "  https://charger.local/stop",
        )
        repo.config.test {
            val item = awaitItem()
            assertEquals("https://charger.local/start", item.startUrl)
            assertEquals("https://charger.local/stop", item.stopUrl)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setLatch and setLastObserved round-trip without resetting other state`() = runTest {
        repo.setEnabled(true)
        repo.setLatch(LatchState.BetweenThresholds)
        repo.setLastObservedPercent(55)
        repo.config.test {
            val item = awaitItem()
            assertTrue(item.enabled)
            assertTrue(item.latchState is LatchState.BetweenThresholds)
            assertEquals(55, item.lastObservedPercent)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
