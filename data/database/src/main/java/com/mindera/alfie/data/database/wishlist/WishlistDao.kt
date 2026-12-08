package com.mindera.alfie.data.database.wishlist

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mindera.alfie.data.database.wishlist.model.WishlistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WishlistDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToWishlist(product: WishlistEntity)

    @Query("DELETE FROM wishlist WHERE id = :slug")
    suspend fun removeFromWishlist(slug: String)

    @Query("SELECT EXISTS(SELECT 1 FROM wishlist WHERE id = :slug)")
    suspend fun isWishlisted(slug: String): Boolean

    @Query("SELECT * FROM wishlist")
    fun getWishlistIds(): Flow<List<WishlistEntity>>
}
