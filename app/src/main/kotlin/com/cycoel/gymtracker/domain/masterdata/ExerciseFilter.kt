package com.cycoel.gymtracker.domain.masterdata

import com.cycoel.gymtracker.core.validation.NameNormalizer
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType

/**
 * Pure filtering logic for Personal Exercise List and Plan Builder Picker (PRD §5.1, §5.3).
 *
 * Rules:
 * - OR within the same filter group (selectedTypes, selectedCategoryIds).
 * - AND across different filter groups (nameQuery AND typeGroup AND categoryGroup AND lifecycle).
 */
data class ExerciseFilterCriteria(
    val query: String = "",
    val selectedTypes: Set<ExerciseType> = emptySet(),
    val selectedCategoryIds: Set<String> = emptySet(),
    val includeArchived: Boolean = true,
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || selectedTypes.isNotEmpty() || selectedCategoryIds.isNotEmpty()
}

object ExerciseFilter {

    fun filter(
        exercises: List<Exercise>,
        criteria: ExerciseFilterCriteria,
    ): List<Exercise> {
        val normalizedQuery = NameNormalizer.normalizeForUniqueness(criteria.query)
        return exercises.filter { exercise ->
            val lifecycleMatches = when (exercise.lifecycle) {
                EntityLifecycle.ACTIVE -> true
                EntityLifecycle.ARCHIVED -> criteria.includeArchived
                EntityLifecycle.DELETED -> false
            }
            if (!lifecycleMatches) return@filter false

            val queryMatches = normalizedQuery.isEmpty() ||
                exercise.normalizedName.contains(normalizedQuery)
            if (!queryMatches) return@filter false

            val typeMatches = criteria.selectedTypes.isEmpty() ||
                exercise.type in criteria.selectedTypes
            if (!typeMatches) return@filter false

            val categoryMatches = criteria.selectedCategoryIds.isEmpty() ||
                exercise.categoryIds.any { it in criteria.selectedCategoryIds }

            categoryMatches
        }
    }
}
