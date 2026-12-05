package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticHistoryDao {
    @Query("SELECT * FROM diagnostic_history ORDER BY timestampMs DESC LIMIT 30")
    fun observeHistory(): Flow<List<DiagnosticHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DiagnosticHistoryEntity)

    @Query("DELETE FROM diagnostic_history")
    suspend fun clearAll()
}

@Dao
interface DiscoveredRouterDao {
    @Query("SELECT * FROM discovered_routers ORDER BY detectedAtMs DESC LIMIT 20")
    fun observeRecentRouters(): Flow<List<DiscoveredRouterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DiscoveredRouterEntity)

    @Query("DELETE FROM discovered_routers")
    suspend fun clearAll()
}
