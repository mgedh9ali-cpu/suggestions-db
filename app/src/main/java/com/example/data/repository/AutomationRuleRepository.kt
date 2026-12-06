package com.example.data.repository

import com.example.data.local.AutomationRule
import com.example.data.local.AutomationRuleDao
import kotlinx.coroutines.flow.Flow

class AutomationRuleRepository(private val dao: AutomationRuleDao) {
    val allRules: Flow<List<AutomationRule>> = dao.observeAllRules()

    suspend fun getEnabledRulesSync(): List<AutomationRule> = dao.getEnabledRulesSync()

    suspend fun getAllRulesSync(): List<AutomationRule> = dao.getAllRulesSync()

    suspend fun getRuleById(id: Long): AutomationRule? = dao.getRuleById(id)

    suspend fun getRuleByNameIgnoreCase(name: String): AutomationRule? =
        dao.getRuleByNameIgnoreCase(name)

    suspend fun saveRule(rule: AutomationRule): Long {
        return if (rule.id == 0L) {
            dao.insertRule(rule)
        } else {
            check(dao.updateRule(rule) == 1) { "The routine no longer exists." }
            rule.id
        }
    }

    suspend fun deleteRule(rule: AutomationRule) = dao.deleteRule(rule)

    suspend fun deleteRulesByIds(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            dao.deleteRulesByIds(ids)
        }
    }

    suspend fun setRuleEnabled(id: Long, enabled: Boolean) = dao.setRuleEnabled(id, enabled)

    suspend fun setAllRulesEnabled(enabled: Boolean) = dao.setAllRulesEnabled(enabled)
}
