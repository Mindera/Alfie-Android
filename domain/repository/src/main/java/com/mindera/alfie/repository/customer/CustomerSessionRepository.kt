package com.mindera.alfie.repository.customer

import com.mindera.alfie.repository.result.RepositoryResult
import kotlinx.coroutines.flow.Flow

/**
 * The customer session: whether the app is acting for a Customer, and the ways to change that. The only
 * place in the app that knows the Customer's token.
 */
interface CustomerSessionRepository {

    /** Signed in or signed out. A signed-in session survives a relaunch. */
    fun getSession(): Flow<CustomerSession>

    /** The platform's Sign-in method. Asks the BFF every time: never cached. */
    suspend fun getSignInMethod(): RepositoryResult<SignInMethod>

    /**
     * Password sign-in. On success the session is signed in, greeting the Customer by name. On failure
     * it stays signed out; the error carries the BFF's code, such as `ERR_INVALID_CREDENTIALS`.
     */
    suspend fun signInWithPassword(email: String, password: String): RepositoryResult<Unit>

    /**
     * Signs out at once: the token is deleted, the Bag emptied and the session signed out, then the BFF is
     * told with `customerLogout`. The device is signed out whatever the BFF answers, or if it can't be
     * reached, and finishes even if the caller is cancelled. The Wishlist is kept.
     */
    suspend fun signOut()
}
