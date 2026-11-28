package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vpnFlowDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vpnflow_preferences"
)

data class UserPreferences(
    val masterAutomationEnabled: Boolean = true,
    val isArabic: Boolean = true,
    val darkThemeOverride: Boolean? = null,
    val lastActionSummary: String = ""
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val MASTER_ENABLED = booleanPreferencesKey("master_automation_enabled")
        val IS_ARABIC = booleanPreferencesKey("is_arabic")
        val DARK_THEME_OVERRIDE = stringPreferencesKey("dark_theme_override")
        val LAST_ACTION_SUMMARY = stringPreferencesKey("last_action_summary")
    }

    val preferencesFlow: Flow<UserPreferences> = context.vpnFlowDataStore.data.map { prefs ->
        UserPreferences(
            masterAutomationEnabled = prefs[Keys.MASTER_ENABLED] ?: true,
            isArabic = prefs[Keys.IS_ARABIC] ?: true,
            darkThemeOverride = when (prefs[Keys.DARK_THEME_OVERRIDE]) {
                "dark" -> true
                "light" -> false
                else -> null
            },
            lastActionSummary = prefs[Keys.LAST_ACTION_SUMMARY] ?: ""
        )
    }

    suspend fun isMasterEnabledSync(): Boolean {
        return context.vpnFlowDataStore.data.first()[Keys.MASTER_ENABLED] ?: true
    }

    suspend fun setMasterEnabled(enabled: Boolean) {
        context.vpnFlowDataStore.edit { it[Keys.MASTER_ENABLED] = enabled }
    }

    suspend fun setIsArabic(isArabic: Boolean) {
        context.vpnFlowDataStore.edit { it[Keys.IS_ARABIC] = isArabic }
    }

    suspend fun setDarkThemeOverride(dark: Boolean?) {
        context.vpnFlowDataStore.edit {
            it[Keys.DARK_THEME_OVERRIDE] = when (dark) {
                true -> "dark"
                false -> "light"
                null -> "system"
            }
        }
    }

    suspend fun setLastActionSummary(summary: String) {
        context.vpnFlowDataStore.edit { it[Keys.LAST_ACTION_SUMMARY] = summary }
    }
}
