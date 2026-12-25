package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.ApolloCall
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import okhttp3.Interceptor

/**
 * Marks a call whose request or response carries a secret, such as a password or a customer token:
 * the BFF client's logging and its debug interceptors (Chucker) skip it.
 *
 * The mark is a request header, since Chucker only sees the OkHttp request. [StripSensitiveMark] removes
 * it before the request leaves the device.
 */
fun <D : Operation.Data> ApolloCall<D>.sensitive(): ApolloCall<D> = addHttpHeader(SENSITIVE_HEADER, "true")

/** [this], except for calls marked [sensitive], which go straight on. */
internal fun HttpInterceptor.skippingSensitiveCalls(): HttpInterceptor = SkippingSensitiveCalls(this)

/** [this], except for calls marked [sensitive], which go straight on. */
internal fun Interceptor.skippingSensitiveCalls(): Interceptor = Interceptor { chain ->
    if (chain.request().header(SENSITIVE_HEADER) != null) chain.proceed(chain.request()) else intercept(chain)
}

/** Last in the OkHttp chain: the [sensitive] mark never reaches the BFF. */
internal object StripSensitiveMark : Interceptor {
    override fun intercept(chain: Interceptor.Chain) =
        chain.proceed(chain.request().newBuilder().removeHeader(SENSITIVE_HEADER).build())
}

private class SkippingSensitiveCalls(private val interceptor: HttpInterceptor) : HttpInterceptor {

    override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
        val isSensitive = request.headers.any { it.name.equals(SENSITIVE_HEADER, ignoreCase = true) }
        return if (isSensitive) chain.proceed(request) else interceptor.intercept(request, chain)
    }
}

internal const val SENSITIVE_HEADER = "X-Alfie-Sensitive"
