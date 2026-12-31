package com.mindera.alfie.data.customer.service

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpEngine
import com.mindera.alfie.core.environment.model.BffApiKey
import com.mindera.alfie.network.graphql.bffHttp
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The calls that carry a password, a token or a Hosted sign-in's code, through the app's HTTP setup with the session signed out:
 * each sends its own token, and none reaches the log.
 */
internal class CustomerServiceImplTest {

    private val engine = RecordingEngine()
    private val log = mutableListOf<String>()

    // Signed out: without a token of its own, a call would send the API key.
    private val client = ApolloClient.Builder()
        .serverUrl("http://10.0.2.2:4000/graphql")
        .httpEngine(engine)
        .bffHttp(apiKey = BffApiKey(API_KEY), customerToken = { null }, signInExpiry = {}, log = { log += it })
        .build()

    private val subject = CustomerServiceImpl(client)

    @AfterEach
    fun tearDown() = client.close()

    @Test
    fun `logout - sends the token it is given, not the API key`() = runTest {
        engine.body = """{"data":{"customerLogout":true}}"""

        subject.logout(TOKEN)

        assertEquals(listOf<String?>("Bearer $TOKEN"), engine.authorizations)
        assertEquals(emptyList(), log)
    }

    @Test
    fun `getMe - sends the token it is given, not the API key`() = runTest {
        engine.body = """{"data":{"me":{"email":"customer@mock.invalid","firstName":"Casey"}}}"""

        subject.getMe(TOKEN)

        assertEquals(listOf<String?>("Bearer $TOKEN"), engine.authorizations)
        assertEquals(emptyList(), log)
    }

    @Test
    fun `loginWithPassword - nothing reaches the log`() = runTest {
        engine.body = """{"data":{"customerLoginWithPassword":{"token":"$TOKEN","expiresAt":"2027-01-01T00:00:00Z"}}}"""

        subject.loginWithPassword(email = "customer@mock.invalid", password = "hunter2")

        assertEquals(emptyList(), log)
    }

    @Test
    fun `loginStart - sends the API key, nothing reaches the log`() = runTest {
        engine.body = """{"data":{"customerLoginStart":{"url":"https://shopify.com/login","state":"$STATE"}}}"""

        val start = subject.loginStart().getOrThrow()

        assertEquals("https://shopify.com/login" to STATE, start.url to start.state)
        assertEquals(listOf<String?>("Bearer $API_KEY"), engine.authorizations)
        assertEquals(emptyList(), log)
    }

    @Test
    fun `loginComplete - sends the API key, nothing reaches the log`() = runTest {
        engine.body = """{"data":{"customerLoginComplete":{"token":"$TOKEN","expiresAt":"2027-01-01T00:00:00Z"}}}"""

        val login = subject.loginComplete(code = "one-time-code", state = STATE).getOrThrow()

        assertEquals(TOKEN, login.token)
        assertEquals(listOf<String?>("Bearer $API_KEY"), engine.authorizations)
        assertEquals(emptyList(), log)
    }

    // Control: the log the tests above check is wired, so an empty one means the call was skipped.
    @Test
    fun `getLoginMethod - is logged`() = runTest {
        engine.body = """{"data":{"customerLoginMethod":"PASSWORD"}}"""

        subject.getLoginMethod()

        assertTrue(log.isNotEmpty())
    }

    private class RecordingEngine : HttpEngine {
        val authorizations = mutableListOf<String?>()
        var body = ""

        override suspend fun execute(request: HttpRequest): HttpResponse {
            authorizations += request.headers.firstOrNull { it.name.equals("Authorization", ignoreCase = true) }?.value
            return HttpResponse.Builder(statusCode = 200)
                .addHeader("Content-Type", "application/json")
                .body(Buffer().writeUtf8(body))
                .build()
        }

        override fun close() = Unit
    }

    private companion object {
        const val API_KEY = "8f3e1c2a-test-key"
        const val TOKEN = "old-customer-token"
        const val STATE = "hosted-state"
    }
}
