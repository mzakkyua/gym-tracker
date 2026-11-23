package com.cycoel.gymtracker.domain.model

data class WorkoutSession(
    val id: String,
    val planId: String?,
    val planNameSnapshot: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val activeDurationSeconds: Long,
    val timezoneId: String,
    val utcOffsetSeconds: Int,
    val note: String,
    val savedAtEpochMs: Long,
    val schemaVersion: Int,
    val exercises: List<WorkoutSessionExercise> = emptyList(),
)

data class WorkoutSessionExercise(
    val id: String,
    val sessionId: String,
    val exerciseId: String?,
    val exerciseNameSnapshot: String,
    val exerciseTypeSnapshot: ExerciseType,
    val position: Int,
    val status: SessionExerciseStatus,
    val sets: List<WorkoutSet> = emptyList(),
)

data class WorkoutSet(
    val id: String,
    val sessionExerciseId: String,
    val position: Int,
    val status: WorkoutSetStatus = WorkoutSetStatus.COMPLETED,
    val bodyweightMode: BodyweightMode? = null,
    val weightMg: Long? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
