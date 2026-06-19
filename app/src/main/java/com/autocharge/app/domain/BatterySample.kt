package com.autocharge.app.domain

/**
 * One observed battery reading from the platform. Not persisted.
 *
 * @property percent integer battery level in `0..100`
 * @property timestampMs wall-clock epoch ms at which the sample was observed
 *   (injected `Clock` in tests)
 */
data class BatterySample(
    val percent: Int,
    val timestampMs: Long,
)
