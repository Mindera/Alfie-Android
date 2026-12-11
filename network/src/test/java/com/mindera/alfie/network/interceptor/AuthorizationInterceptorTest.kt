package com.mindera.alfie.network.interceptor

import com.apollographql.apollo.api.http.HttpMethod
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptorChain
import io.mockk.coEvery
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals

@ExtendWith(MockKExtension::class)
internal class AuthorizationInterceptorTest {

    @MockK
    lateinit var chain: HttpInterceptorChain

    private val sent = slot<HttpRequest>()

    @BeforeEach
    fun setUp() {
        coEvery { chain.proceed(capture(sent)) } returns HttpResponse.Builder(statusCode = 200).build()
    }

    @Test
    fun `WHEN an API key is configured THEN the request carries it as a Bearer Authorization header`() = runTest {
        AuthorizationInterceptor(apiKey = "8f3e1c2a-test-key").intercept(request(), chain)

        assertEquals(listOf("Bearer 8f3e1c2a-test-key"), sent.captured.headerValues("Authorization"))
    }

    @Test
    fun `WHEN an API key is configured THEN the request keeps its other headers`() = runTest {
        AuthorizationInterceptor(apiKey = "8f3e1c2a-test-key").intercept(
            request(headers = mapOf("X-APOLLO-OPERATION-NAME" to "ProductList")),
            chain
        )

        assertEquals(listOf("ProductList"), sent.captured.headerValues("X-APOLLO-OPERATION-NAME"))
    }

    // A build with no key configured still reaches a BFF started with AUTH_DISABLED=true.
    @Test
    fun `WHEN no API key is configured THEN the request carries no Authorization header`() = runTest {
        AuthorizationInterceptor(apiKey = "").intercept(request(), chain)

        assertEquals(emptyList(), sent.captured.headerValues("Authorization"))
    }

    private fun request(headers: Map<String, String> = emptyMap()) =
        HttpRequest.Builder(method = HttpMethod.Post, url = "http://10.0.2.2:4000/graphql")
            .apply { headers.forEach { (name, value) -> addHeader(name, value) } }
            .build()

    private fun HttpRequest.headerValues(name: String) =
        headers.filter { it.name.equals(name, ignoreCase = true) }.map { it.value }
}
