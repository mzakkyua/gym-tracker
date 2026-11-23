package com.cycoel.gymtracker.feature.categories

import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.CategorySortMode

data class CategoryListItemUi(
    val category: Category,
    val exerciseCount: Int,
)

data class CategoryEditorState(
    val editingCategoryId: String? = null,
    val name: String = "",
    val nameError: String? = null,
    val isSaving: Boolean = false,
) {
    val isEditMode: Boolean get() = editingCategoryId != null
}

data class CategoriesUiState(
    val isLoading: Boolean = true,
    val items: List<CategoryListItemUi> = emptyList(),
    val sortMode: CategorySortMode = CategorySortMode.ALPHABETICAL,
    val editor: CategoryEditorState? = null,
    val pendingDeleteCategory: Category? = null,
    val errorMessage: String? = null,
    val userMessage: String? = null,
)
