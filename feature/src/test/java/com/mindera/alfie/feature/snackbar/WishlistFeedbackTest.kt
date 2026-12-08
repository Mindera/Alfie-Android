package com.mindera.alfie.feature.snackbar

import android.content.Context
import com.mindera.alfie.core.ui.test.WISHLIST_CONFIRMATION
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomVisuals
import com.mindera.alfie.designsystem.component.snackbar.SnackbarType
import com.mindera.alfie.feature.R
import com.mindera.alfie.repository.wishlist.WishlistOutcome
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import com.mindera.alfie.designsystem.R as DesignR

// Pins the outcome → copy mapping every Wishlist screen shares. The fake Context returns each
// resource's id as its text, so an assertion names the string resource it expects.
class WishlistFeedbackTest {

    private val context = mockk<Context> {
        every { getString(any()) } answers { "res:${firstArg<Int>()}" }
    }

    @Test
    fun `forToggle - WHEN the product was added THEN shows the added toast linking to the Wishlist`() {
        val onViewWishlist = {}

        val visuals = WishlistFeedback.forToggle(context, WishlistOutcome.Added, onViewWishlist)

        assertEquals(
            SnackbarCustomVisuals.Toast(
                message = text(R.string.action_toast_added),
                actionLabel = text(R.string.action_toast_view_wishlist),
                onActionClick = onViewWishlist,
                testTag = WISHLIST_CONFIRMATION
            ),
            visuals
        )
    }

    @Test
    fun `forToggle - WHEN the product was removed THEN shows the removed toast linking to the Wishlist`() {
        val onViewWishlist = {}

        val visuals = WishlistFeedback.forToggle(context, WishlistOutcome.Removed, onViewWishlist)

        assertEquals(
            SnackbarCustomVisuals.Toast(
                message = text(R.string.action_toast_removed),
                actionLabel = text(R.string.action_toast_view_wishlist),
                onActionClick = onViewWishlist,
                testTag = WISHLIST_CONFIRMATION
            ),
            visuals
        )
    }

    @Test
    fun `forToggle - WHEN adding failed THEN shows the add error`() {
        assertEquals(
            errorSnackbar(DesignR.string.wishlist_error_add_product),
            WishlistFeedback.forToggle(context, WishlistOutcome.FailedToAdd, onViewWishlist = {})
        )
    }

    @Test
    fun `forToggle - WHEN removing failed THEN shows the remove error`() {
        assertEquals(
            errorSnackbar(DesignR.string.wishlist_error_remove_product),
            WishlistFeedback.forToggle(context, WishlistOutcome.FailedToRemove, onViewWishlist = {})
        )
    }

    @Test
    fun `error - WHEN adding failed THEN shows the add error`() {
        assertEquals(
            errorSnackbar(DesignR.string.wishlist_error_add_product),
            WishlistFeedback.error(context, WishlistOutcome.FailedToAdd)
        )
    }

    @Test
    fun `error - WHEN removing failed THEN shows the remove error`() {
        assertEquals(
            errorSnackbar(DesignR.string.wishlist_error_remove_product),
            WishlistFeedback.error(context, WishlistOutcome.FailedToRemove)
        )
    }

    private fun text(resId: Int) = "res:$resId"

    private fun errorSnackbar(resId: Int) =
        SnackbarCustomVisuals.Snackbar(type = SnackbarType.Error, message = text(resId))
}
