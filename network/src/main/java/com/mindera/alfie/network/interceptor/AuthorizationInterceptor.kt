package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.api.http.HttpHeader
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
 * The header is replaced, never added to: a request carries one credential, and a signed-in
 * customer's token will take the key's place in this header.
 */
internal class AuthorizationInterceptor(private val apiKey: BffApiKey) : HttpInterceptor {

    override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
        if (!apiKey.isConfigured) return chain.proceed(request)
        val headers = request.headers.filterNot { it.name.equals(AUTHORIZATION_HEADER, ignoreCase = true) } +
            HttpHeader(AUTHORIZATION_HEADER, "$BEARER_PREFIX${apiKey.value}")
        return chain.proceed(request.newBuilder().headers(headers).build())
    }

    private companion object {
        const val AUTHORIZATION_HEADER = "Authorization"
        const val BEARER_PREFIX = "Bearer "
    }
}
