package com.miniocean404.sdk.shared.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings.preferences_pb",
)

/**
 * 单一 DataStore 入口，主题、最近使用和后续设置共用同一文件，避免多个实例争用。
 */
@Module
@InstallIn(SingletonComponent::class)
public object DataStoreModule {
    @Provides
    @Singleton
    public fun provideSettingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.settingsDataStore
}
