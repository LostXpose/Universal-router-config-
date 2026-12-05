package com.example.core.database

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val sessionTimeoutMinutes: Int = 15,
    val discoveryTimeoutSeconds: Int = 6,
    val strictHttpsOnly: Boolean = true,
    val autoVerifyAfterWrite: Boolean = true
)

class AppPreferencesRepository(
    private val dataStore: DataStore<Preferences>
) {
    private val onboardingKey = booleanPreferencesKey("onboarding_completed")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val sessionTimeoutKey = intPreferencesKey("session_timeout_minutes")
    private val discoveryTimeoutKey = intPreferencesKey("discovery_timeout_seconds")
    private val strictHttpsKey = booleanPreferencesKey("strict_https_only")
    private val autoVerifyKey = booleanPreferencesKey("auto_verify_after_write")

    val preferencesFlow: Flow<AppPreferences> = dataStore.data.map { prefs ->
        val themeStr = prefs[themeModeKey] ?: AppThemeMode.SYSTEM.name
        val theme = runCatching { AppThemeMode.valueOf(themeStr) }.getOrDefault(AppThemeMode.SYSTEM)
        AppPreferences(
            onboardingCompleted = prefs[onboardingKey] ?: false,
            themeMode = theme,
            dynamicColor = prefs[dynamicColorKey] ?: false,
            sessionTimeoutMinutes = (prefs[sessionTimeoutKey] ?: 15).coerceIn(1, 120),
            discoveryTimeoutSeconds = (prefs[discoveryTimeoutKey] ?: 6).coerceIn(2, 15),
            strictHttpsOnly = prefs[strictHttpsKey] ?: true,
            autoVerifyAfterWrite = prefs[autoVerifyKey] ?: true
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[onboardingKey] = completed }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[themeModeKey] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[dynamicColorKey] = enabled }
    }

    suspend fun setSessionTimeoutMinutes(minutes: Int) {
        dataStore.edit { it[sessionTimeoutKey] = minutes.coerceIn(1, 120) }
    }

    suspend fun setDiscoveryTimeoutSeconds(seconds: Int) {
        dataStore.edit { it[discoveryTimeoutKey] = seconds.coerceIn(2, 15) }
    }

    suspend fun setStrictHttpsOnly(enabled: Boolean) {
        dataStore.edit { it[strictHttpsKey] = enabled }
    }

    suspend fun setAutoVerifyAfterWrite(enabled: Boolean) {
        dataStore.edit { it[autoVerifyKey] = enabled }
    }
}
