package com.autocharge.app.domain

/**
 * The composite return of [ChargingDecisionEngine.decide]: the action to perform
 * AND the new latch state. The service MUST persist `newLatch` BEFORE acting on
 * `action` so a process kill mid-dispatch cannot cause a duplicate call on
 * restart.
 */
data class Decision(
    val action: ChargingAction,
    val newLatch: LatchState,
)
