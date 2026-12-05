package com.mindera.alfie.repository.wishlist

import kotlinx.coroutines.flow.Flow

/**
 * The shopper's Wishlist: the products they saved on this device, keyed by product slug.
 *
 * Writes run one at a time, so rapid taps apply in the order they were made. A write also outlives
 * its caller: cancelling the caller (e.g. the screen closing) only drops the [WishlistOutcome], never
 * the write itself. The flow from [getWishlist] emits again after every write, so screens follow it
 * rather than tracking writes themselves.
 */
interface WishlistRepository {

    /** The Wishlisted slugs, emitted again whenever the Wishlist changes. */
    fun getWishlist(): Flow<List<String>>

    /** Removes [slug] if it's Wishlisted, adds it otherwise. */
    suspend fun toggle(slug: String): WishlistOutcome

    /** Adds [slug]. Adding a slug that's already Wishlisted leaves it there and reports [WishlistOutcome.Added]. */
    suspend fun add(slug: String): WishlistOutcome

    /** Removes [slug]. Removing a slug that isn't Wishlisted reports [WishlistOutcome.Removed]. */
    suspend fun remove(slug: String): WishlistOutcome
}
