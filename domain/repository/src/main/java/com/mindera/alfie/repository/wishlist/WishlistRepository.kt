package com.mindera.alfie.repository.wishlist

import kotlinx.coroutines.flow.Flow

/**
 * The shopper's Wishlist: the products they saved on this device, keyed by product slug.
 *
 * Writes run one at a time. A write also outlives its caller: cancelling the caller (e.g. the screen closing) only drops the [WishlistOutcome], never
 * the write itself. The flow from [getWishlist] emits again after every write, so screens follow it
 * rather than tracking writes themselves.
 */
interface WishlistRepository {

    fun getWishlist(): Flow<List<String>>

    suspend fun toggle(slug: String): WishlistOutcome

    /** Adds [slug]. Adding a slug that's already Wishlisted leaves it there and reports [WishlistOutcome.Added]. */
    suspend fun add(slug: String): WishlistOutcome

    /** Removes [slug]. Removing a slug that isn't Wishlisted reports [WishlistOutcome.Removed]. */
    suspend fun remove(slug: String): WishlistOutcome
}
