package com.autocharge.app.data

import android.content.SharedPreferences
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Stores the charging-point API key in EncryptedSharedPreferences (Android
 * Keystore-backed AES-256). The key is treated as a secret throughout the app:
 *
 *  - NEVER cached in memory beyond the duration of a single read call
 *  - NEVER exposed as a Flow (read on demand at HTTP-dispatch time only)
 *  - NEVER written to logs, crash reports, or the action log (FR-018)
 *
 * Read/write happen on [Dispatchers.IO] because [SharedPreferences.edit] does
 * disk I/O.
 */
@Singleton
class SecretRepository @Inject constructor(
    private val prefs: SharedPreferences,
) {

    suspend fun apiKey(): String? = withContext(Dispatchers.IO) {
        prefs.getString(KEY_API_KEY, null)
    }

    suspend fun hasApiKey(): Boolean = withContext(Dispatchers.IO) {
        !prefs.getString(KEY_API_KEY, null).isNullOrBlank()
    }

    suspend fun setApiKey(value: String?) = withContext(Dispatchers.IO) {
        val trimmed = value?.trim()
        val editor = prefs.edit()
        if (trimmed.isNullOrEmpty()) editor.remove(KEY_API_KEY) else editor.putString(KEY_API_KEY, trimmed)
        editor.commit()
        Unit
    }

    companion object {
        const val STORE_NAME = "auto_charge_secrets"
        private const val KEY_API_KEY = "api_key"
    }
}
