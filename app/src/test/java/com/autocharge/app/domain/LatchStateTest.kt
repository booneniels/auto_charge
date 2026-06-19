package com.autocharge.app.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LatchStateTest {

    @Test
    fun `serialize round-trips every variant`() {
        listOf(
            LatchState.Unknown,
            LatchState.BelowLow,
            LatchState.BetweenThresholds,
            LatchState.AboveHigh,
        ).forEach { original ->
            val serialized = LatchState.serialize(original)
            val parsed = LatchState.parse(serialized)
            assertEquals(original, parsed, "serialize/parse must round-trip for $original")
        }
    }

    @Test
    fun `parse null returns Unknown`() {
        assertEquals(LatchState.Unknown, LatchState.parse(null))
    }

    @Test
    fun `parse unknown token returns Unknown`() {
        assertEquals(LatchState.Unknown, LatchState.parse("garbage"))
    }

    @Test
    fun `serialized tokens are stable`() {
        assertEquals("UNKNOWN", LatchState.serialize(LatchState.Unknown))
        assertEquals("BELOW_LOW", LatchState.serialize(LatchState.BelowLow))
        assertEquals("BETWEEN", LatchState.serialize(LatchState.BetweenThresholds))
        assertEquals("ABOVE_HIGH", LatchState.serialize(LatchState.AboveHigh))
    }
}
