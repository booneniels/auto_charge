package com.autocharge.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ChargingActionEventEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao

    companion object {
        const val DB_NAME = "auto_charge.db"
    }
}
