package com.cycoel.gymtracker.domain.masterdata

import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseFilterTest {

    private val bench = exercise("1", "Bench Press", ExerciseType.WEIGHTED, EntityLifecycle.ACTIVE, listOf("chest", "push"))
    private val dip = exercise("2", "Dips", ExerciseType.BODYWEIGHT, EntityLifecycle.ACTIVE, listOf("chest", "push"))
    private val pullUp = exercise("3", "Pull Up", ExerciseType.BODYWEIGHT, EntityLifecycle.ACTIVE, listOf("back", "pull"))
    private val plank = exercise("4", "Plank", ExerciseType.DURATION, EntityLifecycle.ACTIVE, listOf("core"))
    private val archivedSquat = exercise("5", "Hack Squat", ExerciseType.WEIGHTED, EntityLifecycle.ARCHIVED, listOf("legs"))
    private val deletedFly = exercise("6", "Cable Fly", ExerciseType.WEIGHTED, EntityLifecycle.DELETED, listOf("chest"))

    private val all = listOf(bench, dip, pullUp, plank, archivedSquat, deletedFly)

    @Test
    fun deletedTombstones_areAlwaysExcluded() {
        val result = ExerciseFilter.filter(all, ExerciseFilterCriteria(includeArchived = true))
        assertEquals(listOf("1", "2", "3", "4", "5"), result.map { it.id })
    }

    @Test
    fun includeArchivedFalse_hidesArchivedExercises() {
        val result = ExerciseFilter.filter(all, ExerciseFilterCriteria(includeArchived = false))
        assertEquals(listOf("1", "2", "3", "4"), result.map { it.id })
    }

    @Test
    fun typeFilterGroup_usesOrLogic() {
        val result = ExerciseFilter.filter(
            all,
            ExerciseFilterCriteria(
                selectedTypes = setOf(ExerciseType.BODYWEIGHT, ExerciseType.DURATION),
                includeArchived = true,
            ),
        )
        assertEquals(listOf("2", "3", "4"), result.map { it.id })
    }

    @Test
    fun categoryFilterGroup_usesOrLogic() {
        val result = ExerciseFilter.filter(
            all,
            ExerciseFilterCriteria(
                selectedCategoryIds = setOf("back", "core"),
                includeArchived = true,
            ),
        )
        assertEquals(listOf("3", "4"), result.map { it.id })
    }

    @Test
    fun combinedFilters_useAndAcrossGroups_andNormalizedQuery() {
        // Query "p" AND (WEIGHTED OR BODYWEIGHT) AND (chest OR back)
        val result = ExerciseFilter.filter(
            all,
            ExerciseFilterCriteria(
                query = "  P  ",
                selectedTypes = setOf(ExerciseType.WEIGHTED, ExerciseType.BODYWEIGHT),
                selectedCategoryIds = setOf("chest", "back"),
                includeArchived = true,
            ),
        )
        assertEquals(listOf("1", "2", "3"), result.map { it.id })
    }

    private fun exercise(
        id: String,
        name: String,
        type: ExerciseType,
        lifecycle: EntityLifecycle,
        categoryIds: List<String>,
    ) = Exercise(
        id = id,
        name = name,
        normalizedName = name.lowercase(),
        type = type,
        lifecycle = lifecycle,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
        categoryIds = categoryIds,
    )
}
