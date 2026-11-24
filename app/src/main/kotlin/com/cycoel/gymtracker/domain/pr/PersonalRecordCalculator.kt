package com.cycoel.gymtracker.domain.pr

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations

/**
 * Describes a newly broken Personal Record produced by a saved workout session (PRD §5.13).
 */
data class NewPersonalRecord(
    val exerciseId: String,
    val exerciseName: String,
    val recordType: PersonalRecordType,
    val valueCanonical: Long,
    val previousBestCanonical: Long?,
) {
    fun formatValue(unit: WeightUnit): String = when (recordType) {
        PersonalRecordType.MAX_WEIGHT -> WorkoutCalculations.formatDisplayWeightWithUnit(valueCanonical, unit)
        PersonalRecordType.MAX_REPS -> "$valueCanonical reps"
        PersonalRecordType.MAX_VOLUME -> WorkoutCalculations.formatVolume(valueCanonical, unit)
        PersonalRecordType.MAX_DURATION -> SetInputValidator.formatDurationMmSs(valueCanonical.toInt())
    }

    fun label(): String = when (recordType) {
        PersonalRecordType.MAX_WEIGHT -> "Max Weight"
        PersonalRecordType.MAX_REPS -> "Max Reps"
        PersonalRecordType.MAX_VOLUME -> "Max Volume"
        PersonalRecordType.MAX_DURATION -> "Max Duration"
    }
}

data class PersonalRecordEvaluationResult(
    val newRecords: List<NewPersonalRecord>,
    val updatedProjections: List<PersonalRecordProjection>,
)

/**
 * Represents a Personal Record broken during a specific historical workout session.
 * Derived deterministically via chronological sweep (PRD §5.13) without extra schema tables.
 */
data class SessionPrHighlight(
    val sessionId: String,
    val sessionExerciseId: String,
    val exerciseId: String,
    val recordType: PersonalRecordType,
    val valueCanonical: Long,
    val sourceSetId: String?,
) {
    fun badgeLabel(): String = when (recordType) {
        PersonalRecordType.MAX_WEIGHT -> "PR Max Weight"
        PersonalRecordType.MAX_REPS -> "PR Max Reps"
        PersonalRecordType.MAX_VOLUME -> "PR Max Volume"
        PersonalRecordType.MAX_DURATION -> "PR Max Duration"
    }
}

data class PersonalRecordRebuildResult(
    val projectionsByExercise: Map<String, List<PersonalRecordProjection>>,
    val highlightsBySession: Map<String, List<SessionPrHighlight>>,
)

/**
 * Pure domain Personal Record calculator (PRD §5.13; TA §4.10, §6).
 *
 * Rules:
 * - Only valid/completed sets participate.
 * - MAX_WEIGHT: highest positive load (> 0 mg) per set for WEIGHTED, BODYWEIGHT ADDED_WEIGHT,
 *   and DURATION Additional Weight. Never ASSISTED_WEIGHT, never 0.
 * - MAX_REPS: highest reps (> 0) per set for WEIGHTED and all BODYWEIGHT modes.
 * - MAX_VOLUME: highest total eligible volume (sum of weightMg * reps) for one Exercise in a single session
 *   (WEIGHTED and BODYWEIGHT ADDED_WEIGHT only).
 * - MAX_DURATION: longest duration (> 0 s) for a single DURATION set.
 * - Strictly greater (> existing) creates a new PR. Ties are NOT new PRs and preserve the earlier record.
 */
object PersonalRecordCalculator {

    fun evaluateSession(
        session: WorkoutSession,
        existingByExerciseId: Map<String, List<PersonalRecordProjection>>,
        idGenerator: IdGenerator,
    ): PersonalRecordEvaluationResult {
        val newRecords = mutableListOf<NewPersonalRecord>()
        val updatedProjections = mutableListOf<PersonalRecordProjection>()

        // Group session exercises by exerciseId (a plan cannot contain duplicate exercises,
        // but grouping defensively keeps calculation sound).
        val completedExercises = session.exercises.filter { it.exerciseId != null && it.sets.isNotEmpty() }

        for (sessionExercise in completedExercises) {
            val exerciseId = sessionExercise.exerciseId ?: continue
            val existingByType = existingByExerciseId[exerciseId]
                .orEmpty()
                .associateBy { it.recordType }

            val candidates = extractCandidates(session, sessionExercise)
            for (candidate in candidates) {
                val existing = existingByType[candidate.recordType]
                val isStrictlyBetter = existing == null || candidate.valueCanonical > existing.valueCanonical
                if (isStrictlyBetter) {
                    newRecords += NewPersonalRecord(
                        exerciseId = exerciseId,
                        exerciseName = sessionExercise.exerciseNameSnapshot,
                        recordType = candidate.recordType,
                        valueCanonical = candidate.valueCanonical,
                        previousBestCanonical = existing?.valueCanonical,
                    )
                    updatedProjections += PersonalRecordProjection(
                        id = existing?.id ?: idGenerator.nextId(),
                        exerciseId = exerciseId,
                        recordType = candidate.recordType,
                        valueCanonical = candidate.valueCanonical,
                        sourceSessionId = session.id,
                        sourceSessionExerciseId = sessionExercise.id,
                        sourceSetId = candidate.sourceSetId,
                        achievedAtEpochMs = session.startedAtEpochMs,
                    )
                }
            }
        }

        return PersonalRecordEvaluationResult(
            newRecords = newRecords,
            updatedProjections = updatedProjections,
        )
    }

    /**
     * Deterministically rebuilds all Personal Record projections (and per-session PR highlights)
     * from the full set of saved [sessions] (PRD §5.13; TA §4.10, §6).
     *
     * Sessions are swept chronologically (`startedAtEpochMs ASC, savedAtEpochMs ASC, id ASC`)
     * so ties strictly preserve the oldest valid source record.
     */
    fun rebuildAll(
        sessions: List<WorkoutSession>,
        idGenerator: IdGenerator,
        targetExerciseIds: Set<String>? = null,
    ): PersonalRecordRebuildResult {
        val chronological = sessions.sortedWith(
            compareBy<WorkoutSession> { it.startedAtEpochMs }
                .thenBy { it.savedAtEpochMs }
                .thenBy { it.id },
        )

        val currentBestByKey = LinkedHashMap<Pair<String, PersonalRecordType>, PersonalRecordProjection>()
        val highlightsBySession = LinkedHashMap<String, MutableList<SessionPrHighlight>>()

        for (session in chronological) {
            val exercises = session.exercises
                .sortedBy { it.position }
                .filter { ex ->
                    val exId = ex.exerciseId ?: return@filter false
                    ex.sets.isNotEmpty() && (targetExerciseIds == null || exId in targetExerciseIds)
                }

            for (sessionExercise in exercises) {
                val exerciseId = sessionExercise.exerciseId ?: continue
                val candidates = extractCandidates(session, sessionExercise)
                for (candidate in candidates) {
                    val key = exerciseId to candidate.recordType
                    val existing = currentBestByKey[key]
                    if (existing == null || candidate.valueCanonical > existing.valueCanonical) {
                        currentBestByKey[key] = PersonalRecordProjection(
                            id = existing?.id ?: idGenerator.nextId(),
                            exerciseId = exerciseId,
                            recordType = candidate.recordType,
                            valueCanonical = candidate.valueCanonical,
                            sourceSessionId = session.id,
                            sourceSessionExerciseId = sessionExercise.id,
                            sourceSetId = candidate.sourceSetId,
                            achievedAtEpochMs = session.startedAtEpochMs,
                        )
                        highlightsBySession.getOrPut(session.id) { mutableListOf() } += SessionPrHighlight(
                            sessionId = session.id,
                            sessionExerciseId = sessionExercise.id,
                            exerciseId = exerciseId,
                            recordType = candidate.recordType,
                            valueCanonical = candidate.valueCanonical,
                            sourceSetId = candidate.sourceSetId,
                        )
                    }
                }
            }
        }

        val projectionsByExercise = currentBestByKey.values.groupBy { it.exerciseId }
        return PersonalRecordRebuildResult(
            projectionsByExercise = projectionsByExercise,
            highlightsBySession = highlightsBySession,
        )
    }

    /**
     * Read-only helper that computes chronological PR highlights per session for History & Detail badges.
     */
    fun computeHighlightsBySession(
        sessions: List<WorkoutSession>,
    ): Map<String, List<SessionPrHighlight>> {
        val dummyIdGen = object : IdGenerator {
            private var seq = 0
            override fun nextId(): String = "hl_${++seq}"
        }
        return rebuildAll(sessions = sessions, idGenerator = dummyIdGen).highlightsBySession
    }

    private data class CandidateRecord(
        val recordType: PersonalRecordType,
        val valueCanonical: Long,
        val sourceSetId: String?,
    )

    private fun extractCandidates(
        session: WorkoutSession,
        exercise: WorkoutSessionExercise,
    ): List<CandidateRecord> {
        val results = mutableListOf<CandidateRecord>()
        val sortedSets = exercise.sets.sortedBy { it.position }

        // 1. MAX_WEIGHT (must be strictly > 0; never ASSISTED_WEIGHT)
        val bestWeightSet = sortedSets
            .filter { set ->
                val w = set.weightMg ?: return@filter false
                if (w <= 0L) return@filter false
                when (exercise.exerciseTypeSnapshot) {
                    ExerciseType.WEIGHTED -> true
                    ExerciseType.BODYWEIGHT -> set.bodyweightMode == BodyweightMode.ADDED_WEIGHT
                    ExerciseType.DURATION -> true // optional additional weight
                }
            }
            .maxByOrNull { it.weightMg ?: 0L }

        if (bestWeightSet?.weightMg != null && bestWeightSet.weightMg > 0L) {
            results += CandidateRecord(
                recordType = PersonalRecordType.MAX_WEIGHT,
                valueCanonical = bestWeightSet.weightMg,
                sourceSetId = bestWeightSet.id,
            )
        }

        // 2. MAX_REPS (WEIGHTED and all BODYWEIGHT modes)
        if (exercise.exerciseTypeSnapshot == ExerciseType.WEIGHTED ||
            exercise.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT
        ) {
            val bestRepsSet = sortedSets
                .filter { (it.reps ?: 0) > 0 }
                .maxByOrNull { it.reps ?: 0 }
            if (bestRepsSet?.reps != null && bestRepsSet.reps > 0) {
                results += CandidateRecord(
                    recordType = PersonalRecordType.MAX_REPS,
                    valueCanonical = bestRepsSet.reps.toLong(),
                    sourceSetId = bestRepsSet.id,
                )
            }
        }

        // 3. MAX_VOLUME (total eligible session-exercise volume > 0)
        val totalVolume = WorkoutCalculations.calculateExerciseVolumeMgReps(exercise)
        if (totalVolume > 0L) {
            results += CandidateRecord(
                recordType = PersonalRecordType.MAX_VOLUME,
                valueCanonical = totalVolume,
                sourceSetId = null,
            )
        }

        // 4. MAX_DURATION (DURATION sets only, durationSeconds > 0)
        if (exercise.exerciseTypeSnapshot == ExerciseType.DURATION) {
            val bestDurationSet = sortedSets
                .filter { (it.durationSeconds ?: 0) > 0 }
                .maxByOrNull { it.durationSeconds ?: 0 }
            if (bestDurationSet?.durationSeconds != null && bestDurationSet.durationSeconds > 0) {
                results += CandidateRecord(
                    recordType = PersonalRecordType.MAX_DURATION,
                    valueCanonical = bestDurationSet.durationSeconds.toLong(),
                    sourceSetId = bestDurationSet.id,
                )
            }
        }

        // Unused parameter kept for symmetry/future tie context
        @Suppress("UNUSED_EXPRESSION")
        session
        return results
    }
}
