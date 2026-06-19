package com.autocharge.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ActionLogDao {

    @Query("SELECT * FROM charging_action_event ORDER BY id DESC")
    fun observeAll(): Flow<List<ChargingActionEventEntity>>

    @Query("SELECT * FROM charging_action_event ORDER BY id DESC LIMIT 1")
    fun observeLatest(): Flow<ChargingActionEventEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChargingActionEventEntity): Long

    /**
     * Keeps the table bounded at [MAX_ROWS] rows by deleting the oldest entries
     * beyond the cap. Run inside an `@Transaction` so an insert + prune is atomic.
     */
    @Query(
        "DELETE FROM charging_action_event WHERE id NOT IN " +
            "(SELECT id FROM charging_action_event ORDER BY id DESC LIMIT :maxRows)",
    )
    suspend fun prune(maxRows: Int = MAX_ROWS)

    @Transaction
    suspend fun insertAndPrune(entity: ChargingActionEventEntity): Long {
        val newId = insert(entity)
        prune()
        return newId
    }

    @Query("DELETE FROM charging_action_event")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM charging_action_event")
    suspend fun count(): Int

    companion object {
        const val MAX_ROWS = 100
    }
}
