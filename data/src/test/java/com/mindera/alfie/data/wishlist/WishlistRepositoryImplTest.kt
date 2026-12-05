package com.mindera.alfie.data.wishlist

import app.cash.turbine.test
import com.mindera.alfie.data.database.wishlist.WishlistDao
import com.mindera.alfie.data.database.wishlist.model.WishlistEntity
import com.mindera.alfie.repository.wishlist.WishlistOutcome
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

internal class WishlistRepositoryImplTest {

    private val dao = FakeWishlistDao()

    // backgroundScope stands in for the app-wide scope: it outlives every caller in the test.
    private fun TestScope.subject() = WishlistRepositoryImpl(wishlistDao = dao, writeScope = backgroundScope)

    @Test
    fun `getWishlist - emits the Wishlisted slugs and again after a write`() = runTest {
        dao.slugs = listOf("a")
        val subject = subject()

        subject.getWishlist().test {
            assertEquals(listOf("a"), awaitItem())
            subject.add("b")
            assertEquals(listOf("a", "b"), awaitItem())
        }
    }

    @Test
    fun `add - WHEN the slug isn't Wishlisted THEN adds it`() = runTest {
        assertEquals(WishlistOutcome.Added, subject().add("a"))
        assertEquals(listOf("a"), dao.slugs)
    }

    @Test
    fun `add - WHEN the slug is already Wishlisted THEN keeps a single entry and reports Added`() = runTest {
        dao.slugs = listOf("a")

        assertEquals(WishlistOutcome.Added, subject().add("a"))
        assertEquals(listOf("a"), dao.slugs)
    }

    @Test
    fun `remove - WHEN the slug is Wishlisted THEN removes it`() = runTest {
        dao.slugs = listOf("a", "b")

        assertEquals(WishlistOutcome.Removed, subject().remove("a"))
        assertEquals(listOf("b"), dao.slugs)
    }

    @Test
    fun `toggle - WHEN the slug isn't Wishlisted THEN adds it`() = runTest {
        assertEquals(WishlistOutcome.Added, subject().toggle("a"))
        assertEquals(listOf("a"), dao.slugs)
    }

    @Test
    fun `toggle - WHEN the slug is Wishlisted THEN removes it`() = runTest {
        dao.slugs = listOf("a")

        assertEquals(WishlistOutcome.Removed, subject().toggle("a"))
        assertEquals(emptyList(), dao.slugs)
    }

    @Test
    fun `toggle - WHEN two toggles overlap THEN they apply in turn and cancel out`() = runTest {
        dao.delayMillis = 100
        val subject = subject()

        val first = async { subject.toggle("a") }
        val second = async { subject.toggle("a") }

        assertEquals(WishlistOutcome.Added, first.await())
        assertEquals(WishlistOutcome.Removed, second.await())
        assertEquals(emptyList(), dao.slugs)
    }

    @Test
    fun `add - WHEN the caller is cancelled mid-write THEN the write still lands`() = runTest {
        dao.delayMillis = 100
        val subject = subject()

        val caller = launch { subject.add("a") }
        advanceTimeBy(50)
        caller.cancel()
        // advanceUntilIdle skips backgroundScope work, so move the clock past the write instead.
        advanceTimeBy(200)

        assertEquals(listOf("a"), dao.slugs)
    }

    @Test
    fun `add - WHEN the write fails THEN reports FailedToAdd and the Wishlist is unchanged`() = runTest {
        dao.failure = IllegalStateException("disk full")

        assertEquals(WishlistOutcome.FailedToAdd, subject().add("a"))
        assertEquals(emptyList(), dao.slugs)
    }

    @Test
    fun `remove - WHEN the write fails THEN reports FailedToRemove and the Wishlist is unchanged`() = runTest {
        dao.slugs = listOf("a")
        dao.failure = IllegalStateException("disk full")

        assertEquals(WishlistOutcome.FailedToRemove, subject().remove("a"))
        assertEquals(listOf("a"), dao.slugs)
    }

    @Test
    fun `toggle - WHEN removing fails THEN reports FailedToRemove`() = runTest {
        dao.slugs = listOf("a")
        dao.failure = IllegalStateException("disk full")

        assertEquals(WishlistOutcome.FailedToRemove, subject().toggle("a"))
        assertEquals(listOf("a"), dao.slugs)
    }

    @Test
    fun `toggle - WHEN the Wishlist can't be read THEN reports FailedToAdd and writes nothing`() = runTest {
        dao.failure = IllegalStateException("disk full")
        dao.failReads = true

        assertEquals(WishlistOutcome.FailedToAdd, subject().toggle("a"))
        assertEquals(emptyList(), dao.slugs)
    }

    /** Room's wishlist table in memory: REPLACE moves a re-added slug to the end, as a new row would. */
    private class FakeWishlistDao : WishlistDao {

        private val rows = MutableStateFlow<List<WishlistEntity>>(emptyList())

        var slugs: List<String>
            get() = rows.value.map { it.id }
            set(value) {
                rows.value = value.map(::WishlistEntity)
            }

        var delayMillis = 0L

        /** Thrown by every write, and by reads too when [failReads] is set. */
        var failure: Exception? = null
        var failReads = false

        override suspend fun addToWishlist(product: WishlistEntity) {
            delay(delayMillis)
            failure?.let { throw it }
            rows.update { rows -> rows.filterNot { it.id == product.id } + product }
        }

        override suspend fun removeFromWishlist(slug: String) {
            delay(delayMillis)
            failure?.let { throw it }
            rows.update { rows -> rows.filterNot { it.id == slug } }
        }

        override suspend fun isWishlisted(slug: String): Boolean {
            delay(delayMillis)
            if (failReads) failure?.let { throw it }
            return rows.value.any { it.id == slug }
        }

        override fun getWishlistIds(): Flow<List<WishlistEntity>> = rows
    }
}
