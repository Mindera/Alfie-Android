package com.mindera.alfie.repository.wishlist

/** What a Wishlist write did, so a screen can confirm it without re-reading the Wishlist. */
sealed interface WishlistOutcome {

    /** The product is now Wishlisted. */
    data object Added : WishlistOutcome

    /** The product is no longer Wishlisted. */
    data object Removed : WishlistOutcome

    /** Adding failed; the Wishlist is unchanged. */
    data object FailedToAdd : WishlistOutcome

    /** Removing failed; the Wishlist is unchanged. */
    data object FailedToRemove : WishlistOutcome
}
