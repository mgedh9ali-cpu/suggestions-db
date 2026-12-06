package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ExecutionLogDao {
    @Query("SELECT * FROM execution_logs ORDER BY timestamp DESC, id DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<ExecutionLogEntity>>

    @Query("SELECT * FROM execution_logs ORDER BY timestamp DESC, id DESC LIMIT 1000")
    fun observeRetainedLogs(): Flow<List<ExecutionLogEntity>>

    @Insert
    suspend fun insertLog(log: ExecutionLogEntity)

    @Query("DELETE FROM execution_logs WHERE id IN (SELECT id FROM execution_logs ORDER BY timestamp DESC, id DESC LIMIT -1 OFFSET 1000)")
    suspend fun pruneOldLogs()

    @Transaction
    suspend fun insertAndPrune(log: ExecutionLogEntity) {
        insertLog(log)
        pruneOldLogs()
    }

    @Query("DELETE FROM execution_logs")
    suspend fun clearAllLogs()
}
