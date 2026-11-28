package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationRuleDao {
    @Query("SELECT * FROM notification_rules ORDER BY createdAt DESC")
    fun observeAllNotificationRules(): Flow<List<NotificationRuleEntity>>

    @Query("SELECT * FROM notification_rules WHERE isEnabled = 1")
    suspend fun getEnabledNotificationRulesSync(): List<NotificationRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: NotificationRuleEntity): Long

    @Update
    suspend fun updateRule(rule: NotificationRuleEntity)

    @Delete
    suspend fun deleteRule(rule: NotificationRuleEntity)

    @Query("UPDATE notification_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setRuleEnabled(id: Long, enabled: Boolean)
}
