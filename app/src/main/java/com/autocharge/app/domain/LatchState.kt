package com.autocharge.app.domain

/**
 * Persisted latch state of the decision engine. Survives process death so a
 * kill-and-restart cannot emit a duplicate start/stop call.
 *
 * See [data-model.md §2] for the transition table.
 */
sealed interface LatchState {
    data object Unknown : LatchState
    data object BelowLow : LatchState
    data object BetweenThresholds : LatchState
    data object AboveHigh : LatchState

    companion object {
        private const val SERIAL_UNKNOWN = "UNKNOWN"
        private const val SERIAL_BELOW_LOW = "BELOW_LOW"
        private const val SERIAL_BETWEEN = "BETWEEN"
        private const val SERIAL_ABOVE_HIGH = "ABOVE_HIGH"

        fun serialize(state: LatchState): String = when (state) {
            Unknown -> SERIAL_UNKNOWN
            BelowLow -> SERIAL_BELOW_LOW
            BetweenThresholds -> SERIAL_BETWEEN
            AboveHigh -> SERIAL_ABOVE_HIGH
        }

        fun parse(raw: String?): LatchState = when (raw) {
            SERIAL_BELOW_LOW -> BelowLow
            SERIAL_BETWEEN -> BetweenThresholds
            SERIAL_ABOVE_HIGH -> AboveHigh
            else -> Unknown
        }
    }
}
