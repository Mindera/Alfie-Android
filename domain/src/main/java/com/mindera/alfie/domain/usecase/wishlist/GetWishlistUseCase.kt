package com.mindera.alfie.domain.usecase.wishlist

import com.mindera.alfie.core.commons.dispatcher.DispatcherProvider
import com.mindera.alfie.domain.UseCaseInteractor
import com.mindera.alfie.domain.UseCaseResult
import com.mindera.alfie.repository.product.ProductRepository
import com.mindera.alfie.repository.product.model.Product
import com.mindera.alfie.repository.result.RepositoryResult
import com.mindera.alfie.repository.wishlist.WishlistRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
import javax.inject.Inject

/**
 * The Wishlisted products, loaded again whenever the Wishlist changes.
 *
 * A product that fails to load is left out, so one bad product doesn't hide the rest. Only when
 * every product fails is the result an error, so the screen can offer a retry rather than show an
 * empty Wishlist the shopper knows isn't empty.
 */
class GetWishlistUseCase @Inject constructor(
    private val wishlistRepository: WishlistRepository,
    private val productRepository: ProductRepository,
    private val dispatcherProvider: DispatcherProvider
) : UseCaseInteractor {

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<UseCaseResult<List<Product>>> =
        wishlistRepository
            .getWishlist()
            .mapLatest { slugs ->
                val results = coroutineScope {
                    slugs
                        .map { slug -> async(dispatcherProvider.io()) { productRepository.getProduct(handle = slug) } }
                        .awaitAll()
                }
                val products = results.filterIsInstance<RepositoryResult.Success<Product>>().map { it.data }
                val firstError = results.filterIsInstance<RepositoryResult.Error>().firstOrNull()

                if (products.isEmpty() && firstError != null) {
                    UseCaseResult.Error(firstError.errorResult)
                } else {
                    UseCaseResult.Success(products)
                }
            }
}
