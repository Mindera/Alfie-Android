package com.mindera.alfie.network.interceptor

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The OkHttp side, where Chucker runs: a sensitive call skips it, and the mark never leaves the device. */
internal class SensitiveCallsTest {

    private val chuckerSaw = mutableListOf<Request>()
    private val chucker = Interceptor { chain -> chuckerSaw += chain.request(); chain.proceed(chain.request()) }

    private var sent: Request? = null

    // Answers instead of the network, so the test sees what would be sent.
    private val network = Interceptor { chain ->
        sent = chain.request()
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("{}".toResponseBody())
            .build()
    }

    // As ApolloModule builds it.
    private val client = OkHttpClient.Builder()
        .addInterceptor(chucker.skippingSensitiveCalls())
        .addInterceptor(StripSensitiveMark)
        .addInterceptor(network)
        .build()

    @Test
    fun `a sensitive call skips the debug interceptors`() {
        execute(request(sensitive = true))

        assertEquals(emptyList(), chuckerSaw)
    }

    @Test
    fun `any other call goes through the debug interceptors`() {
        execute(request(sensitive = false))

        assertEquals(1, chuckerSaw.size)
    }

    @Test
    fun `the sensitive mark is removed before the request is sent`() {
        execute(request(sensitive = true))

        assertNull(sent?.header(SENSITIVE_HEADER))
    }

    private fun execute(request: Request) = client.newCall(request).execute().close()

    private fun request(sensitive: Boolean) = Request.Builder()
        .url("http://10.0.2.2:4000/graphql")
        .apply { if (sensitive) header(SENSITIVE_HEADER, "true") }
        .build()
}
