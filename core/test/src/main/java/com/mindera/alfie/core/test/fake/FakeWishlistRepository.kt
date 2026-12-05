package com.mindera.alfie.core.test.fake

import com.mindera.alfie.repository.wishlist.WishlistOutcome
import com.mindera.alfie.repository.wishlist.WishlistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * An in-memory Wishlist for tests that keeps [WishlistRepository]'s contract: writes apply at once
 * and [getWishlist] emits the new Wishlist. Set [failWrites] to make every write fail and leave the
 * Wishlist unchanged.
 */
class FakeWishlistRepository(vararg wishlisted: String) : WishlistRepository {

    private val slugs = MutableStateFlow(wishlisted.toList())

    var failWrites = false

    /** The current Wishlist, for assertions. */
    val wishlist: List<String> get() = slugs.value

    override fun getWishlist(): Flow<List<String>> = slugs

    override suspend fun toggle(slug: String): WishlistOutcome =
        if (slug in slugs.value) remove(slug) else add(slug)

    override suspend fun add(slug: String): WishlistOutcome {
        if (failWrites) return WishlistOutcome.FailedToAdd
        slugs.update { if (slug in it) it else it + slug }
        return WishlistOutcome.Added
    }

    override suspend fun remove(slug: String): WishlistOutcome {
        if (failWrites) return WishlistOutcome.FailedToRemove
        slugs.update { it - slug }
        return WishlistOutcome.Removed
    }
}
