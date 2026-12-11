package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain

/**
 * Sends the BFF API key as `Authorization: Bearer <key>` on every BFF request. The BFF rejects a
 * request without a valid key, and takes the calling channel from the key.
 *
 * The key is the current environment's, from build config (see the README, "BFF API key"). With no
 * key configured, no header is sent, which only a BFF started with `AUTH_DISABLED=true` accepts.
 */
internal class AuthorizationInterceptor(private val apiKey: String) : HttpInterceptor {

    override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
        if (apiKey.isBlank()) return chain.proceed(request)
        return chain.proceed(
            request.newBuilder()
                .addHeader(AUTHORIZATION_HEADER, "$BEARER_PREFIX$apiKey")
                .build()
        )
    }

    private companion object {
        const val AUTHORIZATION_HEADER = "Authorization"
        const val BEARER_PREFIX = "Bearer "
    }
}
