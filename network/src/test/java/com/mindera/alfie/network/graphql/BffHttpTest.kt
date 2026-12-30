package com.mindera.alfie.network.graphql

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpEngine
import com.mindera.alfie.core.environment.model.BffApiKey
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.network.exception.GraphNetworkException
import com.mindera.alfie.network.extension.unwrap
import com.mindera.alfie.network.interceptor.sensitive
import com.mindera.alfie.network.interceptor.withCustomerToken
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The BFF client's HTTP setup end to end, up to the network: what is logged, which credential is sent, and
 * which refusals are reported as Sign-in expiry.
 */
internal class BffHttpTest {

    private val logs = mutableListOf<String>()
    private val engine = RecordingEngine()

    // Null while signed out.
    private var sessionToken: String? = null

    // The tokens reported as Sign-in expiry.
    private val expired = mutableListOf<String>()

    private val client = ApolloClient.Builder()
        .serverUrl("http://10.0.2.2:4000/graphql")
        .httpEngine(engine)
        .bffHttp(
            apiKey = BffApiKey(API_KEY),
            customerToken = { sessionToken },
            signInExpiry = { expired += it },
            log = { logs += it }
        )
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

    // The BFF answers its session codes with 401 two ways: its auth middleware in plain JSON, which Apollo
    // rejects unparsed, and a resolver as a GraphQL response, which Apollo parses.
    @Test
    fun `a 401 with a session-ended code, on a call sent with the session's token, reports that token once`() = runTest {
        sessionToken = CUSTOMER_TOKEN
        for (code in listOf("UNAUTHENTICATED", "ERR_UNAUTHENTICATED", "ERR_SESSION_EXPIRED")) {
            for (contentType in listOf(PLAIN_JSON, GRAPHQL_RESPONSE)) {
                val case = "$code in $contentType"
                expired.clear()
                engine.requests.clear()
                engine.respond(status = 401, body = errorBody(code), contentType = contentType)

                val failure = client.query(MeQuery()).unwrap().exceptionOrNull()

                assertEquals(listOf(CUSTOMER_TOKEN), expired, case)
                // Not replayed, and the caller still reads the code.
                assertEquals(1, engine.requests.size, case)
                assertEquals(code, assertIs<GraphNetworkException.UnauthorizedException>(failure, case).extensionCode, case)
            }
        }
    }

    @Test
    fun `a 401 with a session-ended code, on a call made withCustomerToken, reports that call's token`() = runTest {
        sessionToken = "session-token"
        engine.respond(status = 401, body = errorBody("ERR_SESSION_EXPIRED"))

        client.query(MeQuery()).withCustomerToken(CUSTOMER_TOKEN).execute()

        assertEquals(listOf(CUSTOMER_TOKEN), expired)
    }

    @Test
    fun `a 401 on a call sent with the API key is not Sign-in expiry`() = runTest {
        engine.respond(status = 401, body = errorBody("UNAUTHENTICATED"))

        client.query(MeQuery()).execute()

        assertEquals(emptyList(), expired)
    }

    @Test
    fun `a 401 without a session-ended code is not Sign-in expiry`() = runTest {
        sessionToken = CUSTOMER_TOKEN
        engine.respond(status = 401, body = errorBody("ERR_FORBIDDEN"))

        client.query(MeQuery()).execute()
        engine.respond(status = 401, body = "Unauthorized", contentType = "text/plain")
        client.query(MeQuery()).execute()

        assertEquals(emptyList(), expired)
    }

    @Test
    fun `a session-ended code without a 401 is not Sign-in expiry`() = runTest {
        sessionToken = CUSTOMER_TOKEN
        engine.respond(status = 200, body = errorBody("ERR_SESSION_EXPIRED"), contentType = GRAPHQL_RESPONSE)

        client.query(MeQuery()).execute()

        assertEquals(emptyList(), expired)
    }

    @Test
    fun `a 500 keeps the Shopper signed in`() = runTest {
        sessionToken = CUSTOMER_TOKEN
        engine.respond(status = 500, body = errorBody("ERR_INTERNAL_SERVER"))

        val failure = client.query(MeQuery()).unwrap().exceptionOrNull()

        assertEquals(emptyList(), expired)
        assertIs<GraphNetworkException.ServerException>(failure)
    }

    @Test
    fun `a timeout or a network error keeps the Shopper signed in`() = runTest {
        sessionToken = CUSTOMER_TOKEN

        for (failure in listOf(SocketTimeoutException("timeout"), IOException("offline"))) {
            engine.failure = failure
            client.query(MeQuery()).execute()
        }

        assertEquals(emptyList(), expired)
    }

    private fun errorBody(code: String) =
        """{"errors":[{"message":"Refused","extensions":{"code":"$code","status":401}}],"data":null}"""

    private class Sent(val body: String, val authorization: String?)

    private class RecordingEngine : HttpEngine {
        val requests = mutableListOf<Sent>()
        var body = """{"data":{"me":{"email":"$EMAIL","firstName":"Casey"}}}"""
        private var status = 200
        private var contentType = PLAIN_JSON
        var failure: Throwable? = null

        fun respond(status: Int, body: String, contentType: String = PLAIN_JSON) {
            this.status = status
            this.body = body
            this.contentType = contentType
        }

        override suspend fun execute(request: HttpRequest): HttpResponse {
            val sentBody = Buffer().also { request.body?.writeTo(it) }.readUtf8()
            requests += Sent(
                body = sentBody,
                authorization = request.headers.firstOrNull { it.name.equals("Authorization", ignoreCase = true) }?.value
            )
            failure?.let { throw it }
            return HttpResponse.Builder(statusCode = status)
                .addHeader("Content-Type", contentType)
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
        const val PLAIN_JSON = "application/json"
        const val GRAPHQL_RESPONSE = "application/graphql-response+json"
    }
}
