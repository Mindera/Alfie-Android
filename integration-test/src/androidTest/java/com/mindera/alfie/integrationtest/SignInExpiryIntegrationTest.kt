package com.mindera.alfie.integrationtest

import com.apollographql.apollo.api.Optional
import com.mindera.alfie.core.testseed.SeedAnchors
import com.mindera.alfie.graphql.bff.CartQuery
import com.mindera.alfie.graphql.bff.CreateCartMutation
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CartLineInput
import com.mindera.alfie.network.exception.GraphNetworkException
import com.mindera.alfie.network.extension.unwrap
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Sign-in expiry against the **Mock BFF**: the spec's journeys 5 and 6, at the BFF client. The session's
 * side (signed out, Bag emptied, the message) is `CustomerSessionRepositoryImplTest`'s and
 * `SignInExpiryViewModelTest`'s.
 */
internal class SignInExpiryIntegrationTest : BffIntegrationTest() {

    private val reported = mutableListOf<String>()

    // The fault is one switch for the whole BFF: never leave it on for the next test.
    @AfterEach
    fun switchTheFaultOff() {
        runCatching { mockControl("DELETE", CART_READ_FAULT) }
    }

    // Journey 5. Not literal, as on iOS: the session stores the token only once `me` answers, so a refused
    // `me` during sign-in fails the sign-in instead. The expired Customer's token is sent here as the
    // session's, which is how a stored session meets the BFF's ERR_SESSION_EXPIRED.
    @Test
    fun theExpiredCustomersToken_isRefused_andReportedAsSignInExpiry() {
        assumeCustomersCanSignIn()
        val token = signIn(SeedAnchors.Customers.Expired.email).token

        val failure = withBff(customerToken = token, signInExpiry = { reported += it }) { client ->
            client.query(MeQuery()).unwrap().exceptionOrNull()
        }

        assertEquals(listOf(token), reported)
        assertTrue(failure is GraphNetworkException.UnauthorizedException, "Expected a 401, got $failure")
        assertEquals(SESSION_EXPIRED, (failure as GraphNetworkException).extensionCode)
    }

    // Journey 6.
    @Test
    fun aCartReadFault_whileSignedIn_keepsTheCustomerSignedIn() {
        assumeCustomersCanSignIn()
        val token = signIn(SeedAnchors.Customers.Default.email).token

        val failure = withBff(customerToken = token, signInExpiry = { reported += it }) { client ->
            val line = CartLineInput(variantId = SeedAnchors.Barcode.variantId, quantity = Optional.present(1))
            val cartId = client.mutation(CreateCartMutation(lines = listOf(line))).unwrap().getOrThrow().createCart.cartFragment.id

            mockControl("PUT", CART_READ_FAULT)
            client.query(CartQuery(cartId = cartId)).unwrap().exceptionOrNull()
        }
        mockControl("DELETE", CART_READ_FAULT)
        val me = withBff(customerToken = token) { client -> client.query(MeQuery()).unwrap().getOrThrow().me }

        assertTrue(failure is GraphNetworkException, "Expected the Bag read to fail, got $failure")
        assertEquals(SERVER_ERROR, (failure as GraphNetworkException).extensionStatus)
        assertEquals(emptyList<String>(), reported)
        // Still signed in on the BFF too.
        assertEquals(SeedAnchors.Customers.Default.email, me.email)
    }

    private fun signIn(email: String) = withBff { client ->
        client.mutation(CustomerLoginWithPasswordMutation(email = email, password = SeedAnchors.Customers.password))
            .unwrap().getOrThrow().customerLoginWithPassword
    }

    private companion object {
        const val CART_READ_FAULT = "/mock/faults/cart-read"
        const val SESSION_EXPIRED = "ERR_SESSION_EXPIRED"
        const val SERVER_ERROR = 500
    }
}
