package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AutomationRuleDao {
    @Query("SELECT * FROM automation_rules ORDER BY createdAt DESC")
    fun observeAllRules(): Flow<List<AutomationRule>>

    @Query("SELECT * FROM automation_rules WHERE isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabledRulesSync(): List<AutomationRule>

    @Query("SELECT * FROM automation_rules ORDER BY createdAt DESC")
    suspend fun getAllRulesSync(): List<AutomationRule>

    @Query("SELECT * FROM automation_rules WHERE id = :id LIMIT 1")
    suspend fun getRuleById(id: Long): AutomationRule?

    @Query("SELECT * FROM automation_rules WHERE LOWER(ruleName) = LOWER(:name) LIMIT 1")
    suspend fun getRuleByNameIgnoreCase(name: String): AutomationRule?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: AutomationRule): Long

    @Update
    suspend fun updateRule(rule: AutomationRule): Int

    @Delete
    suspend fun deleteRule(rule: AutomationRule)

    @Query("DELETE FROM automation_rules WHERE id IN (:ids)")
    suspend fun deleteRulesByIds(ids: List<Long>)

    @Query("UPDATE automation_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setRuleEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE automation_rules SET isEnabled = :enabled")
    suspend fun setAllRulesEnabled(enabled: Boolean)
}
