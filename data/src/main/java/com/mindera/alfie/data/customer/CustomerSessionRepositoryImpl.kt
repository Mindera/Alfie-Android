package com.mindera.alfie.data.customer

import com.mindera.alfie.data.customer.service.CustomerService
import com.mindera.alfie.data.datastore.customer.CustomerSessionDataSource
import com.mindera.alfie.data.datastore.customer.StoredCustomerSession
import com.mindera.alfie.data.toRepositoryResult
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod
import com.mindera.alfie.network.interceptor.CustomerTokenSource
import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import com.mindera.alfie.repository.customer.SignInMethod
import com.mindera.alfie.repository.result.RepositoryResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The customer session, the only place that knows the Customer's token. A singleton, so the Account tab,
 * sign-in and the BFF client share it: it is also the client's [CustomerTokenSource], so every BFF call
 * sends the token while signed in.
 */
@Singleton
internal class CustomerSessionRepositoryImpl @Inject constructor(
    private val customerService: CustomerService,
    private val sessionStore: CustomerSessionDataSource
) : CustomerSessionRepository, CustomerTokenSource {

    // Null until first read from the store.
    private val session = MutableStateFlow<Loaded?>(null)
    private val loadMutex = Mutex()

    // Sign-ins run one at a time.
    private val signInMutex = Mutex()

    // The token from a sign-in in progress: `me` is sent with it, before the session is signed in.
    @Volatile
    private var pendingToken: String? = null

    override fun getSession(): Flow<CustomerSession> = session
        .onStart { load() }
        .filterNotNull()
        .map { it.stored?.let { stored -> CustomerSession.SignedIn(stored.displayName) } ?: CustomerSession.SignedOut }
        .distinctUntilChanged()

    override suspend fun customerToken(): String? = pendingToken ?: load().stored?.token

    override suspend fun getSignInMethod(): RepositoryResult<SignInMethod> =
        customerService.getLoginMethod().mapCatching { it.toSignInMethod() }.toRepositoryResult()

    override suspend fun signInWithPassword(email: String, password: String): RepositoryResult<Unit> =
        signInMutex.withLock {
            val login = customerService.loginWithPassword(email = email, password = password)
                .getOrElse { return@withLock Result.failure<Unit>(it).toRepositoryResult() }

            pendingToken = login.token
            try {
                val me = customerService.getMe().getOrElse {
                    // Without `me` there's no one to greet: the sign-in fails and the token is dropped.
                    return@withLock Result.failure<Unit>(it).toRepositoryResult()
                }
                signIn(StoredCustomerSession(token = login.token, expiresAt = login.expiresAt, displayName = me.displayName()))
                RepositoryResult.Success(Unit)
            } finally {
                pendingToken = null
            }
        }

    private suspend fun signIn(stored: StoredCustomerSession) {
        load()
        session.value = Loaded(stored)
        // A session the device can't remember still works until the app closes, so a failed write is
        // logged rather than failing the sign-in. The next launch starts signed out.
        runCatching { sessionStore.setSession(stored) }
            .onFailure { Timber.e(it, "Couldn't store the customer session") }
    }

    private suspend fun load(): Loaded = session.value ?: loadMutex.withLock {
        session.value ?: Loaded(
            runCatching { sessionStore.getSession() }
                .onFailure { Timber.e(it, "Couldn't read the customer session") }
                .getOrNull()
        ).also { session.value = it }
    }

    private fun MeQuery.Me.displayName(): String = firstName?.takeIf { it.isNotBlank() } ?: email

    private fun CustomerLoginMethod.toSignInMethod(): SignInMethod = when (this) {
        CustomerLoginMethod.PASSWORD -> SignInMethod.PASSWORD
        CustomerLoginMethod.HOSTED -> SignInMethod.HOSTED
        CustomerLoginMethod.UNKNOWN__ -> throw UnknownSignInMethodException(rawValue)
    }

    /** The session once read from the store: [stored] is null when signed out. */
    private data class Loaded(val stored: StoredCustomerSession?)

    private class UnknownSignInMethodException(method: String) :
        IllegalStateException("The BFF answered an unknown sign-in method: $method")
}
