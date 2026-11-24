package com.cycoel.gymtracker.domain.history

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSet
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.SetValidationResult
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class EditableHistorySetInput(
    val id: String,
    val bodyweightMode: BodyweightMode?,
    val weightMg: Long?,
    val reps: Int?,
    val durationSeconds: Int?,
    val createdAtEpochMs: Long,
)

data class EditableHistoryExerciseInput(
    val sessionExerciseId: String,
    val exerciseTypeSnapshot: ExerciseType,
    val sets: List<EditableHistorySetInput>,
)

data class HistoryEditCommand(
    val sessionId: String,
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val endsNextDay: Boolean,
    val note: String,
    val exercises: List<EditableHistoryExerciseInput>,
)

data class HistoryEditEvaluation(
    val totalValidSetCount: Int,
    val incompleteSetCount: Int,
    val emptySetCount: Int,
    val completedExerciseCount: Int,
    val skippedExerciseCount: Int,
) {
    val canSave: Boolean get() = totalValidSetCount > 0
    val ignoredRowCount: Int get() = incompleteSetCount + emptySetCount
}

/**
 * Atomically applies Limited History Editing changes (PRD §5.9, §5.13, §5.14; TA §5, §6):
 * - Validates date/time (no future dates, end >= start, midnight crossing allowed, Active Duration preserved).
 * - Strictly preserves locked exercise structure and plan/exercise snapshots.
 * - Auto-completes valid sets, excludes incomplete/empty sets, requires >= 1 valid set,
 *   and derives exercise COMPLETED/SKIPPED status.
 * - Silently rebuilds affected PersonalRecordProjection rows inside the same transaction.
 */
class UpdateWorkoutSessionUseCase @Inject constructor(
    private val transactionRunner: DatabaseTransactionRunner,
    private val workoutSessionRepository: WorkoutSessionRepository,
    private val personalRecordRepository: PersonalRecordRepository,
    private val idGenerator: IdGenerator,
    private val clockProvider: ClockProvider,
) {

    fun evaluateSets(exercises: List<EditableHistoryExerciseInput>): HistoryEditEvaluation {
        var totalValid = 0
        var incomplete = 0
        var empty = 0
        var completedEx = 0
        var skippedEx = 0

        exercises.forEach { exercise ->
            var validForExercise = 0
            exercise.sets.forEach { set ->
                when (
                    SetInputValidator.validateValues(
                        exerciseType = exercise.exerciseTypeSnapshot,
                        bodyweightMode = set.bodyweightMode,
                        weightMg = set.weightMg,
                        reps = set.reps,
                        durationSeconds = set.durationSeconds,
                    )
                ) {
                    SetValidationResult.Valid -> {
                        validForExercise++
                        totalValid++
                    }
                    is SetValidationResult.Incomplete -> incomplete++
                    SetValidationResult.Empty -> empty++
                }
            }
            if (validForExercise > 0) completedEx++ else skippedEx++
        }

        return HistoryEditEvaluation(
            totalValidSetCount = totalValid,
            incompleteSetCount = incomplete,
            emptySetCount = empty,
            completedExerciseCount = completedEx,
            skippedExerciseCount = skippedEx,
        )
    }

    suspend operator fun invoke(command: HistoryEditCommand): EngineResult<WorkoutSession> {
        val evaluation = evaluateSets(command.exercises)
        if (!evaluation.canSave) {
            return EngineResult.Error(
                "A workout must have at least one valid set to save changes.",
            )
        }

        return transactionRunner.runInTransaction {
            val existing = workoutSessionRepository.getById(command.sessionId)
                ?: return@runInTransaction EngineResult.Error("Workout session not found.")

            val now = clockProvider.nowEpochMs()
            val zoneId = HistoryDateTimeValidator.resolveSessionZoneId(existing)
            val dateTimeResult = HistoryDateTimeValidator.validateAndBuild(
                date = command.date,
                startTime = command.startTime,
                endTime = command.endTime,
                endsNextDay = command.endsNextDay,
                zoneId = zoneId,
                nowEpochMs = now,
            )

            val validDateTime = when (dateTimeResult) {
                is DateTimeValidationResult.Invalid -> {
                    return@runInTransaction EngineResult.Error(dateTimeResult.message)
                }
                is DateTimeValidationResult.Valid -> dateTimeResult
            }

            val existingOrdered = existing.exercises.sortedBy { it.position }
            val commandOrderedIds = command.exercises.map { it.sessionExerciseId }
            val existingOrderedIds = existingOrdered.map { it.id }
            if (commandOrderedIds != existingOrderedIds) {
                return@runInTransaction EngineResult.Error(
                    "Exercise structure is locked and cannot be added, removed, or replaced.",
                )
            }

            val inputById = command.exercises.associateBy { it.sessionExerciseId }
            val updatedExercises = existingOrdered.map { existingEx ->
                val inputEx = requireNotNull(inputById[existingEx.id])
                val validSets = inputEx.sets
                    .filter { set ->
                        SetInputValidator.validateValues(
                            exerciseType = existingEx.exerciseTypeSnapshot,
                            bodyweightMode = set.bodyweightMode,
                            weightMg = set.weightMg,
                            reps = set.reps,
                            durationSeconds = set.durationSeconds,
                        ) is SetValidationResult.Valid
                    }
                    .mapIndexed { setIdx, set ->
                        val effectiveMode = if (existingEx.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT) {
                            set.bodyweightMode ?: BodyweightMode.REPS_ONLY
                        } else {
                            null
                        }
                        val effectiveWeight = when {
                            existingEx.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT &&
                                effectiveMode == BodyweightMode.REPS_ONLY -> null
                            else -> set.weightMg
                        }
                        WorkoutSet(
                            id = set.id.ifBlank { idGenerator.nextId() },
                            sessionExerciseId = existingEx.id,
                            position = setIdx,
                            status = WorkoutSetStatus.COMPLETED,
                            bodyweightMode = effectiveMode,
                            weightMg = effectiveWeight,
                            reps = if (existingEx.exerciseTypeSnapshot == ExerciseType.DURATION) null else set.reps,
                            durationSeconds = if (existingEx.exerciseTypeSnapshot == ExerciseType.DURATION) {
                                set.durationSeconds
                            } else {
                                null
                            },
                            createdAtEpochMs = if (set.createdAtEpochMs > 0L) set.createdAtEpochMs else now,
                            updatedAtEpochMs = now,
                        )
                    }

                existingEx.copy(
                    status = WorkoutCalculations.deriveExerciseStatus(validSets.size),
                    sets = validSets,
                )
            }

            val updatedSession = existing.copy(
                startedAtEpochMs = validDateTime.startedAtEpochMs,
                endedAtEpochMs = validDateTime.endedAtEpochMs,
                // PRD §5.14: Active Duration is stored separately and unchanged by date/time edits.
                activeDurationSeconds = existing.activeDurationSeconds,
                timezoneId = validDateTime.timezoneId,
                utcOffsetSeconds = validDateTime.utcOffsetSeconds,
                note = command.note.trim().take(WorkoutSessionEngine.MAX_NOTE_LENGTH),
                exercises = updatedExercises,
            )

            workoutSessionRepository.updateSession(updatedSession)

            // Silently rebuild PersonalRecordProjection rows for every affected exercise (PRD §5.9, §5.13; TA §6).
            val affectedExerciseIds = updatedSession.exercises.mapNotNull { it.exerciseId }.toSet()
            if (affectedExerciseIds.isNotEmpty()) {
                val allSessions = workoutSessionRepository.getAll()
                val rebuilt = PersonalRecordCalculator.rebuildAll(
                    sessions = allSessions,
                    idGenerator = idGenerator,
                    targetExerciseIds = affectedExerciseIds,
                )
                affectedExerciseIds.forEach { exerciseId ->
                    personalRecordRepository.replaceForExercise(
                        exerciseId = exerciseId,
                        projections = rebuilt.projectionsByExercise[exerciseId].orEmpty(),
                    )
                }
            }

            EngineResult.Success(updatedSession)
        }
    }
}
