package com.mindera.alfie.network.interceptor

/**
 * Told when the BFF refuses a customer token because its sign-in has ended: Sign-in expiry. The customer
 * session implements it.
 */
fun interface SignInExpiryListener {

    /**
     * The BFF answered a call sent with [customerToken] with a 401 carrying `UNAUTHENTICATED`,
     * `ERR_UNAUTHENTICATED` or `ERR_SESSION_EXPIRED`. The call still fails as it did, and is not replayed.
     *
     * The token may not be the session's: `me` during sign-in, `customerLogout` after sign-out, or a call
     * that was already on its way when the session changed.
     */
    suspend fun signInExpired(customerToken: String)
}
