package com.miniocean404.sdk.shared.network

import android.content.Context
import android.os.Looper
import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.infrastructure.environment.EnvironmentOwner
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public object NetworkModule {
    @Provides
    @Singleton
    @RecordedOkHttp
    public fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient =
        recordedClient(context.applicationContext as? EnvironmentOwner) { Looper.getMainLooper().thread === Thread.currentThread() }
}

internal fun recordedClient(
    owner: EnvironmentOwner?,
    onMainThread: () -> Boolean,
): OkHttpClient {
    val builder = OkHttpClient.Builder()
    if (owner != null) {
        builder.addInterceptor { chain ->
            if (onMainThread()) throw IOException("Run environment-bound network requests on a worker thread")
            val snapshot =
                try {
                    runBlocking { owner.environmentStartup.await() }
                } catch (error: Exception) {
                    throw IOException("Cannot send the request because environment startup failed", error)
                }
            val request = chain.request().newBuilder().tag(EnvironmentSnapshot::class.java, snapshot).build()
            chain.proceed(request)
        }
    }
    DebugNetwork.install(builder, precedingInterceptors = builder.interceptors().size)
    return builder.build()
}

internal fun buildClient(
    builder: OkHttpClient.Builder,
    snapshot: EnvironmentSnapshot,
    recordable: Boolean,
): OkHttpClient {
    if (recordable) DebugNetwork.install(builder, snapshot.environmentId, snapshot.partitionKey, precedingInterceptors = 1)
    return builder.build()
}
