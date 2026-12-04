package com.mindera.alfie.domain.usecase.wishlist

import app.cash.turbine.test
import com.mindera.alfie.core.test.CoroutineExtension
import com.mindera.alfie.core.test.TestDispatcherProvider
import com.mindera.alfie.core.test.fake.FakeWishlistRepository
import com.mindera.alfie.domain.UseCaseResult
import com.mindera.alfie.repository.product.ProductRepository
import com.mindera.alfie.repository.product.model.Product
import com.mindera.alfie.repository.result.ErrorResult
import com.mindera.alfie.repository.result.ErrorType
import com.mindera.alfie.repository.result.RepositoryResult
import io.mockk.coEvery
import io.mockk.impl.annotations.RelaxedMockK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals

@ExtendWith(MockKExtension::class, CoroutineExtension::class)
class GetWishlistUseCaseTest {

    @RelaxedMockK
    private lateinit var productRepository: ProductRepository

    private fun subject(vararg wishlisted: String) = GetWishlistUseCase(
        wishlistRepository = FakeWishlistRepository(*wishlisted),
        productRepository = productRepository,
        dispatcherProvider = TestDispatcherProvider()
    )

    @Test
    fun `invoke - returns success with list of products when all fetches succeed`() = runTest {
        val mockProduct1 = mockk<Product>()
        val mockProduct2 = mockk<Product>()
        coEvery { productRepository.getProduct("id1") } returns RepositoryResult.Success(mockProduct1)
        coEvery { productRepository.getProduct("id2") } returns RepositoryResult.Success(mockProduct2)

        val expected = UseCaseResult.Success(listOf(mockProduct1, mockProduct2))

        subject("id1", "id2")().test {
            assertEquals(expected, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `invoke - returns partial success when some product fetches fail`() = runTest {
        val mockProduct1 = mockk<Product>()
        coEvery { productRepository.getProduct("id1") } returns RepositoryResult.Success(mockProduct1)
        coEvery { productRepository.getProduct("id2") } returns RepositoryResult.Error(ErrorResult(type = ErrorType.GENERIC_ERROR))

        val expected = UseCaseResult.Success(listOf(mockProduct1))

        subject("id1", "id2")().test {
            assertEquals(expected, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `invoke - returns empty success list when wishlist is empty`() = runTest {

        subject()().test {
            assertEquals(UseCaseResult.Success(emptyList()), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `invoke - returns the error when every product fetch fails`() = runTest {
        val error = ErrorResult(type = ErrorType.GENERIC_ERROR)
        coEvery { productRepository.getProduct(any()) } returns RepositoryResult.Error(error)

        subject("id1", "id2")().test {
            assertEquals(UseCaseResult.Error(error), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
