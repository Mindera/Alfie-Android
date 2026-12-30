package com.mindera.alfie.network.di

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.okHttpClient
import com.mindera.alfie.core.environment.EnvironmentManager
import com.mindera.alfie.debug.interceptor.DebugInterceptors
import com.mindera.alfie.network.graphql.bffHttp
import com.mindera.alfie.network.interceptor.CustomerTokenSource
import com.mindera.alfie.network.interceptor.NetworkStatusInterceptor
import com.mindera.alfie.network.interceptor.RetryApolloInterceptor
import com.mindera.alfie.network.interceptor.SignInExpiryListener
import com.mindera.alfie.network.interceptor.StripSensitiveMark
import com.mindera.alfie.network.interceptor.skippingSensitiveCalls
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
            // Chucker stores what it sees, and release builds include it: it never sees a sensitive call.
            debugInterceptors().forEach {
                addInterceptor(it.skippingSensitiveCalls())
            }
        }
        .addInterceptor(StripSensitiveMark)
        .build()

    @Provides
    @Singleton
    fun provideApolloClient(
        environmentManager: EnvironmentManager,
        okHttpClient: OkHttpClient,
        networkStatusInterceptor: NetworkStatusInterceptor,
        retryInterceptor: RetryApolloInterceptor,
        // Lazy, both: the customer session behind them sends its own calls through this client.
        customerTokenSource: Lazy<CustomerTokenSource>,
        signInExpiryListener: Lazy<SignInExpiryListener>
    ): ApolloClient {
        val environment = runBlocking { environmentManager.current() }
        return ApolloClient.Builder()
            .serverUrl(environment.graphQLUrl)
            .okHttpClient(okHttpClient)
            // Built here, not injected: its key belongs to the environment read above, which is only known
            // when the client is built.
            .bffHttp(
                apiKey = environment.apiKey,
                customerToken = { customerTokenSource.get().customerToken() },
                signInExpiry = { signInExpiryListener.get().signInExpired(it) }
            )
            .addInterceptor(networkStatusInterceptor)
            .addInterceptor(retryInterceptor)
            .build()
    }
}
