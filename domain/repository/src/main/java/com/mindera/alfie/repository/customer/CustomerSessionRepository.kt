package com.mindera.alfie.repository.customer

import com.mindera.alfie.repository.result.RepositoryResult
import kotlinx.coroutines.flow.Flow

/**
 * The customer session: whether the app is acting for a Customer, and the ways to change that. The only
 * place in the app that knows the Customer's token.
 */
interface CustomerSessionRepository {

    /**
     * Signed in or signed out. A signed-in session survives a relaunch, until it expires: a session found
     * expired at launch is deleted, with its Bag, and the app starts signed out.
     */
    fun getSession(): Flow<CustomerSession>

    /**
     * One item for each Sign-in expiry: the Customer's sign-in ended without the Shopper signing out, so
     * the session is already signed out and the Bag emptied, as on Sign out. For the app's message. Items
     * wait until collected, and several expiries before then are one item. A session found expired at
     * launch is not one.
     */
    fun getSignInExpiries(): Flow<Unit>

    /** The platform's Sign-in method. Asks the BFF every time: never cached. */
    suspend fun getSignInMethod(): RepositoryResult<SignInMethod>

    /**
     * Password sign-in. On success the session is signed in, greeting the Customer by name. On failure
     * it stays signed out; the error carries the BFF's code, such as `ERR_INVALID_CREDENTIALS`.
     */
    suspend fun signInWithPassword(email: String, password: String): RepositoryResult<Unit>

    /**
     * Starts Hosted sign-in: the platform's page to open, an `https` link. Nothing is signed in yet; the
     * page's callback finishes it with [completeHostedSignIn].
     */
    suspend fun startHostedSignIn(): RepositoryResult<HostedSignInPage>

    /**
     * Finishes Hosted sign-in with the `code` and `state` of the page's callback. As [signInWithPassword]
     * on success. On failure it stays signed out; the error carries the BFF's code, such as
     * `ERR_LOGIN_STATE_MISMATCH` when the sign-in can't be finished and must start again.
     */
    suspend fun completeHostedSignIn(code: String, state: String): RepositoryResult<Unit>

    /**
     * Signs out at once: the session goes signed out, the Bag is emptied and the token deleted, then the BFF
     * is told with `customerLogout`. The device is signed out whatever the BFF answers, or if it can't be
     * reached, and finishes even if the caller is cancelled. The Wishlist is kept.
     */
    suspend fun signOut()
}
