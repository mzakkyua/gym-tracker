package com.cycoel.gymtracker.domain.model

/**
 * Exercise measurement category (PRD §5.1, §5.5; TA §4.1).
 */
enum class ExerciseType {
    WEIGHTED,
    BODYWEIGHT,
    DURATION,
}

/**
 * Lifecycle state for master entities that support archival and tombstone deletion (TA §4.1, §4.4).
 */
enum class EntityLifecycle {
    ACTIVE,
    ARCHIVED,
    DELETED,
}

/**
 * Per-set mode for BODYWEIGHT exercises (PRD §5.4, §5.5; TA §4.8).
 */
enum class BodyweightMode {
    REPS_ONLY,
    ADDED_WEIGHT,
    ASSISTED_WEIGHT,
}

/**
 * Derived status of an Exercise within a saved WorkoutSession (PRD §5.4; TA §4.7).
 */
enum class SessionExerciseStatus {
    COMPLETED,
    SKIPPED,
}

/**
 * Status of a persisted WorkoutSet (TA §4.8). Only valid completed sets are persisted permanently.
 */
enum class WorkoutSetStatus {
    COMPLETED,
}

/**
 * Execution state of an ActiveWorkoutDraft (PRD §5.7; TA §4.9).
 */
enum class WorkoutDraftState {
    ACTIVE,
    PAUSED,
}

/**
 * Persisted state of the Rest Timer inside ActiveWorkoutDraft (PRD §5.6; TA §7).
 */
enum class RestTimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    FINISHED,
}

/**
 * MVP Personal Record types (PRD §5.13; TA §4.10).
 * Estimated 1RM is explicitly deferred beyond MVP.
 */
enum class PersonalRecordType {
    MAX_WEIGHT,
    MAX_REPS,
    MAX_VOLUME,
    MAX_DURATION,
}
