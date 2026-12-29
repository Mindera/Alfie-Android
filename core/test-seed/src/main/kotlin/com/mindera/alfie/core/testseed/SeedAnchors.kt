// GENERATED — do not edit. Produced by scripts/generate_seed/generate_seed_anchors.py
// Source: src/mock/fixtures/seed-anchors.json in Mindera/Alfie-BFF @ 45fd881ba3a2fa7af80720f95b6bb0948554aead
// Regenerate when a test needs an anchor the BFF has added: see the README's "Seed anchors".
// Leaf names are exactly the BFF's, as listed in its `docs/mock-platform.md`; groups are PascalCase.

package com.mindera.alfie.core.testseed

/**
 * The Mock BFF's **seed anchors**: the only catalogue values a test may pin to.
 *
 * Mirrors `src/mock/fixtures/seed-anchors.json` in Alfie-BFF. What each anchor promises is in that
 * repo's `docs/mock-platform.md`. Anything else in the catalogue can change at any time.
 */
object SeedAnchors {

    const val menuHandle = "main-menu"
    val menuHandleAliases = listOf("product-category")

    object Collections {
        const val women = "women"
        const val men = "men"
        const val shirts = "shirts"
        const val dresses = "dresses"
        const val sale = "sale"
    }

    object BrandKeys {
        const val alfie = "alfie"
        const val northwind = "northwind"
        const val harbour = "harbour"
        const val ember = "ember"
    }

    object Products {
        const val default = "alfie-oxford-shirt"
        const val allAccordionMetafields = "alfie-oxford-shirt"
        const val outOfStock = "harbour-cashmere-crew-jumper"
        const val singleVariant = "ember-silk-square-scarf"
        const val onSale = "northwind-linen-wrap-dress"
        const val longName = "alfie-relaxed-organic-cotton-twill-utility-overshirt"
        const val noBrand = "essential-crew-neck-tee"
        const val oneImage = "harbour-pleated-midi-skirt"
        const val noMetafieldsNoSizeGuide = "ember-waxed-field-jacket"
    }

    object SearchTerms {
        const val many = "shirt"
        const val few = "dress"
        const val none = "zzz-no-results"
        const val keywords = "shirt"
    }

    object Barcode {
        const val value = "2000001000007"
        const val productSlug = "alfie-oxford-shirt"
        const val variantId = "mock-variant-alfie-oxford-shirt-white-xs"
    }

    object InStockVariants {
        const val productSlug = "alfie-oxford-shirt"
        val variantIds = listOf(
            "mock-variant-alfie-oxford-shirt-white-xs",
            "mock-variant-alfie-oxford-shirt-white-s"
        )
    }

    const val unknownBarcode = "0000000000000"

    val relatedProductSlugs = listOf(
        "alfie-poplin-shirt",
        "alfie-linen-camp-shirt",
        "alfie-satin-slip-dress",
        "northwind-wide-leg-trousers",
        "ember-cropped-cardigan",
        "alfie-oxford-button-down-shirt",
        "alfie-slim-chinos",
        "alfie-harrington-jacket"
    )

    object Timestamps {
        const val defaultProductCreatedAt = "2025-03-03T09:30:00Z"
        const val defaultProductUpdatedAt = "2026-02-10T10:30:00Z"
    }

    object Customers {
        const val password = "mock-password"
        object Default {
            const val id = "mock-customer-default"
            const val email = "customer@mock.invalid"
            const val firstName = "Casey"
            const val lastName = "Customer"
        }
        object Expired {
            const val id = "mock-customer-expired"
            const val email = "expired@mock.invalid"
            const val firstName = "Eli"
            const val lastName = "Expired"
        }
    }

    object Swatches {
        object HexOnly {
            const val productSlug = "essential-crew-neck-tee"
            const val color = "Black"
        }
        object HexAndImage {
            const val productSlug = "essential-crew-neck-tee"
            const val color = "Grey Marl"
        }
        object ImageOnly {
            const val productSlug = "northwind-flannel-check-shirt"
            const val color = "Red Check"
        }
        object None {
            const val productSlug = "northwind-selvedge-jeans"
            const val color = "Raw Indigo"
        }
    }
}
