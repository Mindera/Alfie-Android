package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.mindera.alfie.core.environment.model.BffApiKey

/**
 * Sends the BFF API key as `Authorization: Bearer <key>` on every BFF request. The BFF rejects a
 * request without a valid key, and takes the calling channel from the key.
 *
 * The key is the current environment's, from build config (see the README, "BFF API key"). With no
 * key configured, no header is sent, which only a BFF started with `AUTH_DISABLED=true` accepts.
 *
 * The key is the fallback credential. A request that already has an `Authorization` header, such
 * as a call made with a customer token, keeps it: the key never overwrites a token, and a request
 * never carries two credentials.
 */
internal class AuthorizationInterceptor(private val apiKey: BffApiKey) : HttpInterceptor {

    override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
        val hasCredential = request.headers.any { it.name.equals(AUTHORIZATION_HEADER, ignoreCase = true) }
        if (!apiKey.isConfigured || hasCredential) return chain.proceed(request)
        return chain.proceed(
            request.newBuilder()
                .addHeader(AUTHORIZATION_HEADER, "$BEARER_PREFIX${apiKey.value}")
                .build()
        )
    }

    private companion object {
        const val AUTHORIZATION_HEADER = "Authorization"
        const val BEARER_PREFIX = "Bearer "
    }
}
