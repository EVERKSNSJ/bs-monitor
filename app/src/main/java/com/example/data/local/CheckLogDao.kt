package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CheckLogDao {
    @Query("SELECT * FROM check_logs ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 500): Flow<List<CheckLogEntity>>

    @Query("SELECT * FROM check_logs ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getLatestLog(): CheckLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entity: CheckLogEntity)

    @Query(
        "DELETE FROM check_logs WHERE id NOT IN (SELECT id FROM check_logs ORDER BY timestampMs DESC LIMIT :keepCount)"
    )
    suspend fun pruneOldLogs(keepCount: Int = 500)

    @Query("DELETE FROM check_logs")
    suspend fun clearAll()
}
