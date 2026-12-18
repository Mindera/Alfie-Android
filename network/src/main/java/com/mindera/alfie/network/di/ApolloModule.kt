package com.mindera.alfie.network.di

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.http.LoggingInterceptor
import com.apollographql.apollo.network.http.LoggingInterceptor.Level.BODY
import com.apollographql.apollo.network.okHttpClient
import com.mindera.alfie.core.environment.EnvironmentManager
import com.mindera.alfie.debug.interceptor.DebugInterceptors
import com.mindera.alfie.network.interceptor.AuthorizationInterceptor
import com.mindera.alfie.network.interceptor.CustomerTokenSource
import com.mindera.alfie.network.interceptor.NetworkStatusInterceptor
import com.mindera.alfie.network.interceptor.RetryApolloInterceptor
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

@Module
@InstallIn(SingletonComponent::class)
internal object ApolloModule {

    private val CONNECT_TIMEOUT = 10.seconds
    private val READ_TIMEOUT = 30.seconds
    private val WRITE_TIMEOUT = 30.seconds

    @Provides
    @Singleton
    fun providesOkHttp(
        debugInterceptors: DebugInterceptors
    ) = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT.toJavaDuration())
        .readTimeout(READ_TIMEOUT.toJavaDuration())
        .writeTimeout(WRITE_TIMEOUT.toJavaDuration())
        .apply {
            debugInterceptors().forEach {
                addInterceptor(it)
            }
        }
        .build()

    @Provides
    @Singleton
    fun provideApolloClient(
        environmentManager: EnvironmentManager,
        okHttpClient: OkHttpClient,
        networkStatusInterceptor: NetworkStatusInterceptor,
        retryInterceptor: RetryApolloInterceptor,
        // Lazy: the customer session behind it sends its own calls through this client.
        customerTokenSource: Lazy<CustomerTokenSource>
    ): ApolloClient {
        val environment = runBlocking { environmentManager.current() }
        return ApolloClient.Builder()
            .serverUrl(environment.graphQLUrl)
            .okHttpClient(okHttpClient)
            // Logging comes first, so it logs each request before its credential is added to it.
            .addHttpInterceptor(LoggingInterceptor(level = BODY))
            // Built here, not injected like the interceptors below: its key belongs to the environment
            // read above, which is only known when the client is built.
            .addHttpInterceptor(
                AuthorizationInterceptor(
                    apiKey = environment.apiKey,
                    customerToken = { customerTokenSource.get().customerToken() }
                )
            )
            .addInterceptor(networkStatusInterceptor)
            .addInterceptor(retryInterceptor)
            // A rejected BFF response's body still carries `extensions.code`: ResponseExt reads and closes it.
            .httpExposeErrorBody(true)
            .build()
    }
}
