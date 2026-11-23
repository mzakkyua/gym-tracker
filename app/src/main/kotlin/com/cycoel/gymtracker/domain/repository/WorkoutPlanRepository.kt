package com.cycoel.gymtracker.domain.repository

import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import kotlinx.coroutines.flow.Flow

interface WorkoutPlanRepository {
    fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<WorkoutPlan>>
    fun observeActiveAndArchived(): Flow<List<WorkoutPlan>>
    suspend fun getById(id: String): WorkoutPlan?

    /**
     * Creates a new WorkoutPlan with ordered, deduplicated exercise IDs.
     * PRD §5.3: duplicate plan names are allowed; at least one exercise is required;
     * the same exercise cannot appear twice in one plan.
     */
    suspend fun create(name: String, orderedExerciseIds: List<String>): WorkoutPlan

    /**
     * Updates a WorkoutPlan's name and ordered exercise list.
     * Removing a deleted-tombstone exercise also releases its reserved name if no other plan references it.
     */
    suspend fun update(id: String, name: String, orderedExerciseIds: List<String>): WorkoutPlan

    suspend fun archive(id: String)
    suspend fun restore(id: String)

    /**
     * Permanently deletes a plan without affecting saved WorkoutSession history (PRD §5.3).
     * Releases any deleted-exercise tombstone name reservations no longer referenced by other plans.
     */
    suspend fun deletePermanently(id: String)
}
