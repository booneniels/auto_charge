package com.autocharge.app.data

import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.ChargingActionEvent
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.domain.OutcomeType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ActionLogRepository @Inject constructor(
    private val dao: ActionLogDao,
) {

    val events: Flow<List<ChargingActionEvent>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    val latest: Flow<ChargingActionEvent?> =
        dao.observeLatest().map { it?.toDomain() }

    suspend fun record(
        timestampMs: Long,
        action: ActionType,
        triggerPct: Int,
        outcome: OutcomeType,
        failureCode: FailureCode? = null,
        httpStatus: Int? = null,
    ): Long {
        val entity = ChargingActionEventEntity(
            timestampMs = timestampMs,
            action = action.name,
            triggerPct = triggerPct,
            outcome = outcome.name,
            failureCode = failureCode?.name,
            httpStatus = httpStatus,
        )
        return dao.insertAndPrune(entity)
    }

    suspend fun count(): Int = dao.count()
}
