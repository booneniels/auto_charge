package com.autocharge.app.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChargingDecisionEngineTest {

    private val defaults = MonitoringConfig(enabled = true, lowThreshold = 20, highThreshold = 80)
    private fun sample(p: Int) = BatterySample(percent = p, timestampMs = 0L)

    @Test
    fun `disabled config always returns None Unknown`() {
        val cfg = defaults.copy(enabled = false)
        val d = ChargingDecisionEngine.decide(sample(10), cfg, LatchState.BelowLow)
        assertEquals(Decision(ChargingAction.None, LatchState.Unknown), d)
    }

    // ----- Unknown (first sample after enable / boot) -----

    @Test
    fun `first sample below low emits a single Start and latches BelowLow`() {
        val d = ChargingDecisionEngine.decide(sample(19), defaults, LatchState.Unknown)
        assertEquals(Decision(ChargingAction.Start(19), LatchState.BelowLow), d)
    }

    @Test
    fun `first sample between thresholds emits no call`() {
        val d = ChargingDecisionEngine.decide(sample(50), defaults, LatchState.Unknown)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    @Test
    fun `first sample above high emits no call`() {
        val d = ChargingDecisionEngine.decide(sample(85), defaults, LatchState.Unknown)
        assertEquals(Decision(ChargingAction.None, LatchState.AboveHigh), d)
    }

    @Test
    fun `first sample exactly at low does not emit Start`() {
        val d = ChargingDecisionEngine.decide(sample(20), defaults, LatchState.Unknown)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    @Test
    fun `first sample exactly at high does not emit Stop`() {
        val d = ChargingDecisionEngine.decide(sample(80), defaults, LatchState.Unknown)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    // ----- BelowLow latch -----

    @Test
    fun `still below low does not emit another Start`() {
        val d = ChargingDecisionEngine.decide(sample(15), defaults, LatchState.BelowLow)
        assertEquals(Decision(ChargingAction.None, LatchState.BelowLow), d)
    }

    @Test
    fun `reaching low transitions to Between without a call`() {
        val d = ChargingDecisionEngine.decide(sample(20), defaults, LatchState.BelowLow)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    // ----- Between latch -----

    @Test
    fun `crossing low downward emits Start and latches BelowLow`() {
        val d = ChargingDecisionEngine.decide(sample(19), defaults, LatchState.BetweenThresholds)
        assertEquals(Decision(ChargingAction.Start(19), LatchState.BelowLow), d)
    }

    @Test
    fun `crossing high upward emits Stop and latches AboveHigh`() {
        val d = ChargingDecisionEngine.decide(sample(81), defaults, LatchState.BetweenThresholds)
        assertEquals(Decision(ChargingAction.Stop(81), LatchState.AboveHigh), d)
    }

    @Test
    fun `still inside the bracket emits nothing`() {
        val d = ChargingDecisionEngine.decide(sample(50), defaults, LatchState.BetweenThresholds)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    @Test
    fun `sample exactly at high stays in Between`() {
        val d = ChargingDecisionEngine.decide(sample(80), defaults, LatchState.BetweenThresholds)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    @Test
    fun `sample exactly at low stays in Between`() {
        val d = ChargingDecisionEngine.decide(sample(20), defaults, LatchState.BetweenThresholds)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    // ----- AboveHigh latch -----

    @Test
    fun `still above high does not emit another Stop`() {
        val d = ChargingDecisionEngine.decide(sample(90), defaults, LatchState.AboveHigh)
        assertEquals(Decision(ChargingAction.None, LatchState.AboveHigh), d)
    }

    @Test
    fun `dropping to high transitions to Between without a call`() {
        val d = ChargingDecisionEngine.decide(sample(80), defaults, LatchState.AboveHigh)
        assertEquals(Decision(ChargingAction.None, LatchState.BetweenThresholds), d)
    }

    // ----- Same-percent oscillation: no duplicates -----

    @Test
    fun `repeated samples at the threshold do not duplicate calls`() {
        // After a Start at 19, repeated 19s yield nothing.
        var latch: LatchState = LatchState.Unknown
        repeat(5) {
            val d = ChargingDecisionEngine.decide(sample(19), defaults, latch)
            if (it == 0) {
                assertEquals(ChargingAction.Start(19), d.action)
            } else {
                assertEquals(ChargingAction.None, d.action)
            }
            latch = d.newLatch
        }
    }

    // ----- Custom thresholds -----

    @Test
    fun `custom thresholds 30 to 70 are respected`() {
        val cfg = defaults.copy(lowThreshold = 30, highThreshold = 70)
        val d1 = ChargingDecisionEngine.decide(sample(29), cfg, LatchState.BetweenThresholds)
        assertEquals(Decision(ChargingAction.Start(29), LatchState.BelowLow), d1)
        val d2 = ChargingDecisionEngine.decide(sample(71), cfg, LatchState.BetweenThresholds)
        assertEquals(Decision(ChargingAction.Stop(71), LatchState.AboveHigh), d2)
    }
}
