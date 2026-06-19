package com.autocharge.app.monitor

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.autocharge.app.data.ConfigRepository
import com.autocharge.app.domain.BatterySample
import com.autocharge.app.domain.ChargingAction
import com.autocharge.app.domain.ChargingDecisionEngine
import com.autocharge.app.domain.LatchState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Confirms FR-017 + research §3:
 *
 *  - Saving new thresholds via [ConfigRepository.setThresholds] is atomic AND
 *    resets [LatchState] to [LatchState.Unknown] in the same DataStore
 *    transaction (so the next sample re-evaluates from a clean slate).
 *  - The next decision engine call against the new config respects the
 *    updated thresholds — no service restart required.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ThresholdHotSwapTest {

    private lateinit var file: File
    private lateinit var repo: ConfigRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        file = ctx.preferencesDataStoreFile("hotswap_${System.nanoTime()}")
        repo = ConfigRepository(PreferenceDataStoreFactory.create { file })
    }

    @After
    fun tearDown() {
        if (file.exists()) file.delete()
    }

    @Test
    fun setThresholds_atomically_resets_latch_to_unknown() = runTest {
        // Arrange: monitor was previously latched BelowLow
        repo.setEnabled(true)
        repo.setLatch(LatchState.BelowLow)

        // Act: user changes thresholds mid-run
        repo.setThresholds(low = 30, high = 70)

        // Assert: thresholds + latch reset in the SAME observed config
        val cfg = repo.config.first()
        assertEquals(30, cfg.lowThreshold)
        assertEquals(70, cfg.highThreshold)
        assertTrue(cfg.latchState is LatchState.Unknown)
    }

    @Test
    fun next_decision_uses_the_new_thresholds_without_restart() = runTest {
        repo.setEnabled(true)
        repo.setThresholds(low = 30, high = 70)
        val cfg = repo.config.first()

        // 25% is below 30% under the new thresholds — should fire Start.
        val d = ChargingDecisionEngine.decide(
            sample = BatterySample(25, 0L),
            config = cfg,
            lastState = cfg.latchState,
        )
        assertEquals(ChargingAction.Start(25), d.action)
        assertEquals(LatchState.BelowLow, d.newLatch)
    }
}
