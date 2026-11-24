package com.cycoel.gymtracker.domain.workout

import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure domain calculations for volume, active duration, rest timer remaining seconds,
 * exercise completion status, and previous-performance display formatting (PRD §5.4–5.12; TA §6–7).
 */
object WorkoutCalculations {

    /**
     * Canonical set volume in milligram-reps (Long):
     * - WEIGHTED: weightMg * reps
     * - BODYWEIGHT + ADDED_WEIGHT: weightMg * reps
     * - BODYWEIGHT + REPS_ONLY / ASSISTED_WEIGHT: 0 (not eligible)
     * - DURATION (even with additional weight): 0 (not eligible)
     */
    fun calculateSetVolumeMgReps(
        exerciseType: ExerciseType,
        bodyweightMode: BodyweightMode?,
        weightMg: Long?,
        reps: Int?,
    ): Long {
        if (weightMg == null || reps == null || reps <= 0 || weightMg < 0L) return 0L
        return when (exerciseType) {
            ExerciseType.WEIGHTED -> weightMg * reps.toLong()
            ExerciseType.BODYWEIGHT -> {
                if (bodyweightMode == BodyweightMode.ADDED_WEIGHT && weightMg > 0L) {
                    weightMg * reps.toLong()
                } else {
                    0L
                }
            }
            ExerciseType.DURATION -> 0L
        }
    }

    fun calculateSetVolumeMgReps(
        exerciseType: ExerciseType,
        set: WorkoutSet,
    ): Long = calculateSetVolumeMgReps(
        exerciseType = exerciseType,
        bodyweightMode = set.bodyweightMode,
        weightMg = set.weightMg,
        reps = set.reps,
    )

    fun calculateExerciseVolumeMgReps(exercise: WorkoutSessionExercise): Long =
        exercise.sets.sumOf { set ->
            calculateSetVolumeMgReps(exercise.exerciseTypeSnapshot, set)
        }

    fun calculateSessionVolumeMgReps(session: WorkoutSession): Long =
        session.exercises.sumOf { calculateExerciseVolumeMgReps(it) }

    fun calculateSessionTotalReps(session: WorkoutSession): Int =
        session.exercises.sumOf { exercise ->
            exercise.sets.sumOf { it.reps ?: 0 }
        }

    fun calculateSessionTotalValidSets(session: WorkoutSession): Int =
        session.exercises.sumOf { it.sets.size }

    fun deriveExerciseStatus(validSetCount: Int): SessionExerciseStatus =
        if (validSetCount > 0) SessionExerciseStatus.COMPLETED else SessionExerciseStatus.SKIPPED

    /**
     * Converts canonical volume (milligram-reps) into display unit (kg or lb) with up to 2 decimal places.
     */
    fun formatVolume(volumeMgReps: Long, unit: WeightUnit): String {
        if (volumeMgReps <= 0L) return "0 ${SetInputValidator.unitLabel(unit)}"
        val display = WeightConverter.mgToDisplay(volumeMgReps, unit).stripTrailingZeros()
        val formatted = if (display.scale() <= 0) {
            formatWithThousandsSeparators(display.toBigInteger().toString())
        } else {
            val scaled = display.setScale(display.scale().coerceAtMost(2), RoundingMode.HALF_UP)
                .stripTrailingZeros()
            val plain = scaled.toPlainString()
            val intPart = plain.substringBefore('.')
            val fracPart = plain.substringAfter('.', missingDelimiterValue = "")
            if (fracPart.isEmpty()) {
                formatWithThousandsSeparators(intPart)
            } else {
                "${formatWithThousandsSeparators(intPart)}.$fracPart"
            }
        }
        return "$formatted ${SetInputValidator.unitLabel(unit)}"
    }

    private fun formatWithThousandsSeparators(digits: String): String {
        val negative = digits.startsWith("-")
        val body = if (negative) digits.substring(1) else digits
        if (body.length <= 3) return digits
        val sb = StringBuilder()
        body.reversed().forEachIndexed { idx, ch ->
            if (idx > 0 && idx % 3 == 0) sb.append(',')
            sb.append(ch)
        }
        return (if (negative) "-" else "") + sb.reverse().toString()
    }

    /**
     * Computes live Active Duration in seconds from persisted accumulator + active segment start.
     * Pause intervals are strictly excluded (PRD §5.7).
     */
    fun computeActiveDurationSeconds(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): Long {
        if (draft.workoutState == WorkoutDraftState.PAUSED) {
            return draft.activeDurationSeconds.coerceAtLeast(0L)
        }
        val segmentStart = draft.activeSegmentStartedAtEpochMs ?: return draft.activeDurationSeconds.coerceAtLeast(0L)
        val deltaSeconds = ((nowEpochMs - segmentStart).coerceAtLeast(0L)) / 1000L
        return (draft.activeDurationSeconds + deltaSeconds).coerceAtLeast(0L)
    }

    /**
     * Computes live Rest Timer remaining seconds from persisted deadline/pause metadata (TA §7).
     * UI countdown is purely derived from this calculation.
     */
    fun computeRestTimerRemainingSeconds(
        draft: ActiveWorkoutDraft,
        nowEpochMs: Long,
    ): Int = when (draft.timerStatus) {
        RestTimerStatus.IDLE -> draft.timerDurationSeconds.coerceAtLeast(0)
        RestTimerStatus.FINISHED -> 0
        RestTimerStatus.PAUSED -> (draft.timerRemainingSecondsAtPause ?: 0).coerceAtLeast(0)
        RestTimerStatus.RUNNING -> {
            val dueAt = draft.timerDueAtEpochMs ?: return 0
            val remainingMs = (dueAt - nowEpochMs).coerceAtLeast(0L)
            if (remainingMs == 0L) 0 else ((remainingMs + 999L) / 1000L).toInt()
        }
    }

    /**
     * Formats a single saved set for Workout Summary & Previous Performance display.
     */
    fun formatSetSummary(
        exerciseType: ExerciseType,
        set: WorkoutSet,
        unit: WeightUnit,
    ): String {
        val unitText = SetInputValidator.unitLabel(unit)
        return when (exerciseType) {
            ExerciseType.WEIGHTED -> {
                val weightText = set.weightMg?.let { SetInputValidator.formatWeightValue(it, unit) } ?: "0"
                val repsText = set.reps?.toString() ?: "0"
                "$weightText $unitText × $repsText"
            }
            ExerciseType.BODYWEIGHT -> {
                val repsText = set.reps?.toString() ?: "0"
                when (set.bodyweightMode ?: BodyweightMode.REPS_ONLY) {
                    BodyweightMode.REPS_ONLY -> "$repsText reps"
                    BodyweightMode.ADDED_WEIGHT -> {
                        val w = set.weightMg?.let { SetInputValidator.formatWeightValue(it, unit) } ?: "0"
                        "+$w $unitText × $repsText"
                    }
                    BodyweightMode.ASSISTED_WEIGHT -> {
                        val w = set.weightMg?.let { SetInputValidator.formatWeightValue(it, unit) } ?: "0"
                        "-$w $unitText × $repsText"
                    }
                }
            }
            ExerciseType.DURATION -> {
                val durText = SetInputValidator.formatDurationMmSs(set.durationSeconds ?: 0)
                val addWeight = set.weightMg?.takeIf { it > 0L }?.let {
                    " (+${SetInputValidator.formatWeightValue(it, unit)} $unitText)"
                }.orEmpty()
                "$durText$addWeight"
            }
        }
    }

    /**
     * Formats Previous Performance subtitle shown under an exercise header during an active workout
     * (PRD §5.4; Figma Screen 1: "Previous: 80 kg × 8 · 80 kg × 8 · 82.5 kg × 6").
     */
    fun formatPreviousPerformance(
        previous: WorkoutSessionExercise?,
        unit: WeightUnit,
    ): String? {
        if (previous == null || previous.sets.isEmpty()) return null
        val formattedSets = previous.sets.sortedBy { it.position }.map { set ->
            formatSetSummary(previous.exerciseTypeSnapshot, set, unit)
        }
        return "Previous: ${formattedSets.joinToString(" · ")}"
    }

    fun formatDisplayWeightWithUnit(weightMg: Long, unit: WeightUnit): String =
        "${SetInputValidator.formatWeightValue(weightMg, unit)} ${SetInputValidator.unitLabel(unit)}"

    @Suppress("unused")
    fun bigDecimalZero(): BigDecimal = BigDecimal.ZERO
}
