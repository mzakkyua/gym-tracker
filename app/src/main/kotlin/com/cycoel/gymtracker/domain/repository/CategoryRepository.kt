package com.cycoel.gymtracker.domain.repository

import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.CategorySortMode
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    fun observeAll(sortMode: CategorySortMode = CategorySortMode.ALPHABETICAL): Flow<List<Category>>
    suspend fun getById(id: String): Category?
    suspend fun isNameTaken(normalizedName: String, excludeCategoryId: String? = null): Boolean
    suspend fun create(name: String): Category
    suspend fun rename(id: String, newName: String): Category
    suspend fun updateCustomOrder(orderedCategoryIds: List<String>)

    /**
     * Deletes the category and its ExerciseCategory join rows only (ON DELETE CASCADE).
     * Never deletes Exercises or Workout History (PRD §5.2; TA §4.3).
     */
    suspend fun delete(id: String)
}
