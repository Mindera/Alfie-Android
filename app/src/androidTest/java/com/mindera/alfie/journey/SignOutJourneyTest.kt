package com.mindera.alfie.journey

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mindera.alfie.MainActivity
import com.mindera.alfie.core.testseed.SeedAnchors
import com.mindera.alfie.core.ui.test.ACCOUNT_SIGN_IN_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_SIGN_OUT_SECTION
import com.mindera.alfie.core.ui.test.ACCOUNT_TAB
import com.mindera.alfie.core.ui.test.ADD_TO_BAG_CONFIRMATION
import com.mindera.alfie.core.ui.test.BAG_EMPTY_STATE
import com.mindera.alfie.core.ui.test.BAG_LINE
import com.mindera.alfie.core.ui.test.BAG_TAB
import com.mindera.alfie.core.ui.test.PDP_ADD_TO_BAG_BUTTON
import com.mindera.alfie.core.ui.test.PDP_PRODUCT_NAME
import com.mindera.alfie.core.ui.test.PDP_WISHLIST_BUTTON
import com.mindera.alfie.core.ui.test.PRODUCT_CARD
import com.mindera.alfie.core.ui.test.SIGN_IN_BUTTON
import com.mindera.alfie.core.ui.test.SIGN_IN_EMAIL_FIELD
import com.mindera.alfie.core.ui.test.SIGN_IN_PASSWORD_FIELD
import com.mindera.alfie.core.ui.test.WISHLIST_TAB
import com.mindera.alfie.uitest.EnUsLocaleRule
import com.mindera.alfie.uitest.UI_TIMEOUT_MILLIS
import com.mindera.alfie.uitest.exists
import com.mindera.alfie.uitest.hasNonBlankText
import com.mindera.alfie.uitest.launchMainActivity
import com.mindera.alfie.uitest.waitForNode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sign out, against the Mock BFF: sign in as the default Customer → relaunch on a product link → save
 * it to the Wishlist and add it to the Bag → Sign out on the Account tab → the Bag is empty and the
 * Wishlist still has the product.
 *
 * The app starts signed out with no Cart and an empty Wishlist: the orchestrator's `clearPackageData`
 * wipes the session, the Cart id and the Wishlist before every test.
 */
@RunWith(AndroidJUnit4::class)
class SignOutJourneyTest {

    @get:Rule(order = 0)
    val locale = EnUsLocaleRule()

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    private val loadedPdpName = hasTestTag(PDP_PRODUCT_NAME) and hasNonBlankText()

    // Loading placeholders carry the same tag, but aren't clickable until the product has loaded.
    private val loadedProductCard = hasTestTag(PRODUCT_CARD) and isEnabled()

    @Test
    fun signingOutEmptiesTheBagAndKeepsTheWishlist() {
        launchMainActivity().use { signInAsTheDefaultCustomer() }

        launchMainActivity(VARIANT_LINK).use { scenario ->
            saveToTheWishlistAndAddToTheBag()
            leaveThePdp(scenario)
            composeRule.waitForNode(hasTestTag(BAG_TAB)).performClick()
            composeRule.waitForNode(hasTestTag(BAG_LINE))

            composeRule.waitForNode(hasTestTag(ACCOUNT_TAB)).performClick()
            composeRule.waitForNode(hasTestTag(ACCOUNT_SIGN_OUT_SECTION)).performScrollTo().performClick()
            composeRule.waitForNode(hasTestTag(ACCOUNT_SIGN_IN_SECTION))

            composeRule.waitForNode(hasTestTag(BAG_TAB)).performClick()
            composeRule.waitForNode(hasTestTag(BAG_EMPTY_STATE))

            composeRule.waitForNode(hasTestTag(WISHLIST_TAB)).performClick()
            composeRule.waitForNode(loadedProductCard)
            composeRule.onAllNodes(loadedProductCard).assertCountEquals(1)
        }
    }

    private fun signInAsTheDefaultCustomer() {
        composeRule.waitForNode(hasTestTag(ACCOUNT_TAB)).performClick()
        composeRule.waitForNode(hasTestTag(ACCOUNT_SIGN_IN_SECTION)).performClick()
        composeRule.waitForNode(editableIn(SIGN_IN_EMAIL_FIELD)).performTextInput(SeedAnchors.Customers.Default.email)
        composeRule.waitForNode(editableIn(SIGN_IN_PASSWORD_FIELD)).performTextInput(SeedAnchors.Customers.password)
        composeRule.waitForNode(hasTestTag(SIGN_IN_BUTTON) and isEnabled()).performClick()
        composeRule.waitForNode(hasTestTag(ACCOUNT_SIGN_OUT_SECTION))
    }

    // The design-system field's tag is on its container; the text goes to the editable node inside.
    private fun editableIn(fieldTag: String): SemanticsMatcher = hasSetTextAction() and hasAnyAncestor(hasTestTag(fieldTag))

    private fun saveToTheWishlistAndAddToTheBag() {
        composeRule.waitForNode(loadedPdpName, useUnmergedTree = true)
        composeRule.waitForNode(hasTestTag(PDP_WISHLIST_BUTTON)).performScrollTo().performClick()
        // Enabled only once a size is selected: the link's variant preselects one.
        composeRule.waitForNode(hasTestTag(PDP_ADD_TO_BAG_BUTTON) and isEnabled()).performScrollTo().performClick()
        composeRule.waitForNode(hasTestTag(ADD_TO_BAG_CONFIRMATION))
    }

    private fun leaveThePdp(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitUntil("the PDP to close", UI_TIMEOUT_MILLIS) {
            !composeRule.exists(hasTestTag(PDP_PRODUCT_NAME), useUnmergedTree = true)
        }
    }

    private companion object {
        // The host doesn't matter: DeeplinkSpec matches the path only. See ProductDetailsDeeplinks.
        val VARIANT_LINK = "https://www.alfie.com/product/${SeedAnchors.Barcode.productSlug}" +
            "?variantId=${SeedAnchors.Barcode.variantId}"
    }
}
