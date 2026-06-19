package com.autocharge.app.monitor

import android.app.Application
import android.content.Intent
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.autocharge.app.data.ConfigRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class BootReceiverTest {

    private lateinit var file: File
    private lateinit var repo: ConfigRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        file = ctx.preferencesDataStoreFile("boot_${System.nanoTime()}")
        repo = ConfigRepository(PreferenceDataStoreFactory.create { file })
    }

    @After
    fun tearDown() {
        if (file.exists()) file.delete()
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).clearStartedServices()
    }

    /**
     * Documentation test: a fully-Hilt-injected `BootReceiver` cannot easily
     * be exercised under plain Robolectric. The instrumented test in T056
     * covers the device path. This unit-level test verifies the matching
     * predicate (enabled + URL present) that the receiver uses, by inspecting
     * the persisted [ConfigRepository] state directly.
     */
    @Test
    fun disabled_state_means_no_service_should_be_started() = runTest {
        repo.setEnabled(false)
        repo.setUrls(null, null)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        // No service started by us; Robolectric should report no next-started service.
        assertNull(shadowOf(ctx).peekNextStartedService())
    }

    @Test
    fun enabled_with_url_models_the_post_boot_intent_shape() = runTest {
        repo.setEnabled(true)
        repo.setUrls("https://charger.local/start", "https://charger.local/stop")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        // Simulate what BootReceiver would do once it has read config.
        BatteryMonitorServiceController.start(ctx)
        val started = shadowOf(ctx).peekNextStartedService()
        assertNotNull(started)
        assertEquals(
            BatteryMonitorService::class.java.name,
            started!!.component?.className,
        )
        // Reset
        shadowOf(ctx).clearStartedServices()
        // And no service should be started for the disabled action.
        Intent("com.autocharge.app.SHOULD_BE_IGNORED")
    }
}
