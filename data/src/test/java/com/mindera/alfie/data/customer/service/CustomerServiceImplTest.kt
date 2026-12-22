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

/** The calls that carry a token of their own, through the app's HTTP setup with the session signed out. */
internal class CustomerServiceImplTest {

    private val engine = RecordingEngine()

    // Signed out: without a token of its own, a call would send the API key.
    private val client = ApolloClient.Builder()
        .serverUrl("http://10.0.2.2:4000/graphql")
        .httpEngine(engine)
        .bffHttp(apiKey = BffApiKey(API_KEY), customerToken = { null }, log = {})
        .build()

    private val subject = CustomerServiceImpl(client)

    @AfterEach
    fun tearDown() = client.close()

    @Test
    fun `logout - sends the token it is given, not the API key`() = runTest {
        engine.body = """{"data":{"customerLogout":true}}"""

        subject.logout(TOKEN)

        assertEquals(listOf<String?>("Bearer $TOKEN"), engine.authorizations)
    }

    @Test
    fun `getMe - sends the token it is given, not the API key`() = runTest {
        engine.body = """{"data":{"me":{"email":"customer@mock.invalid","firstName":"Casey"}}}"""

        subject.getMe(TOKEN)

        assertEquals(listOf<String?>("Bearer $TOKEN"), engine.authorizations)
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
    }
}
