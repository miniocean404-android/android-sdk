package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public object NetworkModule {
    @Provides
    @Singleton
    @RecordedOkHttp
    public fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder().build()
}

@Suppress("UNUSED_PARAMETER")
internal fun buildClient(
    builder: OkHttpClient.Builder,
    snapshot: EnvironmentSnapshot,
    recordable: Boolean,
): OkHttpClient = builder.build()
