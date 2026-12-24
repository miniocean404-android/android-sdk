package com.miniocean404.sdk.shared.network

import android.content.Context
import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

public object NetworkInspectorAvailability {
    public const val debugEnabled: Boolean = true
}

@Module
@InstallIn(SingletonComponent::class)
public object NetworkModule {
    @Provides
    @Singleton
    @Suppress("UNUSED_PARAMETER")
    public fun provideNetworkRecordStore(@ApplicationContext context: Context): NetworkRecordStore = DebugNetwork.store

    @Provides
    @Singleton
    public fun provideRecordingInterceptor(store: NetworkRecordStore): NetworkRecordingInterceptor = NetworkRecordingInterceptor(store)

    @Provides
    @Singleton
    @RecordedOkHttp
    public fun provideOkHttpClient(recorder: NetworkRecordingInterceptor): OkHttpClient {
        val builder = OkHttpClient.Builder().addInterceptor(recorder)
        DebugNetwork.install(builder)
        return builder.build()
    }
}

internal fun buildClient(
    builder: OkHttpClient.Builder,
    snapshot: EnvironmentSnapshot,
    recordable: Boolean,
): OkHttpClient {
    if (recordable) DebugNetwork.install(builder, snapshot.environmentId, snapshot.partitionKey, precedingInterceptors = 1)
    return builder.build()
}
