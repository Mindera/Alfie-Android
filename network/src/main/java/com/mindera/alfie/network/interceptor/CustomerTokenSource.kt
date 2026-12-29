package com.mindera.alfie.network.interceptor

/**
 * Where the BFF client gets the signed-in Customer's token. The customer session implements it, so it
 * stays the only place that knows the token.
 */
fun interface CustomerTokenSource {

    /** The token to send, or null when signed out. */
    suspend fun customerToken(): String?
}
