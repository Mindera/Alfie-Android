package com.mindera.alfie.feature.snackbar

import android.content.Context
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomVisuals
import com.mindera.alfie.designsystem.component.snackbar.SnackbarType
import com.mindera.alfie.repository.wishlist.WishlistOutcome
import com.mindera.alfie.designsystem.R as DesignR

/** What the shopper is shown after a Wishlist write, so the copy is the same on every screen. */
object WishlistFeedback {

    /**
     * Confirms a toggle from a product card or the PDP: the Wishlist toast when it worked, the
     * error when it didn't.
     */
    fun forToggle(
        context: Context,
        outcome: WishlistOutcome,
        onViewWishlist: () -> Unit
    ): SnackbarCustomVisuals = when (outcome) {
        WishlistOutcome.Added -> ActionToast.wishlistUpdated(context = context, added = true, onViewWishlist = onViewWishlist)
        WishlistOutcome.Removed -> ActionToast.wishlistUpdated(context = context, added = false, onViewWishlist = onViewWishlist)
        WishlistOutcome.FailedToAdd, WishlistOutcome.FailedToRemove -> requireNotNull(error(context, outcome))
    }

    /** The error for a failed write, or null when the write worked. */
    fun error(context: Context, outcome: WishlistOutcome): SnackbarCustomVisuals.Snackbar? {
        val message = when (outcome) {
            WishlistOutcome.FailedToAdd -> DesignR.string.wishlist_error_add_product
            WishlistOutcome.FailedToRemove -> DesignR.string.wishlist_error_remove_product
            WishlistOutcome.Added, WishlistOutcome.Removed -> return null
        }
        return SnackbarCustomVisuals.Snackbar(type = SnackbarType.Error, message = context.getString(message))
    }
}
