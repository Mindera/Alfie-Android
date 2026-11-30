package com.mindera.alfie.domain.usecase.product

import com.mindera.alfie.domain.UseCaseResult
import com.mindera.alfie.repository.product.ProductRepository
import com.mindera.alfie.repository.productlist.model.ProductListEntry
import com.mindera.alfie.repository.result.ErrorResult
import com.mindera.alfie.repository.result.RepositoryResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.RelaxedMockK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals

@ExtendWith(MockKExtension::class)
internal class GetRelatedProductsUseCaseTest {

    @RelaxedMockK
    lateinit var productRepository: ProductRepository

    @InjectMockKs
    lateinit var subject: GetRelatedProductsUseCase

    @Test
    fun `invoke - WHEN repository result is success THEN result is success`() = runTest {
        val entries = listOf(mockk<ProductListEntry>(), mockk<ProductListEntry>())

        coEvery {
            productRepository.getRelatedProducts(handle = HANDLE, limit = any())
        } returns RepositoryResult.Success(entries)

        val result = subject(handle = HANDLE)

        assertEquals(UseCaseResult.Success(entries), result)
    }

    @Test
    fun `invoke - WHEN repository returns no related products THEN result is an empty success`() = runTest {
        coEvery {
            productRepository.getRelatedProducts(handle = HANDLE, limit = any())
        } returns RepositoryResult.Success(emptyList())

        val result = subject(handle = HANDLE)

        assertEquals(UseCaseResult.Success(emptyList<ProductListEntry>()), result)
    }

    @Test
    fun `invoke - WHEN repository result is error THEN result is error`() = runTest {
        val mockError = mockk<ErrorResult>()

        coEvery {
            productRepository.getRelatedProducts(handle = HANDLE, limit = any())
        } returns RepositoryResult.Error(mockError)

        val result = subject(handle = HANDLE)

        assertEquals(UseCaseResult.Error(mockError), result)
    }

    @Test
    fun `invoke - WHEN no limit is given THEN it requests the six the PDP grid shows`() = runTest {
        coEvery {
            productRepository.getRelatedProducts(handle = HANDLE, limit = any())
        } returns RepositoryResult.Success(emptyList())

        subject(handle = HANDLE)

        coVerify(exactly = 1) { productRepository.getRelatedProducts(handle = HANDLE, limit = 6) }
    }

    @Test
    fun `invoke - WHEN a limit is given THEN it is passed through to the repository`() = runTest {
        coEvery {
            productRepository.getRelatedProducts(handle = HANDLE, limit = any())
        } returns RepositoryResult.Success(emptyList())

        subject(handle = HANDLE, limit = 3)

        coVerify(exactly = 1) { productRepository.getRelatedProducts(handle = HANDLE, limit = 3) }
    }

    private companion object {
        const val HANDLE = "handle"
    }
}
