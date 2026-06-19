package com.autocharge.app.domain

/**
 * Pure-Kotlin decision core. Maps `(sample, config, lastState)` to a [Decision].
 *
 * Latch-state machine (see [data-model.md §2]):
 *
 *  - `Unknown` → emits a single `Start` if and only if the first observed sample
 *    is strictly below `low`. Otherwise classifies into the right bucket WITHOUT
 *    emitting a call (spec edge case: enabling the switch never assumes the
 *    charger's current state).
 *  - `BelowLow` → no further calls while still below `low`; transitions to
 *    `BetweenThresholds` on the first sample `>= low` (no call).
 *  - `BetweenThresholds` → no call while inside the bracket. On `< low`:
 *    transition to `BelowLow` AND emit `Start`. On `> high`: transition to
 *    `AboveHigh` AND emit `Stop`.
 *  - `AboveHigh` → no further calls while still above `high`; transitions to
 *    `BetweenThresholds` on the first sample `<= high` (no call).
 *
 * If `config.enabled` is `false`, every call returns `Decision(None, Unknown)`.
 * Thresholds must be validated (`low < high`) by the caller; the engine assumes
 * a valid pair.
 */
object ChargingDecisionEngine {

    fun decide(
        sample: BatterySample,
        config: MonitoringConfig,
        lastState: LatchState,
    ): Decision {
        if (!config.enabled) return Decision(ChargingAction.None, LatchState.Unknown)
        val pct = sample.percent
        val low = config.lowThreshold
        val high = config.highThreshold

        return when (lastState) {
            LatchState.Unknown -> firstSample(pct, low, high)
            LatchState.BelowLow -> fromBelow(pct, low)
            LatchState.BetweenThresholds -> fromBetween(pct, low, high)
            LatchState.AboveHigh -> fromAbove(pct, high)
        }
    }

    private fun firstSample(pct: Int, low: Int, high: Int): Decision = when {
        pct < low -> Decision(ChargingAction.Start(pct), LatchState.BelowLow)
        pct > high -> Decision(ChargingAction.None, LatchState.AboveHigh)
        else -> Decision(ChargingAction.None, LatchState.BetweenThresholds)
    }

    private fun fromBelow(pct: Int, low: Int): Decision = when {
        pct < low -> Decision(ChargingAction.None, LatchState.BelowLow)
        else -> Decision(ChargingAction.None, LatchState.BetweenThresholds)
    }

    private fun fromBetween(pct: Int, low: Int, high: Int): Decision = when {
        pct < low -> Decision(ChargingAction.Start(pct), LatchState.BelowLow)
        pct > high -> Decision(ChargingAction.Stop(pct), LatchState.AboveHigh)
        else -> Decision(ChargingAction.None, LatchState.BetweenThresholds)
    }

    private fun fromAbove(pct: Int, high: Int): Decision = when {
        pct > high -> Decision(ChargingAction.None, LatchState.AboveHigh)
        else -> Decision(ChargingAction.None, LatchState.BetweenThresholds)
    }
}
