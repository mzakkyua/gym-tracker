package com.cycoel.gymtracker.domain.model

/**
 * Projection/cache of an Exercise's current Personal Record (PRD §5.13; TA §4.10).
 * Not the source of truth — rebuilt from saved WorkoutSession/WorkoutSet records on edit/delete.
 */
data class PersonalRecordProjection(
    val id: String,
    val exerciseId: String,
    val recordType: PersonalRecordType,
    /**
     * Canonical integer value:
     * - MAX_WEIGHT: milligrams (Long)
     * - MAX_REPS: rep count (Long)
     * - MAX_VOLUME: sum of (weightMg * reps) within a single session-exercise (Long)
     * - MAX_DURATION: duration in seconds (Long)
     */
    val valueCanonical: Long,
    val sourceSessionId: String,
    val sourceSessionExerciseId: String,
    val sourceSetId: String?,
    val achievedAtEpochMs: Long,
)
