package com.cycoel.gymtracker.domain.model

data class WorkoutPlan(
    val id: String,
    val name: String,
    val lifecycle: EntityLifecycle,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
    val exercises: List<WorkoutPlanExercise> = emptyList(),
)

data class WorkoutPlanExercise(
    val id: String,
    val planId: String,
    val exerciseId: String,
    val position: Int,
    val createdAtEpochMs: Long,
    /**
     * Populated when querying a plan with its master exercise metadata
     * (including archived or deleted tombstones still referenced by the plan).
     */
    val exercise: Exercise? = null,
)
