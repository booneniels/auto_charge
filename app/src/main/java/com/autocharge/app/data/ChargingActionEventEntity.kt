package com.autocharge.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.ChargingActionEvent
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.domain.OutcomeType

@Entity(tableName = "charging_action_event")
data class ChargingActionEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "timestamp_ms") val timestampMs: Long,
    @ColumnInfo(name = "action") val action: String, // ActionType name
    @ColumnInfo(name = "trigger_pct") val triggerPct: Int,
    @ColumnInfo(name = "outcome") val outcome: String, // OutcomeType name
    @ColumnInfo(name = "failure_code") val failureCode: String? = null,
    @ColumnInfo(name = "http_status") val httpStatus: Int? = null,
)

fun ChargingActionEventEntity.toDomain(): ChargingActionEvent = ChargingActionEvent(
    id = id,
    timestampMs = timestampMs,
    action = ActionType.valueOf(action),
    triggerPct = triggerPct,
    outcome = OutcomeType.valueOf(outcome),
    failureCode = failureCode?.let(FailureCode::valueOf),
    httpStatus = httpStatus,
)

fun ChargingActionEvent.toEntity(): ChargingActionEventEntity = ChargingActionEventEntity(
    id = id,
    timestampMs = timestampMs,
    action = action.name,
    triggerPct = triggerPct,
    outcome = outcome.name,
    failureCode = failureCode?.name,
    httpStatus = httpStatus,
)
