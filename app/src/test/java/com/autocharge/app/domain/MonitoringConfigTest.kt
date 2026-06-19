package com.autocharge.app.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MonitoringConfigTest {

    @Test
    fun `defaults match spec`() {
        val cfg = MonitoringConfig()
        assertEquals(false, cfg.enabled)
        assertEquals(20, cfg.lowThreshold)
        assertEquals(80, cfg.highThreshold)
        assertNull(cfg.startUrl)
        assertNull(cfg.stopUrl)
        assertNull(cfg.lastObservedPercent)
        assertEquals(LatchState.Unknown, cfg.latchState)
    }

    @Test
    fun `validateThresholds accepts a well-formed pair`() {
        assertNull(validateThresholds(low = 20, high = 80))
        assertNull(validateThresholds(low = 1, high = 99))
        assertNull(validateThresholds(low = 30, high = 31))
    }

    @Test
    fun `validateThresholds rejects low equal to high`() {
        assertEquals(ValidationError.LowNotBelowHigh, validateThresholds(50, 50))
    }

    @Test
    fun `validateThresholds rejects low greater than high`() {
        assertEquals(ValidationError.LowNotBelowHigh, validateThresholds(80, 20))
    }

    @Test
    fun `validateThresholds rejects out-of-range low`() {
        assertEquals(ValidationError.LowOutOfRange, validateThresholds(0, 80))
        assertEquals(ValidationError.LowOutOfRange, validateThresholds(100, 80))
        assertEquals(ValidationError.LowOutOfRange, validateThresholds(-5, 80))
    }

    @Test
    fun `validateThresholds rejects out-of-range high`() {
        assertEquals(ValidationError.HighOutOfRange, validateThresholds(20, 0))
        assertEquals(ValidationError.HighOutOfRange, validateThresholds(20, 100))
        assertEquals(ValidationError.HighOutOfRange, validateThresholds(20, 101))
    }
}
