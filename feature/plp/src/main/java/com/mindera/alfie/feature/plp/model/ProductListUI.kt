package com.mindera.alfie.feature.plp.model

import com.mindera.alfie.repository.productlist.model.ProductListFilter
import com.mindera.alfie.repository.productlist.model.ProductListLayoutMode
import com.mindera.alfie.repository.productlist.model.ProductSortOption

internal data class ProductListUI(
    val resultCount: Int,
    val previewResultCount: Int?,
    val isLoadingMetadata: Boolean,
    val layoutMode: ProductListLayoutMode,
    val compactColumnCount: Int,
    val nonCompactColumnCount: Int,
    val wishlistedSlugs: Set<String>,
    val selectedSort: ProductSortOption,
    val selectedFilters: ProductListFilter?,
    val availableFilters: List<QuickFilterChipUI>,
    val showRefine: Boolean
) {

    companion object {
        val EMPTY = ProductListUI(
            resultCount = 0,
            previewResultCount = null,
            isLoadingMetadata = true,
            layoutMode = ProductListLayoutMode.GRID,
            compactColumnCount = 1,
            nonCompactColumnCount = 1,
            wishlistedSlugs = emptySet(),
            selectedSort = ProductSortOption.RECOMMENDED,
            selectedFilters = null,
            availableFilters = emptyList(),
            showRefine = false
        )
    }
}
