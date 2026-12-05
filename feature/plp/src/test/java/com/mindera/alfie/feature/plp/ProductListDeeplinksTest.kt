package com.mindera.alfie.feature.plp

import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.core.navigation.arguments.productlist.ProductListType
import com.mindera.alfie.core.navigation.arguments.productlist.productListNavArgs
import com.mindera.alfie.feature.plp.destinations.ProductListScreenDestination
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class ProductListDeeplinksTest {

    private val deeplinkHandler = DeeplinkHandler(setOf(ProductListDeeplinks()))

    @Test
    fun `resolve - WHEN the link is a brand THEN it opens that brand's PLP`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/brand/boss")

        assertOpensProductList(result, ProductListType.Brand.Slug("boss"))
    }

    @Test
    fun `resolve - WHEN the brand link has a category THEN it opens the brand's PLP without the category`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/brand/boss/men")

        assertOpensProductList(result, ProductListType.Brand.Slug("boss"))
    }

    @Test
    fun `resolve - WHEN the link uses the plural brands path THEN it opens that brand's PLP`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/brands/boss")

        assertOpensProductList(result, ProductListType.Brand.Slug("boss"))
    }

    @Test
    fun `resolve - WHEN the plural brands link has a category THEN it opens the brand's PLP without the category`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/brands/boss/men")

        assertOpensProductList(result, ProductListType.Brand.Slug("boss"))
    }

    @Test
    fun `resolve - WHEN the link is a top-level category THEN it opens that category's PLP`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/designer")

        assertOpensProductList(result, ProductListType.Category.Slug("designer"))
    }

    @Test
    fun `resolve - WHEN the category link has 1 sub-category THEN it opens the sub-category's PLP`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/designer/women")

        assertOpensProductList(result, ProductListType.Category.Slug("women"))
    }

    @Test
    fun `resolve - WHEN the category link has 2 sub-categories THEN it opens the deepest one's PLP`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/designer/women/clothing")

        assertOpensProductList(result, ProductListType.Category.Slug("clothing"))
    }

    @Test
    fun `resolve - WHEN the category link has 3 sub-categories THEN it opens the deepest one's PLP`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/designer/women/clothing/dresses")

        assertOpensProductList(result, ProductListType.Category.Slug("dresses"))
    }

    @Test
    fun `resolve - WHEN the category link has 4 sub-categories THEN it opens the deepest one's PLP`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/designer/women/clothing/dresses/maxi-dresses")

        assertOpensProductList(result, ProductListType.Category.Slug("maxi-dresses"))
    }

    @Test
    fun `resolve - WHEN the search link has a query THEN it opens the search PLP for that query`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/search?q=something")

        assertOpensProductList(result, ProductListType.Search("something"))
    }

    @Test
    fun `resolve - WHEN the search query is blank THEN it shows the empty-query error`() = runTest {
        val result = deeplinkHandler.resolve("https://www.alfie.com/search?q=%20")

        assertEquals(DeeplinkResult.ShowError(messageRes = R.string.plp_search_empty_query_error), result)
    }

    private fun assertOpensProductList(result: DeeplinkResult, expected: ProductListType) {
        assertTrue("expected NavigateTo, got $result", result is DeeplinkResult.NavigateTo)
        assertEquals(
            ProductListScreenDestination(productListNavArgs(type = expected)),
            (result as DeeplinkResult.NavigateTo).direction
        )
    }
}
