package com.mindera.alfie.data.customer

import app.cash.turbine.test
import com.mindera.alfie.core.environment.EnvironmentManager
import com.mindera.alfie.core.environment.model.BffApiKey
import com.mindera.alfie.core.environment.model.Environment
import com.mindera.alfie.data.customer.service.CustomerService
import com.mindera.alfie.data.datastore.customer.CustomerSessionDataSource
import com.mindera.alfie.data.datastore.customer.StoredCustomerSession
import com.mindera.alfie.graphql.bff.CustomerLoginCompleteMutation
import com.mindera.alfie.graphql.bff.CustomerLoginStartMutation
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod
import com.mindera.alfie.network.exception.GraphNetworkException
import com.mindera.alfie.repository.bag.Bag
import com.mindera.alfie.repository.bag.BagRepository
import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.HostedSignInPage
import com.mindera.alfie.repository.customer.SignInMethod
import com.mindera.alfie.repository.result.ErrorType
import com.mindera.alfie.repository.result.RepositoryResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
internal class CustomerSessionRepositoryImplTest {

    private val sessionStore = FakeSessionStore()
    private val customerService = FakeCustomerService()

    // The debug menu can switch it; the app restarts when it does.
    private var bffUrl = BFF_URL
    private val environmentManager = mockk<EnvironmentManager> {
        coEvery { current() } answers { Environment.Dev(graphQLUrl = bffUrl, webUrl = "", apiKey = BffApiKey.None) }
    }
    private val bag = FakeBag(sessionStore)
    private val clock = MutableClock(NOW)

    // Unconfined, so the work the session hands to its scope has finished when the call returns.
    private val scope = CoroutineScope(UnconfinedTestDispatcher())
    private val subject = repository()

    // The BFF client asks the session for the token on every call, as the real one does.
    private fun repository(scope: CoroutineScope = this.scope) = CustomerSessionRepositoryImpl(
        customerService = customerService,
        sessionStore = sessionStore,
        environmentManager = environmentManager,
        clock = clock,
        bagRepository = bag,
        scope = scope
    ).also { customerService.tokenSource = it }

    @Test
    fun `getSession - WHEN nothing is stored THEN signed out, sending no customer token`() = runTest {
        subject.getSession().test {
            assertEquals(CustomerSession.SignedOut, awaitItem())
        }
        assertNull(subject.customerToken())
    }

    @Test
    fun `signInWithPassword - WHEN it succeeds THEN signed in, greeting the Customer by first name`() = runTest {
        subject.getSession().test {
            assertEquals(CustomerSession.SignedOut, awaitItem())

            val result = subject.signInWithPassword(email = EMAIL, password = PASSWORD)

            assertEquals(RepositoryResult.Success(Unit), result)
            assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())
        }
        assertEquals(listOf(EMAIL to PASSWORD), customerService.loginCalls)
    }

    @Test
    fun `signInWithPassword - WHEN the Customer has no first name THEN greets them by email`() = runTest {
        customerService.me = MeQuery.Me(email = EMAIL, firstName = null)

        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        subject.getSession().test {
            assertEquals(CustomerSession.SignedIn(displayName = EMAIL), awaitItem())
        }
    }

    @Test
    fun `signInWithPassword - WHEN it succeeds THEN me and every later call send the customer token`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        assertEquals(listOf(TOKEN), customerService.meTokens)
        assertEquals(TOKEN, subject.customerToken())
    }

    // `me` carries the token itself: no other call sends it before the sign-in has finished.
    @Test
    fun `signInWithPassword - WHILE me is in flight THEN other calls still send the API key`() = runTest {
        val meAnswer = CompletableDeferred<Unit>()
        customerService.meGate = meAnswer

        val signIn = launch { subject.signInWithPassword(email = EMAIL, password = PASSWORD) }
        runCurrent()

        assertNull(subject.customerToken())
        meAnswer.complete(Unit)
        signIn.join()
        assertEquals(TOKEN, subject.customerToken())
    }

    @Test
    fun `signInWithPassword - WHEN the Shopper leaves during me THEN the sign-in still finishes and is stored`() = runTest {
        val meAnswer = CompletableDeferred<Unit>()
        customerService.meGate = meAnswer

        val signIn = launch { subject.signInWithPassword(email = EMAIL, password = PASSWORD) }
        runCurrent()
        signIn.cancel()
        meAnswer.complete(Unit)
        signIn.join()

        assertEquals(TOKEN, sessionStore.session?.token)
        assertEquals(TOKEN, repository().customerToken())
    }

    @Test
    fun `signInWithPassword - WHEN it succeeds THEN a relaunch is still signed in`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        val relaunched = repository()

        relaunched.getSession().test {
            assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())
        }
        assertEquals(TOKEN, relaunched.customerToken())
    }

    @Test
    fun `signInWithPassword - WHEN the BFF rejects the credentials THEN stays signed out with its code`() = runTest {
        customerService.loginFailure = GraphNetworkException.UnauthorizedException(
            message = "Invalid credentials",
            extensionCode = INVALID_CREDENTIALS
        )

        val result = subject.signInWithPassword(email = EMAIL, password = "wrong")

        assertEquals(INVALID_CREDENTIALS, assertIs<RepositoryResult.Error>(result).errorResult.extensionCode)
        assertSignedOut()
        assertEquals(emptyList(), customerService.meTokens)
    }

    @Test
    fun `signInWithPassword - WHEN the BFF rate-limits it THEN stays signed out, throttled`() = runTest {
        customerService.loginFailure = GraphNetworkException.ThrottledException(
            code = 429,
            message = "Too many attempts",
            extensionCode = RATE_LIMITED
        )

        val result = subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        assertEquals(ErrorType.THROTTLED, assertIs<RepositoryResult.Error>(result).errorResult.type)
        assertSignedOut()
    }

    @Test
    fun `signInWithPassword - WHEN me fails THEN stays signed out and drops the token`() = runTest {
        customerService.meFailure = GraphNetworkException.ServerException(code = 500, message = "boom")

        val result = subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        assertEquals(ErrorType.SERVER_ERROR, assertIs<RepositoryResult.Error>(result).errorResult.type)
        assertSignedOut()
        assertNull(sessionStore.session)
    }

    @Test
    fun `signInWithPassword - WHEN the session can't be stored THEN still signed in until the app closes`() = runTest {
        sessionStore.writeFailure = IllegalStateException("disk full")

        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        subject.getSession().test {
            assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())
        }
        assertEquals(TOKEN, subject.customerToken())
    }

    @Test
    fun `signInWithPassword - stores which BFF issued the token`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        assertEquals(BFF_URL, sessionStore.session?.bffUrl)
    }

    @Test
    fun `getSession - WHEN the stored session has expired at launch THEN signed out, deleted with the Cart id, nothing said`() =
        runTest {
            sessionStore.session = stored(expiresAt = "2026-06-01T11:59:59Z")

            // Deleted on the read, before any BFF call asks for the token.
            subject.getSession().test {
                assertEquals(CustomerSession.SignedOut, awaitItem())
            }
            assertNull(sessionStore.session)
            assertEquals(1, bag.clearBagCalls)
            // The Cart id first, as on Sign out.
            assertEquals(TOKEN, bag.storedTokenAtClear)
            assertNull(subject.customerToken())
            subject.getSignInExpiries().test { expectNoEvents() }
        }

    @Test
    fun `getSession - WHEN the Shopper signs in before an expired session's deletion runs THEN the new session is kept, the Bag emptied`() =
        runTest {
            sessionStore.session = stored(expiresAt = "2026-06-01T11:59:59Z")
            // Queued, so the deletion waits until the test lets it run.
            val subject = repository(CoroutineScope(StandardTestDispatcher(testScheduler)))
            subject.getSession().test { assertEquals(CustomerSession.SignedOut, awaitItem()) }

            customerService.me = MeQuery.Me(email = EMAIL, firstName = "Robin")
            subject.signInWithPassword(email = EMAIL, password = PASSWORD)
            runCurrent()

            assertEquals("Robin", sessionStore.session?.displayName)
            // The expired Customer's Cart id isn't carried into the new session.
            assertEquals(1, bag.clearBagCalls)
            subject.getSession().test {
                assertEquals(CustomerSession.SignedIn(displayName = "Robin"), awaitItem())
            }
        }

    // The device clock can be wrong: while the app runs, the BFF decides when the token ends.
    @Test
    fun `customerToken - WHEN the session passes its expiresAt while the app runs THEN still signed in, token sent`() =
        runTest {
            sessionStore.session = stored(expiresAt = "2026-06-01T12:00:01Z")
            assertEquals(TOKEN, subject.customerToken())

            clock.instant = Instant.parse("2026-06-01T12:00:02Z")

            assertEquals(TOKEN, subject.customerToken())
            subject.getSession().test {
                assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())
            }
            subject.getSignInExpiries().test { expectNoEvents() }
            assertEquals(stored(expiresAt = "2026-06-01T12:00:01Z"), sessionStore.session)
        }

    @Test
    fun `signInExpired - WHEN the BFF refuses the session's token THEN signed out, Bag emptied, token deleted, Shopper told`() =
        runTest {
            subject.signInWithPassword(email = EMAIL, password = PASSWORD)

            subject.signInExpired(TOKEN)

            subject.getSignInExpiries().test { awaitItem() }
            assertSignedOut()
            assertNull(sessionStore.session)
            assertEquals(1, bag.clearBagCalls)
            // The Cart id first, as on Sign out.
            assertEquals(TOKEN, bag.storedTokenAtClear)
            // The BFF has already ended the session.
            assertEquals(emptyList(), customerService.logoutTokens)
        }

    @Test
    fun `signInExpired - WHEN several calls are refused THEN the Shopper is told once`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        subject.signInExpired(TOKEN)
        subject.signInExpired(TOKEN)

        subject.getSignInExpiries().test {
            awaitItem()
            expectNoEvents()
        }
        assertEquals(1, bag.clearBagCalls)
    }

    // A call already on its way with an older token, or customerLogout's token after Sign out.
    @Test
    fun `signInExpired - WHEN the BFF refuses another token THEN still signed in, nothing said`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        subject.signInExpired("an-older-token")

        assertEquals(TOKEN, subject.customerToken())
        assertEquals(0, bag.clearBagCalls)
        subject.getSignInExpiries().test { expectNoEvents() }
    }

    @Test
    fun `signInExpired - WHEN signed out THEN nothing happens`() = runTest {
        subject.signInExpired(TOKEN)

        assertEquals(0, bag.clearBagCalls)
        subject.getSignInExpiries().test { expectNoEvents() }
    }

    // As on iOS: the token was never stored, so there's no sign-in to end; the sign-in fails instead.
    @Test
    fun `signInWithPassword - WHEN the BFF refuses me's token THEN stays signed out with the sign-in error, nothing said`() =
        runTest {
            customerService.meRefused = "ERR_SESSION_EXPIRED"

            val result = subject.signInWithPassword(email = EMAIL, password = PASSWORD)

            assertIs<RepositoryResult.Error>(result)
            assertSignedOut()
            assertEquals(0, bag.clearBagCalls)
            subject.getSignInExpiries().test { expectNoEvents() }
        }

    @Test
    fun `getSession - WHEN the stored session is still valid THEN signed in`() = runTest {
        sessionStore.session = stored(expiresAt = "2026-06-01T12:00:01+00:00")

        subject.getSession().test {
            assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())
        }
        assertEquals(TOKEN, subject.customerToken())
    }

    @Test
    fun `getSession - WHEN another BFF issued the stored session THEN signed out, sending no customer token`() = runTest {
        sessionStore.session = stored(bffUrl = "https://another-bff.invalid/graphql")

        assertSignedOut()
    }

    @Test
    fun `getSession - WHEN the store can't be read THEN signed out, and the next call reads it again`() = runTest {
        sessionStore.session = stored()
        sessionStore.readFailure = IOException("disk busy")

        subject.getSession().test {
            assertEquals(CustomerSession.SignedOut, awaitItem())

            sessionStore.readFailure = null
            assertEquals(TOKEN, subject.customerToken())
            assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())
        }
    }

    @Test
    fun `customerToken - WHEN the first read is cancelled THEN the next call reads the store again`() = runTest {
        sessionStore.session = stored()
        sessionStore.readGate = CompletableDeferred()

        val firstRead = launch { subject.customerToken() }
        runCurrent()
        firstRead.cancel()
        firstRead.join()
        sessionStore.readGate = null

        assertTrue(firstRead.isCancelled)
        assertEquals(TOKEN, subject.customerToken())
    }

    @Test
    fun `startHostedSignIn - returns the platform's page and its state, and signs nothing in`() = runTest {
        val result = subject.startHostedSignIn()

        assertEquals(RepositoryResult.Success(HostedSignInPage(url = HOSTED_URL, state = STATE)), result)
        assertSignedOut()
    }

    @Test
    fun `startHostedSignIn - WHEN the page isn't an https link THEN fails, opening nothing`() = runTest {
        for (url in listOf("http://shopify.com/login", "https:///login", "com.other.app:/login", "javascript:alert(1)", "not a link")) {
            customerService.loginStartUrl = url

            assertIs<RepositoryResult.Error>(subject.startHostedSignIn(), url)
        }
    }

    @Test
    fun `startHostedSignIn - WHEN the call fails THEN returns the error`() = runTest {
        customerService.loginStartFailure = GraphNetworkException.NetworkException(code = 1000, message = "offline")

        val result = subject.startHostedSignIn()

        assertEquals(ErrorType.NETWORK, assertIs<RepositoryResult.Error>(result).errorResult.type)
    }

    @Test
    fun `completeHostedSignIn - WHEN it succeeds THEN signed in and stored, me and later calls send the token`() = runTest {
        val result = subject.completeHostedSignIn(code = CODE, state = STATE)

        assertEquals(RepositoryResult.Success(Unit), result)
        assertEquals(listOf(CODE to STATE), customerService.loginCompleteCalls)
        subject.getSession().test {
            assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())
        }
        assertEquals(listOf(TOKEN), customerService.meTokens)
        assertEquals(TOKEN, subject.customerToken())
        assertEquals(stored(), sessionStore.session)
    }

    @Test
    fun `completeHostedSignIn - WHEN the state doesn't match THEN stays signed out with its code`() = runTest {
        customerService.loginCompleteFailure = GraphNetworkException.BadRequestException(
            message = "State mismatch",
            extensionCode = LOGIN_STATE_MISMATCH
        )

        val result = subject.completeHostedSignIn(code = CODE, state = "another-state")

        assertEquals(LOGIN_STATE_MISMATCH, assertIs<RepositoryResult.Error>(result).errorResult.extensionCode)
        assertSignedOut()
        assertEquals(emptyList(), customerService.meTokens)
    }

    @Test
    fun `completeHostedSignIn - WHEN me fails THEN stays signed out and ends the session it started on the BFF`() =
        runTest {
            customerService.meFailure = GraphNetworkException.ServerException(code = 500, message = "boom")

            val result = subject.completeHostedSignIn(code = CODE, state = STATE)

            assertEquals(ErrorType.SERVER_ERROR, assertIs<RepositoryResult.Error>(result).errorResult.type)
            assertSignedOut()
            assertNull(sessionStore.session)
            assertEquals(listOf(TOKEN), customerService.logoutTokens)
        }

    @Test
    fun `getSignInMethod - asks the BFF every time`() = runTest {
        assertEquals(RepositoryResult.Success(SignInMethod.PASSWORD), subject.getSignInMethod())

        customerService.loginMethod = CustomerLoginMethod.HOSTED

        assertEquals(RepositoryResult.Success(SignInMethod.HOSTED), subject.getSignInMethod())
        assertEquals(2, customerService.loginMethodCalls)
    }

    @Test
    fun `getSignInMethod - WHEN the call fails THEN returns the error`() = runTest {
        customerService.loginMethodFailure = GraphNetworkException.NetworkException(code = 1000, message = "offline")

        val result = subject.getSignInMethod()

        assertEquals(ErrorType.NETWORK, assertIs<RepositoryResult.Error>(result).errorResult.type)
    }

    @Test
    fun `signOut - signs out, deletes the token, empties the Bag and tells the BFF with the token`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        subject.getSession().test {
            assertEquals(CustomerSession.SignedIn(displayName = "Casey"), awaitItem())

            subject.signOut()

            assertEquals(CustomerSession.SignedOut, awaitItem())
        }
        assertNull(subject.customerToken())
        assertNull(sessionStore.session)
        assertEquals(1, bag.clearBagCalls)
        // The Cart id goes first: a kill part-way can't leave a signed-out device with the Customer's Cart.
        assertEquals(TOKEN, bag.storedTokenAtClear)
        assertEquals(listOf(TOKEN), customerService.logoutTokens)
        // Already signed out on the device when the BFF is told: the call carries the token by itself.
        assertEquals(listOf<String?>(null), customerService.sessionTokensAtLogout)
    }

    @Test
    fun `signOut - WHEN customerLogout fails THEN the device is signed out and the Bag empty anyway`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)
        customerService.logoutFailure = GraphNetworkException.NetworkException(code = 1000, message = "offline")

        subject.signOut()

        assertEquals(listOf(TOKEN), customerService.logoutTokens)
        assertSignedOut()
        assertNull(sessionStore.session)
        assertEquals(1, bag.clearBagCalls)
    }

    @Test
    fun `signOut - WHEN signed out THEN a relaunch is still signed out`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)
        subject.signOut()

        val relaunched = repository()

        relaunched.getSession().test {
            assertEquals(CustomerSession.SignedOut, awaitItem())
        }
        assertNull(relaunched.customerToken())
    }

    // Run from the Account screen's scope: leaving the screen cancels the caller.
    @Test
    fun `signOut - WHEN the caller is cancelled part-way THEN the sign-out still finishes`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)
        val clearAnswer = CompletableDeferred<Unit>()
        sessionStore.clearGate = clearAnswer

        val signOut = launch { subject.signOut() }
        runCurrent()
        signOut.cancel()
        clearAnswer.complete(Unit)
        signOut.join()

        assertNull(sessionStore.session)
        assertEquals(1, bag.clearBagCalls)
        assertEquals(listOf(TOKEN), customerService.logoutTokens)
        assertNull(repository().customerToken())
    }

    @Test
    fun `signOut - WHILE customerLogout is in flight THEN a new sign-in doesn't wait for it`() = runTest {
        subject.signInWithPassword(email = EMAIL, password = PASSWORD)
        val logoutAnswer = CompletableDeferred<Unit>()
        customerService.logoutGate = logoutAnswer

        val signOut = launch { subject.signOut() }
        runCurrent()

        assertEquals(RepositoryResult.Success(Unit), subject.signInWithPassword(email = EMAIL, password = PASSWORD))
        logoutAnswer.complete(Unit)
        signOut.join()
        assertEquals(TOKEN, subject.customerToken())
    }

    @Test
    fun `signInWithPassword - WHEN me fails THEN ends the session it started on the BFF`() = runTest {
        customerService.meFailure = GraphNetworkException.ServerException(code = 500, message = "boom")

        subject.signInWithPassword(email = EMAIL, password = PASSWORD)

        assertEquals(listOf(TOKEN), customerService.logoutTokens)
        assertEquals(0, bag.clearBagCalls)
    }

    @Test
    fun `signOut - WHEN already signed out THEN does nothing`() = runTest {
        subject.signOut()

        assertEquals(emptyList(), customerService.logoutTokens)
        assertEquals(0, bag.clearBagCalls)
    }

    private suspend fun assertSignedOut() {
        subject.getSession().test {
            assertEquals(CustomerSession.SignedOut, awaitItem())
        }
        assertNull(subject.customerToken())
    }

    private fun stored(expiresAt: String = EXPIRES_AT, bffUrl: String = BFF_URL) =
        StoredCustomerSession(token = TOKEN, expiresAt = expiresAt, displayName = "Casey", bffUrl = bffUrl)

    private class FakeSessionStore : CustomerSessionDataSource {
        var session: StoredCustomerSession? = null
        var readFailure: Throwable? = null
        var writeFailure: Throwable? = null

        // When set, a read waits on it, so a test can cancel the read part-way.
        var readGate: CompletableDeferred<Unit>? = null

        override suspend fun getSession(): StoredCustomerSession? {
            readGate?.await()
            readFailure?.let { throw it }
            return session
        }

        override suspend fun setSession(session: StoredCustomerSession) {
            writeFailure?.let { throw it }
            this.session = session
        }

        // When set, deleting the session waits on it.
        var clearGate: CompletableDeferred<Unit>? = null

        override suspend fun clearSession() {
            clearGate?.await()
            session = null
        }
    }

    private class FakeBag(private val sessionStore: FakeSessionStore) : BagRepository {
        var clearBagCalls = 0
        var storedTokenAtClear: String? = null

        override suspend fun clearBag() {
            clearBagCalls++
            storedTokenAtClear = sessionStore.session?.token
        }

        override fun getBag(): Flow<RepositoryResult<Bag>> = error("Not used")

        override suspend fun refreshBag(): RepositoryResult<Bag> = error("Not used")

        override suspend fun addToBag(variantId: String, productId: String?, quantity: Int): RepositoryResult<Bag> =
            error("Not used")

        override suspend fun removeFromBag(lineId: String): RepositoryResult<Bag> = error("Not used")
    }

    /** Records the token each `me` and `customerLogout` was sent with. */
    private class FakeCustomerService : CustomerService {
        lateinit var tokenSource: CustomerSessionRepositoryImpl

        var loginMethod = CustomerLoginMethod.PASSWORD
        var loginMethodFailure: Throwable? = null
        var loginMethodCalls = 0

        var loginFailure: Throwable? = null
        val loginCalls = mutableListOf<Pair<String, String>>()

        var me = MeQuery.Me(email = EMAIL, firstName = "Casey")
        var meFailure: Throwable? = null
        val meTokens = mutableListOf<String>()

        // When set, `me` answers once it completes.
        var meGate: CompletableDeferred<Unit>? = null

        override suspend fun getLoginMethod(): Result<CustomerLoginMethod> {
            loginMethodCalls++
            return loginMethodFailure?.let { Result.failure(it) } ?: Result.success(loginMethod)
        }

        override suspend fun loginWithPassword(
            email: String,
            password: String
        ): Result<CustomerLoginWithPasswordMutation.CustomerLoginWithPassword> {
            loginCalls += email to password
            return loginFailure?.let { Result.failure(it) }
                ?: Result.success(CustomerLoginWithPasswordMutation.CustomerLoginWithPassword(token = TOKEN, expiresAt = EXPIRES_AT))
        }

        var loginStartUrl = HOSTED_URL
        var loginStartFailure: Throwable? = null

        override suspend fun loginStart(): Result<CustomerLoginStartMutation.CustomerLoginStart> =
            loginStartFailure?.let { Result.failure(it) }
                ?: Result.success(CustomerLoginStartMutation.CustomerLoginStart(url = loginStartUrl, state = STATE))

        var loginCompleteFailure: Throwable? = null
        val loginCompleteCalls = mutableListOf<Pair<String, String>>()

        override suspend fun loginComplete(
            code: String,
            state: String
        ): Result<CustomerLoginCompleteMutation.CustomerLoginComplete> {
            loginCompleteCalls += code to state
            return loginCompleteFailure?.let { Result.failure(it) }
                ?: Result.success(CustomerLoginCompleteMutation.CustomerLoginComplete(token = TOKEN, expiresAt = EXPIRES_AT))
        }

        // When set, the BFF refuses `me`'s token with this code, as the BFF client reports it.
        var meRefused: String? = null

        override suspend fun getMe(token: String): Result<MeQuery.Me> {
            meTokens += token
            meGate?.await()
            meRefused?.let { code ->
                tokenSource.signInExpired(token)
                return Result.failure(GraphNetworkException.UnauthorizedException(message = "Refused", extensionCode = code))
            }
            return meFailure?.let { Result.failure(it) } ?: Result.success(me)
        }

        var logoutFailure: Throwable? = null
        val logoutTokens = mutableListOf<String>()
        val sessionTokensAtLogout = mutableListOf<String?>()

        // When set, `customerLogout` answers once it completes.
        var logoutGate: CompletableDeferred<Unit>? = null

        override suspend fun logout(token: String): Result<Boolean> {
            logoutTokens += token
            sessionTokensAtLogout += tokenSource.customerToken()
            logoutGate?.await()
            return logoutFailure?.let { Result.failure(it) } ?: Result.success(true)
        }
    }

    private class MutableClock(var instant: Instant) : Clock() {
        override fun instant(): Instant = instant

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId?): Clock = this
    }

    private companion object {
        const val EMAIL = "customer@mock.invalid"
        const val PASSWORD = "mock-password"
        const val TOKEN = "customer-token"
        const val EXPIRES_AT = "2026-12-31T00:00:00Z"
        const val BFF_URL = "http://10.0.2.2:4000/graphql"
        val NOW: Instant = Instant.parse("2026-06-01T12:00:00Z")
        const val INVALID_CREDENTIALS = "ERR_INVALID_CREDENTIALS"
        const val RATE_LIMITED = "ERR_RATE_LIMITED"
        const val LOGIN_STATE_MISMATCH = "ERR_LOGIN_STATE_MISMATCH"
        const val HOSTED_URL = "https://shopify.com/authentication/1/oauth/authorize?state=hosted-state"
        const val STATE = "hosted-state"
        const val CODE = "one-time-code"
    }
}
