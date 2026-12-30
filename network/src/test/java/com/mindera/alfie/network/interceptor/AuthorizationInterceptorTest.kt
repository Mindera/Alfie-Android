package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.api.http.HttpMethod
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.mindera.alfie.core.environment.model.BffApiKey
import io.mockk.coEvery
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals

// The key and the token source are constructor values, not dependencies, so the subject is built here
// rather than with @InjectMockKs like the other interceptor tests.
@ExtendWith(MockKExtension::class)
internal class AuthorizationInterceptorTest {

    @MockK
    lateinit var chain: HttpInterceptorChain

    // Null while signed out.
    private var customerToken: String? = null

    private val subject = AuthorizationInterceptor(apiKey = BffApiKey(API_KEY), customerToken = { customerToken }, signInExpiry = {})

    private val sent = slot<HttpRequest>()

    @BeforeEach
    fun setUp() {
        coEvery { chain.proceed(capture(sent)) } returns HttpResponse.Builder(statusCode = 200).build()
    }

    @Test
    fun `WHEN signed out THEN the request carries the API key as a Bearer Authorization header`() = runTest {
        subject.intercept(request(), chain)

        assertEquals(listOf("Bearer $API_KEY"), sent.captured.headerValues(AUTHORIZATION))
    }

    @Test
    fun `WHEN an API key is configured THEN the request keeps its other headers`() = runTest {
        subject.intercept(request(headers = mapOf("X-APOLLO-OPERATION-NAME" to "ProductList")), chain)

        assertEquals(listOf("ProductList"), sent.captured.headerValues("X-APOLLO-OPERATION-NAME"))
    }

    @Test
    fun `WHEN signed in THEN the request carries the customer token instead of the API key`() = runTest {
        customerToken = CUSTOMER_TOKEN

        subject.intercept(request(), chain)

        assertEquals(listOf("Bearer $CUSTOMER_TOKEN"), sent.captured.headerValues(AUTHORIZATION))
    }

    @Test
    fun `WHEN signed in with no API key configured THEN the request still carries the customer token`() = runTest {
        AuthorizationInterceptor(apiKey = BffApiKey.None, customerToken = { CUSTOMER_TOKEN }, signInExpiry = {}).intercept(request(), chain)

        assertEquals(listOf("Bearer $CUSTOMER_TOKEN"), sent.captured.headerValues(AUTHORIZATION))
    }

    @Test
    fun `WHEN the Shopper signs out THEN the next request carries the API key again`() = runTest {
        customerToken = CUSTOMER_TOKEN
        subject.intercept(request(), chain)

        customerToken = null
        subject.intercept(request(), chain)

        assertEquals(listOf("Bearer $API_KEY"), sent.captured.headerValues(AUTHORIZATION))
    }

    @Test
    fun `WHEN the request already has an Authorization header THEN it is kept`() = runTest {
        customerToken = CUSTOMER_TOKEN

        subject.intercept(request(headers = mapOf("authorization" to "Bearer caller-credential")), chain)

        assertEquals(listOf("Bearer caller-credential"), sent.captured.headerValues(AUTHORIZATION))
    }

    // A build with no key configured still reaches a BFF started with AUTH_DISABLED=true.
    @Test
    fun `WHEN signed out with no API key configured THEN the request carries no Authorization header`() = runTest {
        AuthorizationInterceptor(apiKey = BffApiKey.None, customerToken = { null }, signInExpiry = {}).intercept(request(), chain)

        assertEquals(emptyList(), sent.captured.headerValues(AUTHORIZATION))
    }

    private fun request(headers: Map<String, String> = emptyMap()) =
        HttpRequest.Builder(method = HttpMethod.Post, url = "http://10.0.2.2:4000/graphql")
            .apply { headers.forEach { (name, value) -> addHeader(name, value) } }
            .build()

    private fun HttpRequest.headerValues(name: String) =
        headers.filter { it.name.equals(name, ignoreCase = true) }.map { it.value }

    private companion object {
        const val API_KEY = "8f3e1c2a-test-key"
        const val CUSTOMER_TOKEN = "customer-token"
        const val AUTHORIZATION = "Authorization"
    }
}
