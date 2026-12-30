package com.mindera.alfie.integrationtest

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Query
import com.mindera.alfie.core.environment.model.BffApiKey
import com.mindera.alfie.network.graphql.bffHttp
import com.mindera.alfie.network.interceptor.SignInExpiryListener
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import java.util.concurrent.TimeUnit

/**
 * Base for integration tests that hit a **locally-running Mock BFF** with a real [ApolloClient].
 * Tests pin only to its seed anchors (`SeedAnchors` in `:core:test-seed`), never to Live catalogue values.
 *
 * These are instrumented tests ([connectedDebugAndroidTest]); from an emulator the host's
 * `localhost` is reached via [BFF_URL] (`10.0.2.2`). This module's own androidTest manifest
 * (`src/androidTest/AndroidManifest.xml`) grants `INTERNET` and references
 * `src/androidTest/res/xml/network_security_config.xml`, which permits cleartext to `10.0.2.2`
 * for the test APK — the app's network-security config is not packaged into a standalone library
 * test APK.
 *
 * Every request sends [BuildConfig.BFF_API_KEY], the Dev environment's BFF API key, as the app does
 * (`scripts/run-bff-tests.sh` starts the Mock BFF with that key). With no key configured, none is sent,
 * which only a BFF started with `AUTH_DISABLED=true` accepts.
 *
 * Each test is gated on BFF reachability ([assumeBffReachable]); when no BFF is up the test is
 * **skipped, not failed**, so the suite stays green on devices/CI without a backend. See the
 * README "Integration tests" section for how to start the BFF.
 */
internal abstract class BffIntegrationTest {

    @BeforeEach
    fun assumeBffReachable() {
        assumeTrue(
            isBffReachable(),
            "BFF not reachable at $BFF_URL — skipping. Start the BFF locally (see README)."
        )
    }

    /**
     * Builds a real client, runs [block] in a blocking coroutine, and always closes the client. The client
     * has the app's HTTP setup ([bffHttp]), so its credentials come from the app's own interceptor: it
     * sends [customerToken], the session's token, when given, else the API key, and reports a refused
     * customer token to [signInExpiry].
     */
    protected fun <T> withBff(
        customerToken: String? = null,
        signInExpiry: SignInExpiryListener = SignInExpiryListener {},
        block: suspend (ApolloClient) -> T
    ): T {
        val client = ApolloClient.Builder()
            .serverUrl(BFF_URL)
            .bffHttp(
                apiKey = BffApiKey(BuildConfig.BFF_API_KEY),
                customerToken = { customerToken },
                signInExpiry = signInExpiry
            )
            .build()
        return try {
            runBlocking { block(client) }
        } finally {
            client.close()
        }
    }

    /** Executes [query] and returns its data, throwing if the response has errors or null data. */
    protected suspend fun <D : Query.Data> ApolloClient.executeOrFail(query: Query<D>): D =
        query(query).execute().dataAssertNoErrors

    private fun isBffReachable(): Boolean = runCatching {
        val client = OkHttpClient.Builder()
            .callTimeout(READINESS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val body = """{"query":"{ __typename }"}""".toRequestBody(JSON_MEDIA_TYPE.toMediaType())
        val request = Request.Builder()
            .url(BFF_URL)
            .apply { authorization()?.let { header(AUTHORIZATION_HEADER, it) } }
            .post(body)
            .build()
        client.newCall(request)
            .execute()
            // A 401 is a BFF that is up but refuses the key: the tests run and fail on it, not skip.
            .use { it.isSuccessful || it.code == HTTP_UNAUTHORIZED }
    }.onFailure { android.util.Log.w("BffIntegration", "readiness check failed for $BFF_URL", it) }
        .getOrDefault(false)

    /**
     * Skips a test that needs a Customer to sign in: only a BFF started with an API key has a channel to
     * sign in through, so a BFF with auth off can't sign anyone in.
     */
    protected fun assumeCustomersCanSignIn() {
        assumeTrue(
            BuildConfig.BFF_API_KEY.isNotBlank(),
            "No BFF API key configured, so no Customer can sign in — skipping. See the README's integration tests."
        )
    }

    /** Sends a request to one of the Mock BFF's own routes, such as an Injected fault's switch. */
    protected fun mockControl(method: String, path: String) {
        val request = Request.Builder()
            .url(BFF_URL.removeSuffix("/graphql") + path)
            .apply { authorization()?.let { header(AUTHORIZATION_HEADER, it) } }
            .method(method, if (method == "GET") null else ByteArray(0).toRequestBody())
            .build()
        OkHttpClient().newCall(request).execute().use { response ->
            check(response.isSuccessful) { "$method $path answered ${response.code}" }
        }
    }

    private fun authorization(): String? = BuildConfig.BFF_API_KEY.takeIf { it.isNotBlank() }?.let { "Bearer $it" }

    companion object {
        /** Emulator → host alias for the local BFF (NestJS, port 4000, `/graphql`). */
        const val BFF_URL = "http://10.0.2.2:4000/graphql"

        private const val READINESS_TIMEOUT_SECONDS = 3L
        private const val JSON_MEDIA_TYPE = "application/json"
        private const val AUTHORIZATION_HEADER = "Authorization"
        private const val HTTP_UNAUTHORIZED = 401
    }
}
