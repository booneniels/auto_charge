package com.autocharge.app.data

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Custom thresholds survive a "process restart" simulated by recreating the
 * DataStore against the same backing file.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ThresholdPersistenceTest {

    private lateinit var file: File

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        file = ctx.preferencesDataStoreFile("persistence_${System.nanoTime()}")
    }

    @After
    fun tearDown() {
        if (file.exists()) file.delete()
    }

    @Test
    fun custom_thresholds_survive_a_simulated_process_restart() = runTest {
        // Process A writes
        val repoA = ConfigRepository(PreferenceDataStoreFactory.create { file })
        repoA.setThresholds(low = 35, high = 65)

        // Process B (fresh DataStore against the same file) reads
        val repoB = ConfigRepository(PreferenceDataStoreFactory.create { file })
        val cfg = repoB.config.first()
        assertEquals(35, cfg.lowThreshold)
        assertEquals(65, cfg.highThreshold)
    }
}
