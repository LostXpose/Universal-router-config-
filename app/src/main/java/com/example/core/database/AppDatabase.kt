package com.example.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        DiagnosticHistoryEntity::class,
        DiscoveredRouterEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun diagnosticHistoryDao(): DiagnosticHistoryDao
    abstract fun discoveredRouterDao(): DiscoveredRouterDao
}
