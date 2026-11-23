package com.cycoel.gymtracker.domain.repository

import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import kotlinx.coroutines.flow.Flow

interface ExerciseRepository {
    fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<Exercise>>
    fun observeActiveAndArchived(): Flow<List<Exercise>>
    suspend fun getById(id: String): Exercise?
    suspend fun isNameReserved(normalizedName: String, excludeExerciseId: String? = null): Boolean

    /**
     * Inserts a new active exercise with optional category associations.
     * Throws [IllegalArgumentException] if the normalized name is empty or already reserved.
     */
    suspend fun create(
        name: String,
        type: ExerciseType,
        categoryIds: List<String> = emptyList(),
    ): Exercise

    /**
     * Updates an active/archived exercise (Global Rename preserves the same stable ID;
     * type changes apply only to future sessions and never mutate historical snapshots).
     */
    suspend fun update(
        id: String,
        name: String,
        type: ExerciseType,
        categoryIds: List<String>,
    ): Exercise

    suspend fun archive(id: String)
    suspend fun restore(id: String)

    /**
     * Permanent delete with tombstone & historical-reference protection (PRD §5.1; TA §4.1):
     * - Removes category associations.
     * - If referenced by any active/archived Plan or WorkoutSession history, transitions to DELETED tombstone.
     *   - Name remains reserved iff still referenced by any active/archived Plan.
     *   - Once no active/archived Plan references it, releases its reserved normalized name so the name may be reused.
     * - If completely unreferenced by Plans and History, removes the row cleanly (ID is never reused).
     */
    suspend fun deletePermanently(id: String)

    /**
     * Releases name reservation on DELETED tombstones that are no longer referenced by any active/archived plan.
     */
    suspend fun releaseUnreferencedTombstoneName(exerciseId: String)
}
