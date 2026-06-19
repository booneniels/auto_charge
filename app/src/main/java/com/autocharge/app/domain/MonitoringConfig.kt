package com.autocharge.app.domain

/**
 * Persisted, non-secret user configuration that drives the monitoring loop.
 *
 * Invariants (enforced by [validate]):
 *  - `1 <= lowThreshold <= 99`
 *  - `1 <= highThreshold <= 99`
 *  - `lowThreshold < highThreshold` (strictly)
 *
 * The `startUrl` / `stopUrl` here are the public, non-secret URLs hit verbatim
 * (as GETs) when the battery crosses the low / high thresholds respectively;
 * the optional API key lives in EncryptedSharedPreferences via
 * `SecretRepository` (never here).
 */
data class MonitoringConfig(
    val enabled: Boolean = false,
    val lowThreshold: Int = DEFAULT_LOW,
    val highThreshold: Int = DEFAULT_HIGH,
    val startUrl: String? = null,
    val stopUrl: String? = null,
    val lastObservedPercent: Int? = null,
    val latchState: LatchState = LatchState.Unknown,
) {
    val isFullyConfigured: Boolean
        get() = !startUrl.isNullOrBlank() && !stopUrl.isNullOrBlank()

    companion object {
        const val DEFAULT_LOW = 20
        const val DEFAULT_HIGH = 80
        const val MIN_PERCENT = 1
        const val MAX_PERCENT = 99
    }
}

sealed interface ValidationError {
    data object LowOutOfRange : ValidationError
    data object HighOutOfRange : ValidationError
    data object LowNotBelowHigh : ValidationError
}

/**
 * Validates the threshold pair. Returns null on success or the first
 * [ValidationError] encountered.
 */
fun validateThresholds(low: Int, high: Int): ValidationError? = when {
    low !in MonitoringConfig.MIN_PERCENT..MonitoringConfig.MAX_PERCENT ->
        ValidationError.LowOutOfRange
    high !in MonitoringConfig.MIN_PERCENT..MonitoringConfig.MAX_PERCENT ->
        ValidationError.HighOutOfRange
    low >= high -> ValidationError.LowNotBelowHigh
    else -> null
}
