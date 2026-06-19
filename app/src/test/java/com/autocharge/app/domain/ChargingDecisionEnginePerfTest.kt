package com.autocharge.app.domain

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * JVM-level performance probe for [ChargingDecisionEngine] (FR-Perf-001:
 * decision evaluation p95 ≤ 1 ms / sample).
 *
 * A full Androidx Microbenchmark module is overkill for a pure-Kotlin
 * function; this gives us a CI-runnable signal. The Macrobenchmark module
 * covers app-level startup timing.
 */
class ChargingDecisionEnginePerfTest {

    @Test
    fun decide_is_fast_enough_for_battery_event_rate() {
        val config = MonitoringConfig(
            enabled = true,
            startUrl = "https://x/start",
            stopUrl = "https://x/stop",
            lowThreshold = 20,
            highThreshold = 80,
            latchState = LatchState.Unknown,
            lastObservedPercent = null,
        )
        val sample = BatterySample(percent = 15, timestampMs = 0L)

        // Warm-up
        repeat(10_000) { ChargingDecisionEngine.decide(sample, config, LatchState.Unknown) }

        val iterations = 100_000
        val start = System.nanoTime()
        repeat(iterations) {
            ChargingDecisionEngine.decide(sample, config, LatchState.Unknown)
        }
        val elapsedNs = System.nanoTime() - start
        val perCallUs = (elapsedNs / iterations) / 1_000.0
        // Budget: well under 1ms (1000µs) per call.
        assertTrue(perCallUs < 250.0, "decide() took ${perCallUs}µs/call (budget 250µs)")
    }
}
