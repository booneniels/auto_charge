package com.autocharge.app.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class SecretRepositoryTest {

    private lateinit var repo: SecretRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // EncryptedSharedPreferences requires the keystore which is not available on
        // the JVM-only Robolectric environment. The SecretRepository contract only
        // requires SharedPreferences semantics, so we substitute a plain instance
        // here — the encryption layer is wired by Hilt in production and exercised
        // by the instrumented (androidTest) suite separately.
        val prefs = ctx.getSharedPreferences("test_secrets_${System.nanoTime()}", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        repo = SecretRepository(prefs)
    }

    @Test
    fun `apiKey returns null when not set`() = runTest {
        assertNull(repo.apiKey())
        assertFalse(repo.hasApiKey())
    }

    @Test
    fun `setApiKey persists and is readable`() = runTest {
        repo.setApiKey("super-secret-token")
        assertEquals("super-secret-token", repo.apiKey())
        assertTrue(repo.hasApiKey())
    }

    @Test
    fun `setApiKey with empty string clears the key`() = runTest {
        repo.setApiKey("anything")
        repo.setApiKey("")
        assertNull(repo.apiKey())
        assertFalse(repo.hasApiKey())
    }

    @Test
    fun `setApiKey trims whitespace`() = runTest {
        repo.setApiKey("  padded-key  ")
        assertEquals("padded-key", repo.apiKey())
    }
}
