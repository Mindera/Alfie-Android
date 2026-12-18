package com.mindera.alfie.data.customer

import app.cash.turbine.test
import com.mindera.alfie.data.customer.service.CustomerService
import com.mindera.alfie.data.datastore.customer.CustomerSessionDataSource
import com.mindera.alfie.data.datastore.customer.StoredCustomerSession
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod
import com.mindera.alfie.network.exception.GraphNetworkException
import com.mindera.alfie.repository.customer.CustomerSession
import com.mindera.alfie.repository.customer.SignInMethod
import com.mindera.alfie.repository.result.ErrorType
import com.mindera.alfie.repository.result.RepositoryResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

internal class CustomerSessionRepositoryImplTest {

    private val sessionStore = FakeSessionStore()
    private val customerService = FakeCustomerService()
    private val subject = repository()

    // The BFF client asks the session for the token on every call, as the real one does.
    private fun repository() = CustomerSessionRepositoryImpl(customerService = customerService, sessionStore = sessionStore)
        .also { customerService.tokenSource = it }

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

        assertEquals(listOf<String?>(TOKEN), customerService.meTokens)
        assertEquals(TOKEN, subject.customerToken())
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
        assertEquals(emptyList<String?>(), customerService.meTokens)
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

    private suspend fun assertSignedOut() {
        subject.getSession().test {
            assertEquals(CustomerSession.SignedOut, awaitItem())
        }
        assertNull(subject.customerToken())
    }

    private class FakeSessionStore : CustomerSessionDataSource {
        var session: StoredCustomerSession? = null
        var writeFailure: Throwable? = null

        override suspend fun getSession(): StoredCustomerSession? = session

        override suspend fun setSession(session: StoredCustomerSession) {
            writeFailure?.let { throw it }
            this.session = session
        }
    }

    /** Records the token each `me` was sent with, reading it from the session as the BFF client does. */
    private class FakeCustomerService : CustomerService {
        lateinit var tokenSource: CustomerSessionRepositoryImpl

        var loginMethod = CustomerLoginMethod.PASSWORD
        var loginMethodFailure: Throwable? = null
        var loginMethodCalls = 0

        var loginFailure: Throwable? = null
        val loginCalls = mutableListOf<Pair<String, String>>()

        var me = MeQuery.Me(email = EMAIL, firstName = "Casey")
        var meFailure: Throwable? = null
        val meTokens = mutableListOf<String?>()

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

        override suspend fun getMe(): Result<MeQuery.Me> {
            meTokens += tokenSource.customerToken()
            return meFailure?.let { Result.failure(it) } ?: Result.success(me)
        }
    }

    private companion object {
        const val EMAIL = "customer@mock.invalid"
        const val PASSWORD = "mock-password"
        const val TOKEN = "customer-token"
        const val EXPIRES_AT = "2026-12-31T00:00:00Z"
        const val INVALID_CREDENTIALS = "ERR_INVALID_CREDENTIALS"
        const val RATE_LIMITED = "ERR_RATE_LIMITED"
    }
}
