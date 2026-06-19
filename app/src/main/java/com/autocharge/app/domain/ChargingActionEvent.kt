package com.autocharge.app.domain

enum class ActionType { START, STOP }

enum class OutcomeType { SUCCESS, FAILURE }

enum class FailureCode {
    NETWORK_UNREACHABLE,
    TIMEOUT,
    UNAUTHORIZED,
    CLIENT_ERROR,
    SERVER_ERROR,
    UNKNOWN,
}

/**
 * A single attempt to call the charging point. Stored in the bounded action-log
 * table (capacity 100). MUST NOT contain the API key, the URL, or any payload —
 * see [contracts/charging-point-api.md] and [data-model.md §7].
 */
data class ChargingActionEvent(
    val id: Long,
    val timestampMs: Long,
    val action: ActionType,
    val triggerPct: Int,
    val outcome: OutcomeType,
    val failureCode: FailureCode? = null,
    val httpStatus: Int? = null,
)
