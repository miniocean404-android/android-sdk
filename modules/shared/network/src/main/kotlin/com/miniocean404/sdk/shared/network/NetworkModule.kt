package com.miniocean404.sdk.shared.network

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * 网络记录是否在当前构建可用。release 不安装拦截器，也不暴露入口。
 */
public object NetworkInspectorAvailability {
    public val debugEnabled: Boolean
        get() = BuildConfig.DEBUG
}

/**
 * 带网络记录拦截器的客户端限定符。其他模块可注入它，release 下不记录。
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class RecordedOkHttp

/**
 * 网络层依赖。记录存储只在 debug 构建中读写文件。
 */
@Module
@InstallIn(SingletonComponent::class)
public object NetworkModule {
    @Provides
    @Singleton
    public fun provideNetworkRecordStore(
        @ApplicationContext context: Context,
    ): NetworkRecordStore =
        if (BuildConfig.DEBUG) {
            DebugNetworkRecordStore(FileNetworkRecordPersistence(context))
        } else {
            NoOpNetworkRecordStore
        }

    @Provides
    @Singleton
    public fun provideRecordingInterceptor(store: NetworkRecordStore): NetworkRecordingInterceptor = NetworkRecordingInterceptor(store)

    /**
     * 只供本应用使用的 OkHttp 客户端。debug 构建附加记录拦截器，release 保持原样。
     */
    @Provides
    @Singleton
    @RecordedOkHttp
    public fun provideOkHttpClient(recorder: NetworkRecordingInterceptor): OkHttpClient =
        OkHttpClient
            .Builder()
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(recorder)
                }
            }.build()
}
