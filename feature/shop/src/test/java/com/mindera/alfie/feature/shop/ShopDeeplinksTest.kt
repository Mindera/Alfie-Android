package com.mindera.alfie.feature.shop

import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.core.navigation.arguments.shop.ShopTab
import com.mindera.alfie.core.navigation.arguments.shop.shopNavArgs
import com.mindera.alfie.feature.shop.destinations.ShopScreenDestination
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class ShopDeeplinksTest {

    private val deeplinkHandler = DeeplinkHandler(setOf(ShopDeeplinks()))

    // /shop returns to the tab as the user left it; /brand(s) and /services force their own sub-tab.
    private val opensShop = opensShopTab(ShopTab.Categories, restoreState = true)
    private val opensBrands = opensShopTab(ShopTab.Brands, restoreState = false)
    private val opensServices = opensShopTab(ShopTab.Services, restoreState = false)

    @Test
    fun `resolve - WHEN the link is shop THEN it opens Shop on Categories`() = runTest {
        assertEquals(opensShop, deeplinkHandler.resolve("https://www.alfie.com/shop"))
    }

    @Test
    fun `resolve - WHEN the shop link has a trailing slash THEN it opens Shop on Categories`() = runTest {
        assertEquals(opensShop, deeplinkHandler.resolve("https://www.alfie.com/shop/"))
    }

    @Test
    fun `resolve - WHEN the link is brand THEN it opens Shop on Brands`() = runTest {
        assertEquals(opensBrands, deeplinkHandler.resolve("https://www.alfie.com/brand"))
    }

    @Test
    fun `resolve - WHEN the brand link has a trailing slash THEN it opens Shop on Brands`() = runTest {
        assertEquals(opensBrands, deeplinkHandler.resolve("https://www.alfie.com/brand/"))
    }

    @Test
    fun `resolve - WHEN the link is brands THEN it opens Shop on Brands`() = runTest {
        assertEquals(opensBrands, deeplinkHandler.resolve("https://www.alfie.com/brands"))
    }

    @Test
    fun `resolve - WHEN the link is services THEN it opens Shop on Services`() = runTest {
        assertEquals(opensServices, deeplinkHandler.resolve("https://www.alfie.com/services"))
    }

    @Test
    fun `resolve - WHEN the link is services store-services THEN it opens Shop on Services`() = runTest {
        assertEquals(opensServices, deeplinkHandler.resolve("https://www.alfie.com/services/store-services"))
    }

    @Test
    fun `resolve - WHEN the link is store-services THEN it opens Shop on Services`() = runTest {
        assertEquals(opensServices, deeplinkHandler.resolve("https://www.alfie.com/store-services"))
    }

    private fun opensShopTab(tab: ShopTab, restoreState: Boolean) = DeeplinkResult.NavigateClearingStack(
        direction = ShopScreenDestination(shopNavArgs(tab)),
        saveState = true,
        restoreState = restoreState,
        launchSingleTop = true
    )
}
