package com.miniocean404.sdk.shared.network

import android.content.Context
import android.os.Looper
import android.security.NetworkSecurityPolicy
import com.miniocean404.sdk.infrastructure.environment.EnvironmentOwner
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Singleton

/** The host publishes the factory after opening the partition for this process. */
public interface ManagedNetworkOwner : EnvironmentOwner {
    public val managedNetworkFactory: ManagedNetworkFactory
}

@Module
@InstallIn(SingletonComponent::class)
public object NetworkModule {
    @Provides
    @Singleton
    @RecordedOkHttp
    public fun provideOkHttpClient(
        @ApplicationContext context: Context,
    ): OkHttpClient =
        recordedClient(context.applicationContext as? EnvironmentOwner) { Looper.getMainLooper().thread === Thread.currentThread() }
}

internal fun recordedClient(
    owner: EnvironmentOwner?,
    permitsCleartext: (String) -> Boolean = { NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(it) },
    onMainThread: () -> Boolean,
): OkHttpClient {
    val builder = OkHttpClient.Builder()
    if (owner == null) return unmanagedClient(builder)
    lateinit var client: OkHttpClient
    val environment by lazy {
        val snapshot =
            try {
                runBlocking { owner.environmentStartup.await() }
            } catch (error: Exception) {
                throw IOException("Cannot send the request because environment startup failed", error)
            }
        val factory =
            (owner as? ManagedNetworkOwner)?.managedNetworkFactory
                ?: ManagedNetworkFactory(snapshot, permitsCleartext = permitsCleartext)
        factory.register(snapshot, client)
        snapshot to factory
    }
    builder
        .followRedirects(false)
        .followSslRedirects(false)
        .authenticator(Authenticator.NONE)
        .proxyAuthenticator(Authenticator.NONE)
        .cookieJar(CookieJar.NO_COOKIES)
        .addInterceptor { chain ->
            if (onMainThread()) throw IOException("Run environment-bound network requests on a worker thread")
            val (snapshot, factory) = environment
            val request =
                factory
                    .resolveRequest(chain.request())
                    .newBuilder()
                    .tag(EnvironmentSnapshot::class.java, snapshot)
                    .build()
            chain.proceed(request)
        }.addInterceptor { chain -> environment.second.interceptRecorded(chain) }
        .addNetworkInterceptor { chain -> environment.second.verifyNetworkRequest(chain, recordable = true) }
    client = buildClient(builder, snapshot = null, recordable = true)
    return client
}
