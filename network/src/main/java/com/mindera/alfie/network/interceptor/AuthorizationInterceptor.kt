package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.mindera.alfie.core.environment.model.BffApiKey

/**
 * Sends one credential on every BFF request, as `Authorization: Bearer <credential>`:
 *
 * - signed in, the Customer's token from [customerToken];
 * - signed out, the BFF API key. The BFF takes the calling channel from it.
 *
 * The key is the current environment's, from build config (see the README, "BFF API key"). Signed out
 * with no key configured, no header is sent, which only a BFF started with `AUTH_DISABLED=true` accepts.
 *
 * A request that already has an `Authorization` header keeps it: a request never carries two
 * credentials.
 */
internal class AuthorizationInterceptor(
    private val apiKey: BffApiKey,
    private val customerToken: CustomerTokenSource
) : HttpInterceptor {

    override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
        val hasCredential = request.headers.any { it.name.equals(AUTHORIZATION_HEADER, ignoreCase = true) }
        if (hasCredential) return chain.proceed(request)

        val credential = customerToken.customerToken() ?: apiKey.takeIf { it.isConfigured }?.value
        if (credential == null) return chain.proceed(request)

        return chain.proceed(
            request.newBuilder()
                .addHeader(AUTHORIZATION_HEADER, "$BEARER_PREFIX$credential")
                .build()
        )
    }

    private companion object {
        const val AUTHORIZATION_HEADER = "Authorization"
        const val BEARER_PREFIX = "Bearer "
    }
}
