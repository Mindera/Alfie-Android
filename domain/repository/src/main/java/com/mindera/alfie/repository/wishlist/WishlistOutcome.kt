package com.mindera.alfie.repository.wishlist

/** What a Wishlist write did, so a screen can confirm it without re-reading the Wishlist. */
sealed interface WishlistOutcome {

    data object Added : WishlistOutcome

    data object Removed : WishlistOutcome

    /** The write failed; the Wishlist is unchanged. */
    sealed interface Failed : WishlistOutcome

    data object FailedToAdd : Failed

    data object FailedToRemove : Failed
}
