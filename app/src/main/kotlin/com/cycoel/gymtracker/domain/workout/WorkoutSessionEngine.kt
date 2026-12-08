package com.cycoel.gymtracker.domain.workout

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.domain.model.ActiveDraftExercise
import com.cycoel.gymtracker.domain.model.ActiveDraftSet
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import java.time.Instant
import java.time.ZoneId

sealed interface EngineResult<out T> {
    data class Success<T>(val value: T) : EngineResult<T>
    data class Error(val message: String) : EngineResult<Nothing>
}

data class DeletedSetSnapshot(
    val draftExerciseId: String,
    val set: ActiveDraftSet,
    val originalPosition: Int,
)

data class DeleteSetOutcome(
    val updatedDraft: ActiveWorkoutDraft,
    val deleted: DeletedSetSnapshot,
)

sealed interface StartTimerOutcome {
    data class Started(val updatedDraft: ActiveWorkoutDraft) : StartTimerOutcome
    data class AlreadyRunning(val requestedDurationSeconds: Int) : StartTimerOutcome
    data class Rejected(val reason: String) : StartTimerOutcome
}

data class FinishEvaluation(
    val totalValidSetCount: Int,
    val autoCompletedValidCount: Int,
    val incompleteSetCount: Int,
    val emptySetCount: Int,
    val completedExerciseCount: Int,
    val skippedExerciseCount: Int,
) {
    val canSave: Boolean get() = totalValidSetCount > 0
    val ignoredRowCount: Int get() = incompleteSetCount + emptySetCount
}

/**
 * Pure domain state machine for Milestone 3 Workout Engine (PRD §5.4–§5.8; TA §4.9, §6, §7).
 *
 * Enforces:
 * - Plan snapshot isolation on start (active plans only; archived/deleted plans rejected;
 *   deleted tombstone exercises inside an active plan still run via their snapshot).
 * - Read-only lock while PAUSED (no set mutation/completion/add/delete until Resume).
 * - Editing a completed set preserves completion status and does NOT reset the Rest Timer.
 * - Deleting a set does NOT affect the Rest Timer and captures an Undo snapshot.
 * - Complete Set validates required fields and auto-starts the Rest Timer.
 * - Pause freezes Active Duration and pauses Rest Timer with remaining seconds saved.
 * - Resume restarts Active Duration accumulation and resumes Rest Timer from saved remainder.
 * - Finish/Save auto-completes valid uncompleted sets, ignores empty/incomplete sets only
 *   after warning/confirmation, rejects sessions with 0 valid sets, and derives exercise
 *   COMPLETED/SKIPPED status strictly from valid set presence.
 */
object WorkoutSessionEngine {

    const val MAX_NOTE_LENGTH = 1_000
    const val MIN_REST_DURATION_SECONDS = 5
    const val MAX_REST_DURATION_SECONDS = 3_600
    val REST_TIMER_PRESETS_SECONDS: List<Int> = listOf(30, 60, 90, 120, 180, 300)

    fun startSessionFromPlan(
        plan: WorkoutPlan,
        defaultRestDurationSeconds: Int,
        nowEpochMs: Long,
        zoneId: ZoneId,
        idGenerator: IdGenerator,
    ): EngineResult<ActiveWorkoutDraft> {
        if (plan.lifecycle != EntityLifecycle.ACTIVE) {
            return EngineResult.Error("Archived or deleted plans cannot start a new workout.")
        }
        if (plan.exercises.isEmpty()) {
            return EngineResult.Error("A workout plan must contain at least one exercise.")
        }

        val utcOffsetSeconds = zoneId.rules.getOffset(Instant.ofEpochMilli(nowEpochMs)).totalSeconds
        val safeRestSeconds = defaultRestDurationSeconds.coerceIn(
            MIN_REST_DURATION_SECONDS,
            MAX_REST_DURATION_SECONDS,
        )

        val draftExercises = plan.exercises
            .sortedBy { it.position }
            .mapIndexed { index, planItem ->
                val exercise = planItem.exercise
                val exerciseName = exercise?.name ?: "Deleted Exercise"
                val exerciseType = exercise?.type ?: ExerciseType.WEIGHTED
                val draftExerciseId = idGenerator.nextId()
                val initialSet = ActiveDraftSet(
                    id = idGenerator.nextId(),
                    draftExerciseId = draftExerciseId,
                    position = 0,
                    isCompleted = false,
                    bodyweightMode = if (exerciseType == ExerciseType.BODYWEIGHT) {
                        BodyweightMode.REPS_ONLY
                    } else {
                        null
                    },
                    weightMg = null,
                    reps = null,
                    durationSeconds = null,
                    createdAtEpochMs = nowEpochMs,
                    updatedAtEpochMs = nowEpochMs,
                )
                ActiveDraftExercise(
                    id = draftExerciseId,
                    exerciseId = planItem.exerciseId,
                    exerciseNameSnapshot = exerciseName,
                    exerciseTypeSnapshot = exerciseType,
                    position = index,
                    sets = listOf(initialSet),
                )
            }

        return EngineResult.Success(
            ActiveWorkoutDraft(
                draftUuid = idGenerator.nextId(),
                planId = plan.id,
                planNameSnapshot = plan.name,
                startedAtEpochMs = nowEpochMs,
                timezoneId = zoneId.id,
                utcOffsetSeconds = utcOffsetSeconds,
                activeDurationSeconds = 0L,
                activeSegmentStartedAtEpochMs = nowEpochMs,
                note = "",
                workoutState = WorkoutDraftState.ACTIVE,
                timerStatus = RestTimerStatus.IDLE,
                timerDurationSeconds = safeRestSeconds,
                timerStartedAtEpochMs = null,
                timerDueAtEpochMs = null,
                timerRemainingSecondsAtPause = null,
                updatedAtEpochMs = nowEpochMs,
                exercises = draftExercises,
            ),
        )
    }

    fun addSet(
        draft: ActiveWorkoutDraft,
        draftExerciseId: String,
        nowEpochMs: Long,
        idGenerator: IdGenerator,
        copyPreviousValues: Boolean = true,
    ): EngineResult<ActiveWorkoutDraft> {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) {
            return EngineResult.Error("Resume workout before editing sets.")
        }
        val targetIndex = draft.exercises.indexOfFirst { it.id == draftExerciseId }
        if (targetIndex < 0) {
            return EngineResult.Error("Exercise not found in active workout.")
        }

        val targetExercise = draft.exercises[targetIndex]
        val previousSet = targetExercise.sets.lastOrNull()
        val previousMode = previousSet?.bodyweightMode
        val resolvedBodyweightMode = if (targetExercise.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT) {
            previousMode ?: BodyweightMode.REPS_ONLY
        } else {
            null
        }
        val copiedWeightMg = if (copyPreviousValues && previousSet != null) {
            if (targetExercise.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT &&
                resolvedBodyweightMode == BodyweightMode.REPS_ONLY
            ) {
                null
            } else {
                previousSet.weightMg
            }
        } else {
            null
        }
        val copiedReps = if (copyPreviousValues &&
            previousSet != null &&
            targetExercise.exerciseTypeSnapshot != ExerciseType.DURATION
        ) {
            previousSet.reps
        } else {
            null
        }
        val copiedDuration = if (copyPreviousValues &&
            previousSet != null &&
            targetExercise.exerciseTypeSnapshot == ExerciseType.DURATION
        ) {
            previousSet.durationSeconds
        } else {
            null
        }

        val newSet = ActiveDraftSet(
            id = idGenerator.nextId(),
            draftExerciseId = targetExercise.id,
            position = targetExercise.sets.size,
            isCompleted = false,
            bodyweightMode = resolvedBodyweightMode,
            weightMg = copiedWeightMg,
            reps = copiedReps,
            durationSeconds = copiedDuration,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
        )

        val updatedExercises = draft.exercises.toMutableList()
        updatedExercises[targetIndex] = targetExercise.copy(
            sets = renumberSets(targetExercise.sets + newSet),
        )
        return EngineResult.Success(
            draft.copy(
                exercises = updatedExercises,
                updatedAtEpochMs = nowEpochMs,
            ),
        )
    }

    /**
     * Updates a set's values.
     * PRD §5.4: Editing a completed set does NOT change its completed status and does NOT reset the Rest Timer.
     */
    fun updateSet(
        draft: ActiveWorkoutDraft,
        draftExerciseId: String,
        setId: String,
        bodyweightMode: BodyweightMode? = null,
        updateBodyweightMode: Boolean = false,
        weightMg: Long? = null,
        updateWeightMg: Boolean = false,
        reps: Int? = null,
        updateReps: Boolean = false,
        durationSeconds: Int? = null,
        updateDurationSeconds: Boolean = false,
        nowEpochMs: Long,
    ): EngineResult<ActiveWorkoutDraft> {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) {
            return EngineResult.Error("Resume workout before editing sets.")
        }
        val exIndex = draft.exercises.indexOfFirst { it.id == draftExerciseId }
        if (exIndex < 0) return EngineResult.Error("Exercise not found in active workout.")

        val exercise = draft.exercises[exIndex]
        val setIndex = exercise.sets.indexOfFirst { it.id == setId }
        if (setIndex < 0) return EngineResult.Error("Set not found.")

        val existing = exercise.sets[setIndex]
        val newMode = if (updateBodyweightMode && exercise.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT) {
            bodyweightMode ?: BodyweightMode.REPS_ONLY
        } else {
            existing.bodyweightMode
        }

        // Clearing weight automatically when switching Bodyweight set to REPS_ONLY.
        val resolvedWeightMg = when {
            exercise.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT && newMode == BodyweightMode.REPS_ONLY -> null
            updateWeightMg -> weightMg
            else -> existing.weightMg
        }

        val updatedSet = existing.copy(
            bodyweightMode = newMode,
            weightMg = resolvedWeightMg,
            reps = if (updateReps) reps else existing.reps,
            durationSeconds = if (updateDurationSeconds) durationSeconds else existing.durationSeconds,
            updatedAtEpochMs = nowEpochMs,
            // Explicitly preserve isCompleted!
            isCompleted = existing.isCompleted,
        )

        val updatedSets = exercise.sets.toMutableList().apply { this[setIndex] = updatedSet }
        val updatedExercises = draft.exercises.toMutableList().apply {
            this[exIndex] = exercise.copy(sets = updatedSets)
        }

        return EngineResult.Success(
            draft.copy(
                exercises = updatedExercises,
                updatedAtEpochMs = nowEpochMs,
            ),
        )
    }

    /**
     * Marks a set as Completed after verifying required fields are valid,
     * and auto-starts the global Rest Timer (PRD §5.4, §5.6).
     * If already completed, un-completes the checkmark without touching the timer.
     */
    fun toggleCompleteSet(
        draft: ActiveWorkoutDraft,
        draftExerciseId: String,
        setId: String,
        defaultRestDurationSeconds: Int,
        nowEpochMs: Long,
        autoStartRestTimer: Boolean = true,
    ): EngineResult<Pair<ActiveWorkoutDraft, Boolean>> {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) {
            return EngineResult.Error("Resume workout before completing sets.")
        }
        val exIndex = draft.exercises.indexOfFirst { it.id == draftExerciseId }
        if (exIndex < 0) return EngineResult.Error("Exercise not found in active workout.")

        val exercise = draft.exercises[exIndex]
        val setIndex = exercise.sets.indexOfFirst { it.id == setId }
        if (setIndex < 0) return EngineResult.Error("Set not found.")

        val existing = exercise.sets[setIndex]
        if (existing.isCompleted) {
            val updatedSets = exercise.sets.toMutableList().apply {
                this[setIndex] = existing.copy(isCompleted = false, updatedAtEpochMs = nowEpochMs)
            }
            val updatedExercises = draft.exercises.toMutableList().apply {
                this[exIndex] = exercise.copy(sets = updatedSets)
            }
            return EngineResult.Success(
                draft.copy(exercises = updatedExercises, updatedAtEpochMs = nowEpochMs) to false,
            )
        }

        when (val validation = SetInputValidator.validate(existing, exercise.exerciseTypeSnapshot)) {
            SetValidationResult.Empty -> {
                return EngineResult.Error("Fill in the required fields before completing this set.")
            }
            is SetValidationResult.Incomplete -> {
                return EngineResult.Error(validation.reason)
            }
            SetValidationResult.Valid -> Unit
        }

        val updatedSets = exercise.sets.toMutableList().apply {
            this[setIndex] = existing.copy(isCompleted = true, updatedAtEpochMs = nowEpochMs)
        }
        val updatedExercises = draft.exercises.toMutableList().apply {
            this[exIndex] = exercise.copy(sets = updatedSets)
        }

        if (!autoStartRestTimer) {
            return EngineResult.Success(
                draft.copy(exercises = updatedExercises, updatedAtEpochMs = nowEpochMs) to false,
            )
        }

        val timerSeconds = draft.timerDurationSeconds
            .takeIf { it in MIN_REST_DURATION_SECONDS..MAX_REST_DURATION_SECONDS }
            ?: defaultRestDurationSeconds.coerceIn(MIN_REST_DURATION_SECONDS, MAX_REST_DURATION_SECONDS)

        val updatedDraft = draft.copy(
            exercises = updatedExercises,
            timerStatus = RestTimerStatus.RUNNING,
            timerDurationSeconds = timerSeconds,
            timerStartedAtEpochMs = nowEpochMs,
            timerDueAtEpochMs = nowEpochMs + timerSeconds * 1000L,
            timerRemainingSecondsAtPause = null,
            updatedAtEpochMs = nowEpochMs,
        )
        return EngineResult.Success(updatedDraft to true)
    }

    /**
     * Deletes a set immediately without affecting the Rest Timer and returns an Undo snapshot (PRD §5.4).
     */
    fun deleteSet(
        draft: ActiveWorkoutDraft,
        draftExerciseId: String,
        setId: String,
        nowEpochMs: Long,
    ): EngineResult<DeleteSetOutcome> {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) {
            return EngineResult.Error("Resume workout before deleting sets.")
        }
        val exIndex = draft.exercises.indexOfFirst { it.id == draftExerciseId }
        if (exIndex < 0) return EngineResult.Error("Exercise not found in active workout.")

        val exercise = draft.exercises[exIndex]
        val setIndex = exercise.sets.indexOfFirst { it.id == setId }
        if (setIndex < 0) return EngineResult.Error("Set not found.")

        val removed = exercise.sets[setIndex]
        val remaining = renumberSets(exercise.sets.filterNot { it.id == setId })
        val updatedExercises = draft.exercises.toMutableList().apply {
            this[exIndex] = exercise.copy(sets = remaining)
        }

        return EngineResult.Success(
            DeleteSetOutcome(
                updatedDraft = draft.copy(
                    exercises = updatedExercises,
                    updatedAtEpochMs = nowEpochMs,
                ),
                deleted = DeletedSetSnapshot(
                    draftExerciseId = draftExerciseId,
                    set = removed,
                    originalPosition = setIndex,
                ),
            ),
        )
    }

    fun restoreDeletedSet(
        draft: ActiveWorkoutDraft,
        snapshot: DeletedSetSnapshot,
        nowEpochMs: Long,
    ): EngineResult<ActiveWorkoutDraft> {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) {
            return EngineResult.Error("Resume workout before restoring sets.")
        }
        val exIndex = draft.exercises.indexOfFirst { it.id == snapshot.draftExerciseId }
        if (exIndex < 0) return EngineResult.Error("Exercise not found.")

        val exercise = draft.exercises[exIndex]
        if (exercise.sets.any { it.id == snapshot.set.id }) {
            return EngineResult.Success(draft)
        }

        val mutable = exercise.sets.toMutableList()
        val insertAt = snapshot.originalPosition.coerceIn(0, mutable.size)
        mutable.add(insertAt, snapshot.set.copy(updatedAtEpochMs = nowEpochMs))

        val updatedExercises = draft.exercises.toMutableList().apply {
            this[exIndex] = exercise.copy(sets = renumberSets(mutable))
        }
        return EngineResult.Success(
            draft.copy(exercises = updatedExercises, updatedAtEpochMs = nowEpochMs),
        )
    }

    fun updateNote(
        draft: ActiveWorkoutDraft,
        rawNote: String,
        nowEpochMs: Long,
    ): EngineResult<ActiveWorkoutDraft> {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) {
            return EngineResult.Error("Resume workout before editing workout note.")
        }
        val clipped = rawNote.take(MAX_NOTE_LENGTH)
        return EngineResult.Success(
            draft.copy(note = clipped, updatedAtEpochMs = nowEpochMs),
        )
    }

    /**
     * Pauses workout: freezes Active Duration, locks editing (read-only),
     * and pauses any running Rest Timer saving remaining seconds (PRD §5.6, §5.7).
     */
    fun pauseWorkout(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft {
        if (draft.workoutState == WorkoutDraftState.PAUSED) return draft

        val accumulatedActive = WorkoutCalculations.computeActiveDurationSeconds(draft, nowEpochMs)
        val (newTimerStatus, newRemainingAtPause) = when (draft.timerStatus) {
            RestTimerStatus.RUNNING -> {
                val remaining = WorkoutCalculations.computeRestTimerRemainingSeconds(draft, nowEpochMs)
                if (remaining > 0) {
                    RestTimerStatus.PAUSED to remaining
                } else {
                    RestTimerStatus.FINISHED to null
                }
            }
            RestTimerStatus.PAUSED -> RestTimerStatus.PAUSED to draft.timerRemainingSecondsAtPause
            RestTimerStatus.IDLE -> RestTimerStatus.IDLE to null
            RestTimerStatus.FINISHED -> RestTimerStatus.FINISHED to null
        }

        return draft.copy(
            workoutState = WorkoutDraftState.PAUSED,
            activeDurationSeconds = accumulatedActive,
            activeSegmentStartedAtEpochMs = null,
            timerStatus = newTimerStatus,
            timerDueAtEpochMs = null,
            timerRemainingSecondsAtPause = newRemainingAtPause,
            updatedAtEpochMs = nowEpochMs,
        )
    }

    /**
     * Resumes workout: starts a new active duration segment and resumes any paused Rest Timer (PRD §5.6, §5.7).
     */
    fun resumeWorkout(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft {
        if (draft.workoutState == WorkoutDraftState.ACTIVE) return draft

        val shouldResumeTimer = draft.timerStatus == RestTimerStatus.PAUSED &&
            (draft.timerRemainingSecondsAtPause ?: 0) > 0

        return if (shouldResumeTimer) {
            val remaining = draft.timerRemainingSecondsAtPause!!
            draft.copy(
                workoutState = WorkoutDraftState.ACTIVE,
                activeSegmentStartedAtEpochMs = nowEpochMs,
                timerStatus = RestTimerStatus.RUNNING,
                timerStartedAtEpochMs = nowEpochMs,
                timerDueAtEpochMs = nowEpochMs + remaining * 1000L,
                timerRemainingSecondsAtPause = null,
                updatedAtEpochMs = nowEpochMs,
            )
        } else {
            draft.copy(
                workoutState = WorkoutDraftState.ACTIVE,
                activeSegmentStartedAtEpochMs = nowEpochMs,
                updatedAtEpochMs = nowEpochMs,
            )
        }
    }

    // ── Rest Timer Transitions (PRD §5.6; TA §7) ─────────────────────────────

    fun startRestTimer(
        draft: ActiveWorkoutDraft,
        durationSeconds: Int,
        nowEpochMs: Long,
        forceRestart: Boolean = false,
    ): StartTimerOutcome {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) {
            return StartTimerOutcome.Rejected("Resume workout before starting the rest timer.")
        }
        val clamped = durationSeconds.coerceIn(MIN_REST_DURATION_SECONDS, MAX_REST_DURATION_SECONDS)
        val stillRunning = draft.timerStatus == RestTimerStatus.RUNNING &&
            WorkoutCalculations.computeRestTimerRemainingSeconds(draft, nowEpochMs) > 0

        if (stillRunning && !forceRestart) {
            return StartTimerOutcome.AlreadyRunning(clamped)
        }

        return StartTimerOutcome.Started(
            draft.copy(
                timerStatus = RestTimerStatus.RUNNING,
                timerDurationSeconds = clamped,
                timerStartedAtEpochMs = nowEpochMs,
                timerDueAtEpochMs = nowEpochMs + clamped * 1000L,
                timerRemainingSecondsAtPause = null,
                updatedAtEpochMs = nowEpochMs,
            ),
        )
    }

    fun pauseRestTimer(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft {
        if (draft.timerStatus != RestTimerStatus.RUNNING) return draft
        val remaining = WorkoutCalculations.computeRestTimerRemainingSeconds(draft, nowEpochMs)
        return if (remaining <= 0) {
            draft.copy(
                timerStatus = RestTimerStatus.FINISHED,
                timerDueAtEpochMs = null,
                timerRemainingSecondsAtPause = null,
                updatedAtEpochMs = nowEpochMs,
            )
        } else {
            draft.copy(
                timerStatus = RestTimerStatus.PAUSED,
                timerDueAtEpochMs = null,
                timerRemainingSecondsAtPause = remaining,
                updatedAtEpochMs = nowEpochMs,
            )
        }
    }

    fun resumeRestTimer(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) return draft
        if (draft.timerStatus != RestTimerStatus.PAUSED) return draft
        val remaining = (draft.timerRemainingSecondsAtPause ?: 0).coerceAtLeast(0)
        if (remaining <= 0) {
            return draft.copy(
                timerStatus = RestTimerStatus.FINISHED,
                timerDueAtEpochMs = null,
                timerRemainingSecondsAtPause = null,
                updatedAtEpochMs = nowEpochMs,
            )
        }
        return draft.copy(
            timerStatus = RestTimerStatus.RUNNING,
            timerStartedAtEpochMs = nowEpochMs,
            timerDueAtEpochMs = nowEpochMs + remaining * 1000L,
            timerRemainingSecondsAtPause = null,
            updatedAtEpochMs = nowEpochMs,
        )
    }

    fun skipRestTimer(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft = draft.copy(
        timerStatus = RestTimerStatus.IDLE,
        timerStartedAtEpochMs = null,
        timerDueAtEpochMs = null,
        timerRemainingSecondsAtPause = null,
        updatedAtEpochMs = nowEpochMs,
    )

    fun resetRestTimer(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft {
        if (draft.workoutState != WorkoutDraftState.ACTIVE) return draft
        val duration = draft.timerDurationSeconds.coerceIn(
            MIN_REST_DURATION_SECONDS,
            MAX_REST_DURATION_SECONDS,
        )
        return draft.copy(
            timerStatus = RestTimerStatus.RUNNING,
            timerStartedAtEpochMs = nowEpochMs,
            timerDueAtEpochMs = nowEpochMs + duration * 1000L,
            timerRemainingSecondsAtPause = null,
            updatedAtEpochMs = nowEpochMs,
        )
    }

    /**
     * Selects a timer duration preset/custom value without disrupting an already-running timer
     * unless [applyImmediately] is true (PRD §5.6).
     */
    fun selectRestTimerDuration(
        draft: ActiveWorkoutDraft,
        durationSeconds: Int,
        applyImmediately: Boolean,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft {
        val clamped = durationSeconds.coerceIn(MIN_REST_DURATION_SECONDS, MAX_REST_DURATION_SECONDS)
        val isRunning = draft.timerStatus == RestTimerStatus.RUNNING &&
            WorkoutCalculations.computeRestTimerRemainingSeconds(draft, nowEpochMs) > 0

        return if (applyImmediately && draft.workoutState == WorkoutDraftState.ACTIVE) {
            draft.copy(
                timerStatus = RestTimerStatus.RUNNING,
                timerDurationSeconds = clamped,
                timerStartedAtEpochMs = nowEpochMs,
                timerDueAtEpochMs = nowEpochMs + clamped * 1000L,
                timerRemainingSecondsAtPause = null,
                updatedAtEpochMs = nowEpochMs,
            )
        } else if (isRunning) {
            // Do not disturb running timer deadline (PRD §5.6).
            draft.copy(
                timerDurationSeconds = clamped,
                updatedAtEpochMs = nowEpochMs,
            )
        } else {
            draft.copy(
                timerDurationSeconds = clamped,
                timerRemainingSecondsAtPause = if (draft.timerStatus == RestTimerStatus.PAUSED) {
                    clamped
                } else {
                    null
                },
                updatedAtEpochMs = nowEpochMs,
            )
        }
    }

    fun markTimerFinishedIfDue(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): ActiveWorkoutDraft {
        if (draft.timerStatus != RestTimerStatus.RUNNING) return draft
        val dueAt = draft.timerDueAtEpochMs ?: return draft
        return if (nowEpochMs >= dueAt) {
            draft.copy(
                timerStatus = RestTimerStatus.FINISHED,
                timerDueAtEpochMs = null,
                timerRemainingSecondsAtPause = null,
                updatedAtEpochMs = nowEpochMs,
            )
        } else {
            draft
        }
    }

    // ── Finish & Final Session Building (PRD §5.4, §5.8; TA §6) ──────────────

    fun evaluateForFinish(draft: ActiveWorkoutDraft): FinishEvaluation {
        var totalValid = 0
        var autoCompletedValid = 0
        var incomplete = 0
        var empty = 0
        var completedExercises = 0
        var skippedExercises = 0

        draft.exercises.forEach { exercise ->
            var validForExercise = 0
            exercise.sets.forEach { set ->
                when (SetInputValidator.validate(set, exercise.exerciseTypeSnapshot)) {
                    SetValidationResult.Valid -> {
                        validForExercise++
                        totalValid++
                        if (!set.isCompleted) autoCompletedValid++
                    }
                    is SetValidationResult.Incomplete -> incomplete++
                    SetValidationResult.Empty -> empty++
                }
            }
            if (validForExercise > 0) completedExercises++ else skippedExercises++
        }

        return FinishEvaluation(
            totalValidSetCount = totalValid,
            autoCompletedValidCount = autoCompletedValid,
            incompleteSetCount = incomplete,
            emptySetCount = empty,
            completedExerciseCount = completedExercises,
            skippedExerciseCount = skippedExercises,
        )
    }

    /**
     * Converts the active draft into an immutable saved [WorkoutSession].
     * - Rejects if 0 valid sets exist (PRD §5.4).
     * - Auto-completes valid uncompleted sets.
     * - Excludes empty/incomplete sets.
     * - Derives COMPLETED/SKIPPED exercise status strictly from valid set count.
     */
    fun buildFinalSession(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
        schemaVersion: Int,
        idGenerator: IdGenerator,
        includeUncompletedValidSets: Boolean = true,
    ): EngineResult<WorkoutSession> {
        val evaluation = evaluateForFinish(draft)
        val effectiveValidCount = if (includeUncompletedValidSets) {
            evaluation.totalValidSetCount
        } else {
            evaluation.totalValidSetCount - evaluation.autoCompletedValidCount
        }
        if (effectiveValidCount <= 0) {
            return EngineResult.Error(
                "Cannot save a workout without at least one valid set. Add a valid set or discard this draft.",
            )
        }

        val sessionId = idGenerator.nextId()
        val finalEndedAt = maxOf(nowEpochMs, draft.startedAtEpochMs)
        val finalActiveDuration = WorkoutCalculations.computeActiveDurationSeconds(draft, finalEndedAt)

        val sessionExercises = draft.exercises
            .sortedBy { it.position }
            .mapIndexed { index, draftExercise ->
                val sessionExerciseId = idGenerator.nextId()
                val validSets = draftExercise.sets
                    .sortedBy { it.position }
                    .filter { set ->
                        (includeUncompletedValidSets || set.isCompleted) &&
                            SetInputValidator.validate(set, draftExercise.exerciseTypeSnapshot) is SetValidationResult.Valid
                    }
                    .mapIndexed { setIndex, draftSet ->
                        val effectiveMode = if (draftExercise.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT) {
                            draftSet.bodyweightMode ?: BodyweightMode.REPS_ONLY
                        } else {
                            null
                        }
                        val effectiveWeight = when {
                            draftExercise.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT &&
                                effectiveMode == BodyweightMode.REPS_ONLY -> null
                            else -> draftSet.weightMg
                        }
                        WorkoutSet(
                            id = idGenerator.nextId(),
                            sessionExerciseId = sessionExerciseId,
                            position = setIndex,
                            status = WorkoutSetStatus.COMPLETED,
                            bodyweightMode = effectiveMode,
                            weightMg = effectiveWeight,
                            reps = if (draftExercise.exerciseTypeSnapshot == ExerciseType.DURATION) null else draftSet.reps,
                            durationSeconds = if (draftExercise.exerciseTypeSnapshot == ExerciseType.DURATION) {
                                draftSet.durationSeconds
                            } else {
                                null
                            },
                            createdAtEpochMs = draftSet.createdAtEpochMs,
                            updatedAtEpochMs = finalEndedAt,
                        )
                    }

                WorkoutSessionExercise(
                    id = sessionExerciseId,
                    sessionId = sessionId,
                    exerciseId = draftExercise.exerciseId,
                    exerciseNameSnapshot = draftExercise.exerciseNameSnapshot,
                    exerciseTypeSnapshot = draftExercise.exerciseTypeSnapshot,
                    position = index,
                    status = WorkoutCalculations.deriveExerciseStatus(validSets.size),
                    sets = validSets,
                )
            }

        return EngineResult.Success(
            WorkoutSession(
                id = sessionId,
                planId = draft.planId,
                planNameSnapshot = draft.planNameSnapshot,
                startedAtEpochMs = draft.startedAtEpochMs,
                endedAtEpochMs = finalEndedAt,
                activeDurationSeconds = finalActiveDuration,
                timezoneId = draft.timezoneId,
                utcOffsetSeconds = draft.utcOffsetSeconds,
                note = draft.note.trim().take(MAX_NOTE_LENGTH),
                savedAtEpochMs = finalEndedAt,
                schemaVersion = schemaVersion,
                exercises = sessionExercises,
            ),
        )
    }

    private fun renumberSets(sets: List<ActiveDraftSet>): List<ActiveDraftSet> =
        sets.mapIndexed { idx, set -> set.copy(position = idx) }
}
