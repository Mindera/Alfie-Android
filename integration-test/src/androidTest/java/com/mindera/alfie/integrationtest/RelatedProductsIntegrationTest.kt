package com.mindera.alfie.integrationtest

import com.mindera.alfie.core.testseed.SeedAnchors
import com.mindera.alfie.graphql.bff.GetRelatedProductsQuery
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * `relatedProducts` against the Mock BFF.
 *
 * The Mock BFF returns [SeedAnchors.relatedProductSlugs], in order, for every handle, cut to `limit`
 * (Alfie-BFF `docs/mock-platform.md`). The entries are `ProductListEntryFragment`s, so the PDP
 * builds its cards from this one round-trip.
 */
internal class RelatedProductsIntegrationTest : BffIntegrationTest() {

    @Test
    fun relatedProducts_happyPath_returnsSeededSetInOrderWithCardFields() = withBff { client ->
        val entries = client.executeOrFail(
            GetRelatedProductsQuery(handle = SeedAnchors.Products.default, limit = PDP_LIMIT)
        ).relatedProducts.map { it.productListEntryFragment }

        assertEquals(
            SeedAnchors.relatedProductSlugs.take(PDP_LIMIT),
            entries.map { it.slug },
            "Expected the seeded related set, in order, cut to $PDP_LIMIT"
        )
        // What a vertical product card renders: image, name and price, all from this one response.
        entries.forEach { entry ->
            assertTrue(entry.id.isNotBlank(), "Product id should not be blank")
            assertTrue(entry.name.isNotBlank(), "Product name should not be blank for '${entry.slug}'")
            val imageUrl = entry.primaryImage?.imageFragment?.url
            assertTrue(!imageUrl.isNullOrBlank(), "Expected a primary image for '${entry.slug}'")
            val price = entry.priceRange.minVariantPrice.moneyFragment
            assertTrue(price.amount > 0, "Expected a positive price for '${entry.slug}', got ${price.amount}")
        }
    }

    @Test
    fun relatedProducts_limit_cutsTheList() = withBff { client ->
        val entries = client.executeOrFail(
            GetRelatedProductsQuery(handle = SeedAnchors.Products.default, limit = 2)
        ).relatedProducts

        assertEquals(
            SeedAnchors.relatedProductSlugs.take(2),
            entries.map { it.productListEntryFragment.slug }
        )
    }

    private companion object {
        /** The PDP grid's size (three rows of two). */
        const val PDP_LIMIT = 6
    }
}
