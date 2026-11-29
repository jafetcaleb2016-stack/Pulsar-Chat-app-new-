package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DarkModeOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pulsarDataStore by preferencesDataStore(name = "pulsarchat_prefs")

class ThemePreferences(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    }

    val darkModeFlow: Flow<DarkModeOption> = appContext.pulsarDataStore.data.map { prefs ->
        DarkModeOption.fromRaw(prefs[Keys.DARK_MODE])
    }

    val notificationsEnabledFlow: Flow<Boolean> = appContext.pulsarDataStore.data.map { prefs ->
        prefs[Keys.NOTIFICATIONS_ENABLED] ?: true
    }

    suspend fun setDarkMode(option: DarkModeOption) {
        appContext.pulsarDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = option.name
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        appContext.pulsarDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
        }
    }
}
