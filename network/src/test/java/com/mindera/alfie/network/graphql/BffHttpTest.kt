package com.mindera.alfie.network.graphql

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpEngine
import com.mindera.alfie.core.environment.model.BffApiKey
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.network.interceptor.sensitive
import com.mindera.alfie.network.interceptor.withCustomerToken
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The BFF client's HTTP setup end to end, up to the network: what is logged and which credential is sent. */
internal class BffHttpTest {

    private val logs = mutableListOf<String>()
    private val engine = RecordingEngine()

    // Null while signed out.
    private var sessionToken: String? = null

    private val client = ApolloClient.Builder()
        .serverUrl("http://10.0.2.2:4000/graphql")
        .httpEngine(engine)
        .bffHttp(apiKey = BffApiKey(API_KEY), customerToken = { sessionToken }, log = { logs += it })
        .build()

    @AfterEach
    fun tearDown() = client.close()

    @Test
    fun `a call marked sensitive is never logged`() = runTest {
        engine.body = """{"data":{"customerLoginWithPassword":{"token":"$CUSTOMER_TOKEN","expiresAt":"2026-12-31T00:00:00Z"}}}"""

        client.mutation(CustomerLoginWithPasswordMutation(email = EMAIL, password = PASSWORD)).sensitive().execute()

        assertEquals(emptyList(), logs)
        assertTrue(engine.requests.single().body.contains(PASSWORD), "The password should still reach the BFF")
    }

    @Test
    fun `a call not marked sensitive is logged, without its credential`() = runTest {
        sessionToken = CUSTOMER_TOKEN

        client.query(MeQuery()).execute()

        assertTrue(logs.isNotEmpty(), "Expected the call to be logged")
        assertFalse(logs.any { it.contains(CUSTOMER_TOKEN) }, "Logs should never show the token: $logs")
        assertEquals("Bearer $CUSTOMER_TOKEN", engine.requests.single().authorization)
    }

    @Test
    fun `a call made withCustomerToken sends that token, after logging`() = runTest {
        client.query(MeQuery()).withCustomerToken(CUSTOMER_TOKEN).execute()

        assertEquals("Bearer $CUSTOMER_TOKEN", engine.requests.single().authorization)
        assertFalse(logs.any { it.contains(CUSTOMER_TOKEN) }, "Logs should never show the token: $logs")
    }

    @Test
    fun `a call made withCustomerToken sends that token, not the session's`() = runTest {
        sessionToken = "session-token"

        client.query(MeQuery()).withCustomerToken(CUSTOMER_TOKEN).execute()

        assertEquals("Bearer $CUSTOMER_TOKEN", engine.requests.single().authorization)
    }

    @Test
    fun `signed out, a call sends the API key`() = runTest {
        client.query(MeQuery()).execute()

        assertEquals("Bearer $API_KEY", engine.requests.single().authorization)
    }

    private class Sent(val body: String, val authorization: String?)

    private class RecordingEngine : HttpEngine {
        val requests = mutableListOf<Sent>()
        var body = """{"data":{"me":{"email":"$EMAIL","firstName":"Casey"}}}"""

        override suspend fun execute(request: HttpRequest): HttpResponse {
            val sentBody = Buffer().also { request.body?.writeTo(it) }.readUtf8()
            requests += Sent(
                body = sentBody,
                authorization = request.headers.firstOrNull { it.name.equals("Authorization", ignoreCase = true) }?.value
            )
            return HttpResponse.Builder(statusCode = 200)
                .addHeader("Content-Type", "application/json")
                .body(Buffer().writeUtf8(body))
                .build()
        }

        override fun close() = Unit
    }

    private companion object {
        const val API_KEY = "8f3e1c2a-test-key"
        const val CUSTOMER_TOKEN = "customer-token"
        const val EMAIL = "customer@mock.invalid"
        const val PASSWORD = "mock-password"
    }
}
