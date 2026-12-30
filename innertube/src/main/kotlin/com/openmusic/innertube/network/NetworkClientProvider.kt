package com.openmusic.innertube.network

import com.openmusic.innertube.client.YouTubeClientConfig
import com.openmusic.innertube.network.dns.ResilientDns
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Centralized network provider for OpenMusic.
 * Manages the shared, resilient OkHttpClient configured with [ResilientDns], connection pooling,
 * proper timeouts, retry policies, and subsystem logging.
 */
object NetworkClientProvider {

    private const val TAG = "OM-Network"

    /**
     * Resilient DNS instance with multi-resolver fallback and caching.
     */
    val resilientDns: ResilientDns by lazy {
        ResilientDns()
    }

    /**
     * Shared HTTP connection pool (10 idle connections, 5 minutes keep-alive).
     */
    val sharedConnectionPool: ConnectionPool by lazy {
        ConnectionPool(10, 5, TimeUnit.MINUTES)
    }

    /**
     * Singleton, production-configured [OkHttpClient] used by InnerTubeClient, ExoPlayer, and Coil.
     */
    val sharedOkHttpClient: OkHttpClient by lazy {
        createConfiguredOkHttpClient(resilientDns)
    }

    /**
     * Builds an [OkHttpClient] instance pre-configured with [ResilientDns], connection pooling,
     * default timeouts, and user agent injection.
     *
     * @param dns DNS resolver to use.
     * @param connectTimeoutSec Connect timeout in seconds.
     * @param readTimeoutSec Socket read timeout in seconds.
     * @param writeTimeoutSec Socket write timeout in seconds.
     * @return Configured [OkHttpClient] instance.
     */
    fun createConfiguredOkHttpClient(
        dns: ResilientDns = resilientDns,
        connectTimeoutSec: Long = 15,
        readTimeoutSec: Long = 20,
        writeTimeoutSec: Long = 15
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .dns(dns)
            .connectionPool(sharedConnectionPool)
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(writeTimeoutSec, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val originalRequest = chain.request()
                val requestBuilder = originalRequest.newBuilder()

                if (originalRequest.header("User-Agent") == null) {
                    requestBuilder.header("User-Agent", YouTubeClientConfig.USER_AGENT_WEB)
                }

                val response = chain.proceed(requestBuilder.build())
                response
            }

        // Only attach HTTP logging in debug builds so R8 strips it completely from release.
        if (com.openmusic.innertube.BuildConfig.DEBUG) {
            val loggingInterceptor = HttpLoggingInterceptor { message ->
                Timber.tag(TAG).d(message)
            }.apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            builder.addInterceptor { chain ->
                if (Timber.treeCount > 0) {
                    loggingInterceptor.intercept(chain)
                } else {
                    chain.proceed(chain.request())
                }
            }
        }

        return builder.build()
    }
}
