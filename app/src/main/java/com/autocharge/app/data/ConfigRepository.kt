package com.autocharge.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.autocharge.app.domain.LatchState
import com.autocharge.app.domain.MonitoringConfig
import com.autocharge.app.domain.validateThresholds
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Persists the non-secret [MonitoringConfig] in a Preferences DataStore.
 *
 * Source of truth for both the UI and the [BatteryMonitorService] — both observe
 * the same [config] flow so a threshold change takes effect immediately, with
 * no restart (satisfies FR-017).
 *
 * Writes that change either threshold reset [LatchState] to [LatchState.Unknown]
 * so the new range is evaluated cleanly with no spurious calls (data-model §2).
 */
@Singleton
class ConfigRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val config: Flow<MonitoringConfig> = dataStore.data.map { prefs ->
        MonitoringConfig(
            enabled = prefs[KEY_ENABLED] ?: false,
            lowThreshold = prefs[KEY_LOW] ?: MonitoringConfig.DEFAULT_LOW,
            highThreshold = prefs[KEY_HIGH] ?: MonitoringConfig.DEFAULT_HIGH,
            startUrl = prefs[KEY_START_URL],
            stopUrl = prefs[KEY_STOP_URL],
            lastObservedPercent = prefs[KEY_LAST_PCT],
            latchState = LatchState.parse(prefs[KEY_LATCH]),
        )
    }

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = enabled
            // Toggling ON or OFF resets the latch so we never assume the
            // charger's current state (spec Edge Cases).
            prefs[KEY_LATCH] = LatchState.serialize(LatchState.Unknown)
        }
    }

    /**
     * Atomically writes both thresholds AND resets latch to `Unknown`.
     *
     * Throws [IllegalArgumentException] if the pair fails [validateThresholds].
     */
    suspend fun setThresholds(low: Int, high: Int) {
        val error = validateThresholds(low, high)
        require(error == null) { "Invalid thresholds (low=$low, high=$high): $error" }
        dataStore.edit { prefs ->
            prefs[KEY_LOW] = low
            prefs[KEY_HIGH] = high
            prefs[KEY_LATCH] = LatchState.serialize(LatchState.Unknown)
        }
    }

    /**
     * Atomically writes both charging-point URLs. A `null`/blank value clears
     * the slot; an empty edit is a no-op.
     */
    suspend fun setUrls(startUrl: String?, stopUrl: String?) {
        val trimmedStart = startUrl?.trim()?.trimEnd('/')
        val trimmedStop = stopUrl?.trim()?.trimEnd('/')
        dataStore.edit { prefs ->
            if (trimmedStart.isNullOrEmpty()) prefs.remove(KEY_START_URL) else prefs[KEY_START_URL] = trimmedStart
            if (trimmedStop.isNullOrEmpty()) prefs.remove(KEY_STOP_URL) else prefs[KEY_STOP_URL] = trimmedStop
        }
    }

    suspend fun setLatch(state: LatchState) {
        dataStore.edit { prefs ->
            prefs[KEY_LATCH] = LatchState.serialize(state)
        }
    }

    suspend fun setLastObservedPercent(percent: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_PCT] = percent
        }
    }

    companion object {
        const val STORE_NAME = "auto_charge_config"
        private val KEY_ENABLED = booleanPreferencesKey("enabled")
        private val KEY_LOW = intPreferencesKey("low_threshold")
        private val KEY_HIGH = intPreferencesKey("high_threshold")
        private val KEY_START_URL = stringPreferencesKey("start_url")
        private val KEY_STOP_URL = stringPreferencesKey("stop_url")
        private val KEY_LAST_PCT = intPreferencesKey("last_observed_percent")
        private val KEY_LATCH = stringPreferencesKey("latch_state")
    }
}
