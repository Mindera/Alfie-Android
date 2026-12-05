package com.mindera.alfie.data.wishlist

import com.mindera.alfie.core.commons.di.SingletonIoScope
import com.mindera.alfie.data.database.wishlist.WishlistDao
import com.mindera.alfie.data.database.wishlist.model.WishlistEntity
import com.mindera.alfie.repository.wishlist.WishlistOutcome
import com.mindera.alfie.repository.wishlist.WishlistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject

class WishlistRepositoryImpl @Inject constructor(
    private val wishlistDao: WishlistDao,
    @SingletonIoScope private val writeScope: CoroutineScope
) : WishlistRepository {

    // One write at a time: a toggle reads the stored state and then writes, so two overlapping
    // toggles would otherwise both read "not Wishlisted" and both add.
    private val writes = Mutex()

    override fun getWishlist(): Flow<List<String>> =
        wishlistDao.getWishlistIds().map { wishlist -> wishlist.map { it.id } }

    // A Wishlist that can't even be read can't be added to either, so a failed read reports a
    // failed add: the shopper sees that saving didn't work and the Wishlist is unchanged.
    override suspend fun toggle(slug: String): WishlistOutcome = write {
        runCatching { wishlistDao.isWishlisted(slug) }.fold(
            onSuccess = { isWishlisted -> if (isWishlisted) delete(slug) else insert(slug) },
            onFailure = {
                Timber.e(it)
                WishlistOutcome.FailedToAdd
            }
        )
    }

    override suspend fun add(slug: String): WishlistOutcome = write { insert(slug) }

    override suspend fun remove(slug: String): WishlistOutcome = write { delete(slug) }

    // Runs in the app-wide scope, so a caller that's cancelled mid-write stops waiting but the
    // write still lands.
    private suspend fun write(block: suspend () -> WishlistOutcome): WishlistOutcome =
        writeScope.async { writes.withLock { block() } }.await()

    private suspend fun insert(slug: String): WishlistOutcome =
        runCatching { wishlistDao.addToWishlist(WishlistEntity(slug)) }.fold(
            onSuccess = { WishlistOutcome.Added },
            onFailure = {
                Timber.e(it)
                WishlistOutcome.FailedToAdd
            }
        )

    private suspend fun delete(slug: String): WishlistOutcome =
        runCatching { wishlistDao.removeFromWishlist(slug) }.fold(
            onSuccess = { WishlistOutcome.Removed },
            onFailure = {
                Timber.e(it)
                WishlistOutcome.FailedToRemove
            }
        )
}
