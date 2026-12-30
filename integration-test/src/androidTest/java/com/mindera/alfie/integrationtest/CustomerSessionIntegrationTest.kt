package com.mindera.alfie.integrationtest

import com.mindera.alfie.core.testseed.SeedAnchors
import com.mindera.alfie.graphql.bff.CustomerLoginMethodQuery
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.CustomerLogoutMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod
import com.mindera.alfie.network.exception.GraphNetworkException
import com.mindera.alfie.network.extension.unwrap
import com.mindera.alfie.network.interceptor.withCustomerToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Password sign-in and Sign out against the **Mock BFF**: the spec's journeys 1–4. The Customers are the
 * seed anchors' `customers`, never hard-coded.
 */
internal class CustomerSessionIntegrationTest : BffIntegrationTest() {

    // Journey 1.
    @Test
    fun customerLoginMethod_isPasswordSignIn() = withBff { client ->
        val method = client.query(CustomerLoginMethodQuery()).unwrap().getOrThrow().customerLoginMethod

        assertEquals(CustomerLoginMethod.PASSWORD, method)
    }

    // Journey 2: the sign-in, then `me` in its own operation, sent with the customer token as the session
    // sends it (withCustomerToken); then a later call, sent with the session's token.
    @Test
    fun passwordSignIn_asTheDefaultCustomer_meGreetsThemByFirstName() {
        assumeCustomersCanSignIn()

        val session = signInAsTheDefaultCustomer()
        assertTrue(session.token.isNotBlank(), "Sign-in should return a token")
        assertTrue(session.expiresAt.isNotBlank(), "Sign-in should return when the token expires")

        val me = withBff { client -> client.query(MeQuery()).withCustomerToken(session.token).unwrap().getOrThrow().me }

        assertEquals(SeedAnchors.Customers.Default.firstName, me.firstName)
        assertEquals(SeedAnchors.Customers.Default.email, me.email)

        val later = withBff(customerToken = session.token) { client -> client.query(MeQuery()).unwrap().getOrThrow().me }

        assertEquals(SeedAnchors.Customers.Default.email, later.email)
    }

    // Journey 3: the app shows "Email or password is incorrect" for this code (SignInViewModelTest).
    @Test
    fun passwordSignIn_withAWrongPassword_isInvalidCredentials() {
        assumeCustomersCanSignIn()

        val failure = withBff { client ->
            client.mutation(
                CustomerLoginWithPasswordMutation(email = SeedAnchors.Customers.Default.email, password = "not-the-password")
            ).unwrap().exceptionOrNull()
        }

        assertTrue(failure is GraphNetworkException, "Expected a BFF error, got $failure")
        assertEquals(INVALID_CREDENTIALS, (failure as GraphNetworkException).extensionCode)
    }

    // Journey 4: once signed out, the old token is refused. `customerLogout` goes as the session sends it:
    // signed out already, with the old token on the call (withCustomerToken).
    @Test
    fun signOut_theOldTokenGetsA401() {
        assumeCustomersCanSignIn()
        val token = signInAsTheDefaultCustomer().token

        val loggedOut = withBff { client ->
            client.mutation(CustomerLogoutMutation()).withCustomerToken(token).unwrap().getOrThrow().customerLogout
        }
        val failure = withBff(customerToken = token) { client -> client.query(MeQuery()).unwrap().exceptionOrNull() }

        assertTrue(loggedOut, "customerLogout should succeed")
        assertTrue(failure is GraphNetworkException.UnauthorizedException, "Expected a 401, got $failure")
    }

    private fun signInAsTheDefaultCustomer() = withBff { client ->
        client.mutation(
            CustomerLoginWithPasswordMutation(email = SeedAnchors.Customers.Default.email, password = SeedAnchors.Customers.password)
        ).unwrap().getOrThrow().customerLoginWithPassword
    }

    private companion object {
        const val INVALID_CREDENTIALS = "ERR_INVALID_CREDENTIALS"
    }
}
