package com.mindera.alfie.feature.account

import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.feature.account.destinations.AccountScreenDestination
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class AccountDeeplinksTest {

    private val deeplinkHandler = DeeplinkHandler(setOf(AccountDeeplinks()))

    @Test
    fun `resolve - WHEN the link is account THEN it opens Account`() = runTest {
        assertOpensAccount(deeplinkHandler.resolve("https://www.alfie.com/account"))
    }

    @Test
    fun `resolve - WHEN the account link has a trailing slash THEN it opens Account`() = runTest {
        assertOpensAccount(deeplinkHandler.resolve("https://www.alfie.com/account/"))
    }

    private fun assertOpensAccount(result: DeeplinkResult) {
        assertTrue("expected NavigateTo, got $result", result is DeeplinkResult.NavigateTo)
        assertEquals(AccountScreenDestination, (result as DeeplinkResult.NavigateTo).direction)
    }
}
