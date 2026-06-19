package com.autocharge.app.domain

/**
 * The action the decision engine wants the service to perform.
 *
 * `None` means "do nothing this sample"; `Start` and `Stop` each carry the
 * battery percent that triggered them so it can be logged.
 */
sealed interface ChargingAction {
    data object None : ChargingAction
    data class Start(val triggerPercent: Int) : ChargingAction
    data class Stop(val triggerPercent: Int) : ChargingAction
}
