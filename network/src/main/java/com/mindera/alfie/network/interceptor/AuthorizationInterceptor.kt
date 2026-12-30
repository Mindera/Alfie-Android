package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.ApolloCall
import com.apollographql.apollo.api.AnyAdapter
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.ExecutionContext
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.api.json.jsonReader
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.mindera.alfie.core.environment.model.BffApiKey
import okio.BufferedSource

/**
 * Sends one credential on every BFF request, as `Authorization: Bearer <credential>`:
 *
 * - a call made [withCustomerToken], that token;
 * - signed in, the Customer's token from [customerToken];
 * - signed out, the BFF API key. The BFF takes the calling channel from it.
 *
 * The key is the current environment's, from build config (see the README, "BFF API key"). Signed out
 * with no key configured, no header is sent, which only a BFF started with `AUTH_DISABLED=true` accepts.
 *
 * A request that already has an `Authorization` header keeps it: a request never carries two
 * credentials.
 *
 * A call sent with a customer token that the BFF refuses with a 401 and a session-ended code is reported
 * to [signInExpiry]. A 401 on a call sent with the API key never is.
 */
internal class AuthorizationInterceptor(
    private val apiKey: BffApiKey,
    private val customerToken: CustomerTokenSource,
    private val signInExpiry: SignInExpiryListener
) : HttpInterceptor {

    override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
        val hasCredential = request.headers.any { it.name.equals(AUTHORIZATION_HEADER, ignoreCase = true) }
        if (hasCredential) return chain.proceed(request)

        val token = request.executionContext[CallCustomerToken]?.token ?: customerToken.customerToken()
        val credential = token ?: apiKey.takeIf { it.isConfigured }?.value
        if (credential == null) return chain.proceed(request)

        val response = chain.proceed(
            request.newBuilder()
                .addHeader(AUTHORIZATION_HEADER, "$BEARER_PREFIX$credential")
                .build()
        )
        if (token != null && response.endsTheSignIn()) signInExpiry.signInExpired(token)
        return response
    }

    // Peeked, so the caller still reads the whole body for its error.
    private fun HttpResponse.endsTheSignIn(): Boolean =
        statusCode == HTTP_UNAUTHORIZED && body?.peek()?.use { errorCodes(it) }.orEmpty().any { it in SIGN_IN_ENDED_CODES }

    // A body that isn't a GraphQL error response carries no codes.
    private fun errorCodes(body: BufferedSource): List<String> = runCatching {
        val response = AnyAdapter.fromJson(body.jsonReader(), CustomScalarAdapters.Empty) as? Map<*, *>
        (response?.get("errors") as? List<*>).orEmpty().mapNotNull { error ->
            ((error as? Map<*, *>)?.get("extensions") as? Map<*, *>)?.get("code") as? String
        }
    }.getOrDefault(emptyList())
}

/**
 * Sends this call with [token], whatever the session holds: for a call made while the session doesn't
 * have the token, such as `me` during sign-in.
 *
 * The token travels in the call's execution context, not a header, so [AuthorizationInterceptor] adds it
 * after the client's logging has run, as it does the session's token.
 */
fun <D : Operation.Data> ApolloCall<D>.withCustomerToken(token: String): ApolloCall<D> =
    addExecutionContext(CallCustomerToken(token))

private class CallCustomerToken(val token: String) : ExecutionContext.Element {

    override val key: ExecutionContext.Key<*> get() = Key

    // The execution context can end up in a log line or crash report.
    override fun toString(): String = "CallCustomerToken(redacted)"

    companion object Key : ExecutionContext.Key<CallCustomerToken>
}

private const val AUTHORIZATION_HEADER = "Authorization"
private const val BEARER_PREFIX = "Bearer "
private const val HTTP_UNAUTHORIZED = 401

// The BFF's codes for a session that has ended. Any other 401 keeps the Shopper signed in.
private val SIGN_IN_ENDED_CODES = setOf("UNAUTHENTICATED", "ERR_UNAUTHENTICATED", "ERR_SESSION_EXPIRED")
