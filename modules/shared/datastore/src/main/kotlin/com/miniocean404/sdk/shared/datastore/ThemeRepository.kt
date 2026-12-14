package com.miniocean404.sdk.shared.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.miniocean404.sdk.components.mini.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 主题模式持久化。默认跟随系统，属于产品规定，因此未保存时返回 [ThemeMode.System]。
 */
@Singleton
public class ThemeRepository
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        public val themeMode: Flow<ThemeMode> =
            dataStore.data
                .catch { error ->
                    if (error is IOException) {
                        emit(
                            androidx.datastore.preferences.core
                                .emptyPreferences(),
                        )
                    } else {
                        throw error
                    }
                }.map { preferences ->
                    parseThemeMode(preferences[THEME_MODE_KEY])
                }

        public suspend fun setThemeMode(mode: ThemeMode) {
            dataStore.edit { preferences ->
                preferences[THEME_MODE_KEY] = mode.name
            }
        }

        private fun parseThemeMode(raw: String?): ThemeMode =
            when (raw) {
                ThemeMode.Light.name -> ThemeMode.Light
                ThemeMode.Dark.name -> ThemeMode.Dark
                else -> ThemeMode.System
            }

        public companion object {
            private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        }
    }
