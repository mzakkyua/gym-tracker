package com.cycoel.gymtracker.domain.model

/**
 * Local-only active workout draft (PRD §5.7; TA §4.9).
 * Excluded from automatic/manual backups and permanent exports.
 */
data class ActiveWorkoutDraft(
    val draftUuid: String,
    val planId: String?,
    val planNameSnapshot: String,
    val startedAtEpochMs: Long,
    val timezoneId: String,
    val utcOffsetSeconds: Int,
    val activeDurationSeconds: Long,
    val activeSegmentStartedAtEpochMs: Long?,
    val note: String,
    val workoutState: WorkoutDraftState,
    val timerStatus: RestTimerStatus,
    val timerDurationSeconds: Int,
    val timerStartedAtEpochMs: Long?,
    val timerDueAtEpochMs: Long?,
    val timerRemainingSecondsAtPause: Int?,
    val updatedAtEpochMs: Long,
    val exercises: List<ActiveDraftExercise> = emptyList(),
)

data class ActiveDraftExercise(
    val id: String,
    val exerciseId: String?,
    val exerciseNameSnapshot: String,
    val exerciseTypeSnapshot: ExerciseType,
    val position: Int,
    val sets: List<ActiveDraftSet> = emptyList(),
)

data class ActiveDraftSet(
    val id: String,
    val draftExerciseId: String,
    val position: Int,
    val isCompleted: Boolean,
    val bodyweightMode: BodyweightMode? = null,
    val weightMg: Long? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
