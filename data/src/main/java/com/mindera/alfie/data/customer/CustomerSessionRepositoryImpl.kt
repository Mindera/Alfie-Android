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
import com.mindera.alfie.repository.customer.HostedSignInPage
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
import java.net.URI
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
 * A stored session counts as signed out when another BFF issued it (the debug menu can switch
 * environment), or when it is found past its `expiresAt` at launch. Sign-in expiry, when the BFF refuses
 * the token, clears what Sign out clears, without `customerLogout`. While the app runs, the BFF alone
 * decides when the token ends: the device clock can be wrong.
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

    override fun getSession(): Flow<CustomerSession> = flow {
        // A failed read shows signed out until a later read succeeds.
        emit(load())
        emitAll(session.filterNotNull())
    }
        .map { loaded -> loaded.stored?.let { CustomerSession.SignedIn(it.displayName) } ?: CustomerSession.SignedOut }
        .distinctUntilChanged()

    override fun getSignInExpiries(): Flow<Unit> = signInExpiries.receiveAsFlow()

    override suspend fun customerToken(): String? = load().stored?.token

    override fun signInExpired(customerToken: String) = endSignIn(customerToken)

    override suspend fun getSignInMethod(): RepositoryResult<SignInMethod> =
        customerService.getLoginMethod().mapCatching { it.toSignInMethod() }.toRepositoryResult()

    override suspend fun signInWithPassword(email: String, password: String): RepositoryResult<Unit> =
        sessionMutex.withLock {
            val login = customerService.loginWithPassword(email = email, password = password)
                .getOrElse { return@withLock Result.failure<Unit>(it).toRepositoryResult() }
            startSession(token = login.token, expiresAt = login.expiresAt)
        }

    override suspend fun startHostedSignIn(): RepositoryResult<HostedSignInPage> =
        customerService.loginStart().mapCatching { start ->
            // The page opens in a browser: only an https page, never another app or a script.
            check(start.url.isHttps()) { "The BFF answered a Hosted sign-in page that isn't https" }
            HostedSignInPage(url = start.url, state = start.state)
        }.toRepositoryResult()

    override suspend fun completeHostedSignIn(code: String, state: String): RepositoryResult<Unit> =
        sessionMutex.withLock {
            val login = customerService.loginComplete(code = code, state = state)
                .getOrElse { return@withLock Result.failure<Unit>(it).toRepositoryResult() }
            startSession(token = login.token, expiresAt = login.expiresAt)
        }

    /**
     * Once the BFF has signed the Customer in, the sign-in finishes even if the Shopper leaves sign-in: they
     * come back signed in. Without `me` there's no one to greet: the sign-in fails, and ends its session on
     * the BFF.
     */
    private suspend fun startSession(token: String, expiresAt: String): RepositoryResult<Unit> =
        withContext(NonCancellable) {
            customerService.getMe(token)
                .onFailure { logOut(token) }
                .map { me ->
                    signIn(
                        StoredCustomerSession(
                            token = token,
                            expiresAt = expiresAt,
                            displayName = me.displayName(),
                            bffUrl = environmentManager.current().graphQLUrl
                        )
                    )
                }
                .toRepositoryResult()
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
            if (ended) signInExpiries.trySend(Unit)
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
     * The stored session, or null when the store can't be read. One found past its `expiresAt` is signed out
     * at once, and deleted with its Bag after the read: the read holds the load lock, which emptying the Bag
     * can wait for. The Shopper wasn't using it, so isn't told.
     */
    private suspend fun read(): Loaded? = attempt { sessionStore.getSession() }
        .onFailure { Timber.e(it, "Couldn't read the customer session") }
        .map { stored -> stored?.takeIf { it.bffUrl == environmentManager.current().graphQLUrl } }
        .map { stored ->
            if (stored?.isExpired() == true) {
                forgetExpiredAtLaunch()
                Loaded(null)
            } else {
                Loaded(stored)
            }
        }
        .getOrNull()

    // The Bag is the expired Customer's either way. A sign-in in between, such as Hosted sign-in finishing on
    // a cold start, has already replaced the stored session, so only the Bag goes.
    private fun forgetExpiredAtLaunch() {
        scope.launch {
            sessionMutex.withLock {
                if (load().stored == null) forgetSession() else bagRepository.clearBag()
            }
        }
    }

    private fun StoredCustomerSession.isExpired(): Boolean = try {
        !OffsetDateTime.parse(expiresAt).toInstant().isAfter(clock.instant())
    } catch (exception: DateTimeParseException) {
        // The BFF decides when the token ends: one it can't date is sent until the BFF refuses it.
        Timber.w(exception, "The customer session's expiry isn't a date")
        false
    }

    // Not a link at all is not an https one.
    private fun String.isHttps(): Boolean = runCatching { URI(this) }.getOrNull()
        ?.let { it.scheme.equals("https", ignoreCase = true) && !it.host.isNullOrBlank() } == true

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
