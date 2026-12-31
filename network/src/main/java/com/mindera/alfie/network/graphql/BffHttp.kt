package com.mindera.alfie.network.graphql

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.http.LoggingInterceptor
import com.apollographql.apollo.network.http.LoggingInterceptor.Level.BODY
import com.mindera.alfie.core.environment.model.BffApiKey
import com.mindera.alfie.network.interceptor.AuthorizationInterceptor
import com.mindera.alfie.network.interceptor.CustomerTokenSource
import com.mindera.alfie.network.interceptor.SignInExpiryListener
import com.mindera.alfie.network.interceptor.sensitive
import com.mindera.alfie.network.interceptor.skippingSensitiveCalls

/**
 * The BFF client's HTTP setup, shared by the app's client and the integration tests:
 *
 * - every request and response logged to [log], except calls marked [sensitive];
 * - one credential on every request, and a customer token the BFF refuses reported to [signInExpiry] (see
 *   [AuthorizationInterceptor]);
 * - a rejected response's body kept, as it still carries `extensions.code`: ResponseExt reads and closes it.
 */
fun ApolloClient.Builder.bffHttp(
    apiKey: BffApiKey,
    customerToken: CustomerTokenSource,
    signInExpiry: SignInExpiryListener,
    log: (String) -> Unit = { println(it) }
): ApolloClient.Builder = this
    // Logging comes first, so it logs each request before its credential is added to it.
    .addHttpInterceptor(LoggingInterceptor(level = BODY, log = log).skippingSensitiveCalls())
    .addHttpInterceptor(
        AuthorizationInterceptor(apiKey = apiKey, customerToken = customerToken, signInExpiry = signInExpiry)
    )
    .httpExposeErrorBody(true)
