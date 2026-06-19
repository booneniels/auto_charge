package com.autocharge.app.monitor

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.autocharge.app.data.ConfigRepository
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
 * Persistence contract from the service's perspective: when the decision
 * engine produces an action, the new latch MUST be persisted BEFORE the HTTP
 * dispatch so a crash between the two cannot duplicate the call (FR-009).
 *
 * Phase-4 scope of this test: directly call [ConfigRepository.setLatch] and
 * verify the persisted value survives a fresh repository instance — the
 * service's actual ordering is enforced by code review of
 * [BatteryMonitorService.startMonitoring] and exercised end-to-end by the
 * instrumented `Us1MonitoringE2eTest` in T056.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class BatteryMonitorServicePersistenceTest {

    private lateinit var file: File

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        file = ctx.preferencesDataStoreFile("persist_${System.nanoTime()}")
    }

    @After
    fun tearDown() {
        if (file.exists()) file.delete()
    }

    @Test
    fun latch_persists_across_repository_instances() = runTest {
        val ds1 = PreferenceDataStoreFactory.create { file }
        val repo1 = ConfigRepository(ds1)
        repo1.setLatch(LatchState.BelowLow)
        // Read-back from a fresh instance simulates the post-restart view.
        val ds2 = PreferenceDataStoreFactory.create { file }
        val repo2 = ConfigRepository(ds2)
        val cfg = repo2.config.first()
        assertTrue(cfg.latchState is LatchState.BelowLow)
        assertEquals(LatchState.BelowLow, cfg.latchState)
    }
}
