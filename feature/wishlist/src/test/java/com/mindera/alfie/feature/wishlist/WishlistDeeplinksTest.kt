package com.mindera.alfie.feature.wishlist

import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.core.navigation.arguments.wishlist.wishlistNavArgs
import com.mindera.alfie.feature.wishlist.destinations.WishlistScreenDestination
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class WishlistDeeplinksTest {

    private val deeplinkHandler = DeeplinkHandler(setOf(WishlistDeeplinks()))

    @Test
    fun `resolve - WHEN the link is wishlist THEN it opens the Wishlist pushed, not from the top bar`() = runTest {
        assertOpensWishlist(deeplinkHandler.resolve("https://www.alfie.com/wishlist"))
    }

    @Test
    fun `resolve - WHEN the wishlist link has a trailing slash THEN it opens the Wishlist`() = runTest {
        assertOpensWishlist(deeplinkHandler.resolve("https://www.alfie.com/wishlist/"))
    }

    private fun assertOpensWishlist(result: DeeplinkResult) {
        assertTrue("expected NavigateTo, got $result", result is DeeplinkResult.NavigateTo)
        assertEquals(
            WishlistScreenDestination(wishlistNavArgs(launchFromTop = false)),
            (result as DeeplinkResult.NavigateTo).direction
        )
    }
}
