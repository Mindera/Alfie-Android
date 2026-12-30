package com.mindera.alfie.data.customer

import com.mindera.alfie.core.commons.di.SingletonIoScope
import com.mindera.alfie.core.environment.EnvironmentManager
import com.mindera.alfie.data.customer.service.CustomerService
import com.mindera.alfie.data.datastore.customer.CustomerSessionDataSource
import com.mindera.alfie.data.datastore.customer.StoredCustomerSession
import com.mindera.alfie.data.toRepositoryResult
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod
import com.mindera.alfie.network.interceptor.CustomerTokenSource
import com.mindera.alfie.network.interceptor.SignInExpiryListener
import com.mindera.alfie.repository.bag.BagRepository
import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import com.mindera.alfie.repository.customer.SignInMethod
import com.mindera.alfie.repository.result.RepositoryResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Clock
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * The customer session, the only place that knows the Customer's token. A singleton, so the Account tab,
 * sign-in and the BFF client share it: it is also the client's [CustomerTokenSource], so every BFF call
 * sends the token while signed in, and its [SignInExpiryListener], told when the BFF refuses a token.
 *
 * A stored session counts as signed out when it has expired, or when another BFF issued it (the debug
 * menu can switch environment). Sign-in expiry, when the BFF refuses the token or it passes its
 * `expiresAt`, clears what Sign out clears, without `customerLogout`.
 */
@Singleton
internal class CustomerSessionRepositoryImpl @Inject constructor(
    private val customerService: CustomerService,
    private val sessionStore: CustomerSessionDataSource,
    private val environmentManager: EnvironmentManager,
    private val clock: Clock,
    private val bagRepository: BagRepository,
    @SingletonIoScope private val scope: CoroutineScope
) : CustomerSessionRepository, CustomerTokenSource, SignInExpiryListener {

    // Null until read from the store. A failed read leaves it null, so the next call reads again.
    private val session = MutableStateFlow<Loaded?>(null)
    private val loadMutex = Mutex()

    private val sessionMutex = Mutex()

    // Conflated: several refused calls before the message shows are one Sign-in expiry.
    private val signInExpiries = Channel<Unit>(Channel.CONFLATED)

    // The token of a session found expired at launch: the Shopper wasn't using it, so isn't told.
    @Volatile
    private var expiredAtLaunch: String? = null

    override fun getSession(): Flow<CustomerSession> = flow {
        // A failed read shows signed out until a later read succeeds.
        emit(load())
        emitAll(session.filterNotNull())
    }
        .map { loaded ->
            loaded.stored?.takeUnless { it.isExpired() }?.let { CustomerSession.SignedIn(it.displayName) }
                ?: CustomerSession.SignedOut
        }
        .distinctUntilChanged()

    override fun getSignInExpiries(): Flow<Unit> = signInExpiries.receiveAsFlow()

    // A token past its expiresAt is never sent: the session ends instead.
    override suspend fun customerToken(): String? {
        val stored = load().stored ?: return null
        if (stored.isExpired()) {
            endSignIn(stored.token)
            return null
        }
        return stored.token
    }

    override suspend fun signInExpired(customerToken: String) = endSignIn(customerToken)

    override suspend fun getSignInMethod(): RepositoryResult<SignInMethod> =
        customerService.getLoginMethod().mapCatching { it.toSignInMethod() }.toRepositoryResult()

    override suspend fun signInWithPassword(email: String, password: String): RepositoryResult<Unit> =
        sessionMutex.withLock {
            val login = customerService.loginWithPassword(email = email, password = password)
                .getOrElse { return@withLock Result.failure<Unit>(it).toRepositoryResult() }

            // Once the BFF has signed the Customer in, the sign-in finishes even if the Shopper leaves
            // sign-in: they come back signed in.
            withContext(NonCancellable) {
                customerService.getMe(login.token)
                    // Without `me` there's no one to greet: the sign-in fails, and ends its session on the BFF.
                    .onFailure { logOut(login.token) }
                    .map { me ->
                        signIn(
                            StoredCustomerSession(
                                token = login.token,
                                expiresAt = login.expiresAt,
                                displayName = me.displayName(),
                                bffUrl = environmentManager.current().graphQLUrl
                            )
                        )
                    }
                    .toRepositoryResult()
            }
        }

    // Leaving the screen mustn't stop a sign-out half-way: the token would come back at the next launch, and
    // the session would stay open on the BFF.
    override suspend fun signOut() {
        withContext(NonCancellable) {
            val token = sessionMutex.withLock {
                load().stored?.token?.also { forgetSession() }
            } ?: return@withContext
            // Outside the lock, so a sign-in right after an offline sign-out doesn't wait on this call.
            logOut(token)
        }
    }

    /**
     * Sign-in expiry for [token], when it is still the session's: any other token has no sign-in to end. As
     * Sign out, without `customerLogout`: the BFF has already ended the session.
     *
     * Not awaited: the BFF client reports from inside a call, which may hold the Bag's lock while emptying
     * the Bag waits for that lock.
     */
    private fun endSignIn(token: String) {
        scope.launch {
            val ended = sessionMutex.withLock {
                (load().stored?.token == token).also { isTheSession -> if (isTheSession) forgetSession() }
            }
            if (ended && token != expiredAtLaunch) signInExpiries.trySend(Unit)
        }
    }

    private suspend fun logOut(token: String) {
        customerService.logout(token)
            .onFailure { Timber.w(it, "customerLogout failed: the device is signed out anyway") }
    }

    // A token that can't be deleted comes back at the next launch, so the failure is logged; the
    // session is signed out until then either way.
    private suspend fun forgetSession() {
        session.value = Loaded(null)
        // The Cart id before the token, so a kill in between can't leave a signed-out device with the
        // Customer's Cart.
        bagRepository.clearBag()
        attempt { sessionStore.clearSession() }
            .onFailure { Timber.e(it, "Couldn't delete the customer session") }
    }

    private suspend fun signIn(stored: StoredCustomerSession) {
        // Under the load lock, so a read of the store still in flight can't overwrite it.
        loadMutex.withLock { session.value = Loaded(stored) }
        // A session the device can't remember still works until the app closes, so a failed write is
        // logged rather than failing the sign-in. The next launch starts signed out.
        attempt { sessionStore.setSession(stored) }
            .onFailure { Timber.e(it, "Couldn't store the customer session") }
    }

    private suspend fun load(): Loaded = session.value ?: loadMutex.withLock {
        session.value ?: read()?.also { session.value = it } ?: Loaded(null)
    }

    /**
     * The stored session, or null when the store can't be read. One that has already expired is kept until
     * it is deleted, which can't happen here: the read holds the load lock, which the BFF client needs.
     */
    private suspend fun read(): Loaded? = attempt { sessionStore.getSession() }
        .onFailure { Timber.e(it, "Couldn't read the customer session") }
        .map { stored -> Loaded(stored?.takeIf { it.bffUrl == environmentManager.current().graphQLUrl }) }
        .onSuccess { loaded ->
            loaded.stored?.takeIf { it.isExpired() }?.let { expired ->
                expiredAtLaunch = expired.token
                endSignIn(expired.token)
            }
        }
        .getOrNull()

    private fun StoredCustomerSession.isExpired(): Boolean = try {
        !OffsetDateTime.parse(expiresAt).toInstant().isAfter(clock.instant())
    } catch (exception: DateTimeParseException) {
        // The BFF decides when the token ends: one it can't date is sent until the BFF refuses it.
        Timber.w(exception, "The customer session's expiry isn't a date")
        false
    }

    private fun MeQuery.Me.displayName(): String = firstName?.takeIf { it.isNotBlank() } ?: email

    private fun CustomerLoginMethod.toSignInMethod(): SignInMethod = when (this) {
        CustomerLoginMethod.PASSWORD -> SignInMethod.PASSWORD
        CustomerLoginMethod.HOSTED -> SignInMethod.HOSTED
        CustomerLoginMethod.UNKNOWN__ -> throw UnknownSignInMethodException(rawValue)
    }

    /** [runCatching], except that a cancelled coroutine stays cancelled. */
    private inline fun <T> attempt(block: () -> T): Result<T> =
        runCatching(block).onFailure { if (it is CancellationException) throw it }

    /** The session once read from the store: [stored] is null when signed out. */
    private data class Loaded(val stored: StoredCustomerSession?)

    private class UnknownSignInMethodException(method: String) :
        IllegalStateException("The BFF answered an unknown sign-in method: $method")
}
