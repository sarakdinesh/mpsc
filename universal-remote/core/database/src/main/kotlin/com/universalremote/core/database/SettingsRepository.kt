package com.universalremote.core.database

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.universalremote.core.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AppSettings(val theme: ThemeMode = ThemeMode.SYSTEM, val vibrate: Boolean = true)

private val Context.settingsStore by preferencesDataStore("settings")

@Singleton
class SettingsRepository @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val theme = stringPreferencesKey("theme")
    private val vibrate = booleanPreferencesKey("vibrate")

    val settings: Flow<AppSettings> = context.settingsStore.data.map { stored ->
        AppSettings(
            theme = ThemeMode.entries.firstOrNull { it.name == stored[theme] } ?: ThemeMode.SYSTEM,
            vibrate = stored[vibrate] ?: true,
        )
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.settingsStore.edit { it[theme] = mode.name }
    }

    suspend fun setVibrate(enabled: Boolean) {
        context.settingsStore.edit { it[vibrate] = enabled }
    }
}
