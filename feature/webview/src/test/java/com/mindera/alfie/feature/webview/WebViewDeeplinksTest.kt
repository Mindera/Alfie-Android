package com.mindera.alfie.feature.webview

import com.mindera.alfie.core.commons.string.StringResource
import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.core.environment.EnvironmentManager
import com.mindera.alfie.core.environment.model.BffApiKey
import com.mindera.alfie.core.environment.model.Environment
import com.mindera.alfie.core.navigation.arguments.webview.webViewNavArgs
import com.mindera.alfie.feature.webview.destinations.WebViewScreenDestination
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class WebViewDeeplinksTest {

    // A web URL unlike the link's host, so the test proves the page comes from the current environment.
    private val environmentManager = mockk<EnvironmentManager> {
        coEvery { current() } returns Environment.Prod(graphQLUrl = "", webUrl = "https://web.example", apiKey = BffApiKey.None)
    }

    private val deeplinkHandler = DeeplinkHandler(setOf(WebViewDeeplinks(environmentManager)))

    @Test
    fun `resolve - WHEN the link is return-options THEN it opens the environment's return options page`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/return-options")

        assertOpensWebView(
            result,
            url = "https://web.example/return-options",
            title = StringResource.fromId(R.string.delivery_and_returns_title)
        )
    }

    @Test
    fun `resolve - WHEN the link is payment-options THEN it opens the environment's payment options page`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/payment-options")

        assertOpensWebView(
            result,
            url = "https://web.example/payment-options",
            title = StringResource.fromId(R.string.payment_options_title)
        )
    }

    private fun assertOpensWebView(result: DeeplinkResult, url: String, title: StringResource) {
        assertTrue("expected NavigateTo, got $result", result is DeeplinkResult.NavigateTo)
        assertEquals(
            WebViewScreenDestination(webViewNavArgs(url = url, title = title)),
            (result as DeeplinkResult.NavigateTo).direction
        )
    }
}
