package com.cycoel.gymtracker.domain.workout

import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.domain.model.ActiveDraftSet
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetInputValidatorAndCalculationsTest {

    @Test
    fun weightedValidation_allowsZeroWeight_rejectsNegative_distinguishesEmptyFromZero() {
        val empty = draftSet(weightMg = null, reps = null)
        assertEquals(SetValidationResult.Empty, SetInputValidator.validate(empty, ExerciseType.WEIGHTED))

        val zeroWeight = draftSet(weightMg = 0L, reps = 10)
        assertEquals(SetValidationResult.Valid, SetInputValidator.validate(zeroWeight, ExerciseType.WEIGHTED))

        val negativeWeight = draftSet(weightMg = -1_000_000L, reps = 10)
        assertTrue(SetInputValidator.validate(negativeWeight, ExerciseType.WEIGHTED) is SetValidationResult.Incomplete)

        val missingReps = draftSet(weightMg = 0L, reps = null)
        assertTrue(SetInputValidator.validate(missingReps, ExerciseType.WEIGHTED) is SetValidationResult.Incomplete)
    }

    @Test
    fun bodyweightValidation_enforcesPerSetModeRules() {
        val repsOnlyValid = draftSet(bodyweightMode = BodyweightMode.REPS_ONLY, reps = 12)
        assertEquals(SetValidationResult.Valid, SetInputValidator.validate(repsOnlyValid, ExerciseType.BODYWEIGHT))

        val addedZeroInvalid = draftSet(bodyweightMode = BodyweightMode.ADDED_WEIGHT, weightMg = 0L, reps = 8)
        assertTrue(SetInputValidator.validate(addedZeroInvalid, ExerciseType.BODYWEIGHT) is SetValidationResult.Incomplete)

        val addedPositiveValid = draftSet(bodyweightMode = BodyweightMode.ADDED_WEIGHT, weightMg = WeightConverter.kgToMg(10.0), reps = 8)
        assertEquals(SetValidationResult.Valid, SetInputValidator.validate(addedPositiveValid, ExerciseType.BODYWEIGHT))

        val assistedZeroInvalid = draftSet(bodyweightMode = BodyweightMode.ASSISTED_WEIGHT, weightMg = 0L, reps = 8)
        assertTrue(SetInputValidator.validate(assistedZeroInvalid, ExerciseType.BODYWEIGHT) is SetValidationResult.Incomplete)

        val assistedPositiveValid = draftSet(bodyweightMode = BodyweightMode.ASSISTED_WEIGHT, weightMg = WeightConverter.kgToMg(15.0), reps = 8)
        assertEquals(SetValidationResult.Valid, SetInputValidator.validate(assistedPositiveValid, ExerciseType.BODYWEIGHT))
    }

    @Test
    fun durationValidation_andParsing_enforceMinimumOneSecondAndMmSs() {
        val zeroSec = draftSet(durationSeconds = 0)
        assertTrue(SetInputValidator.validate(zeroSec, ExerciseType.DURATION) is SetValidationResult.Incomplete)

        val oneSec = draftSet(durationSeconds = 1)
        assertEquals(SetValidationResult.Valid, SetInputValidator.validate(oneSec, ExerciseType.DURATION))

        val withOptionalWeight = draftSet(durationSeconds = 60, weightMg = WeightConverter.kgToMg(10.0))
        assertEquals(SetValidationResult.Valid, SetInputValidator.validate(withOptionalWeight, ExerciseType.DURATION))

        assertEquals(DurationParseResult.Valid(90), SetInputValidator.parseDurationSeconds("01:30"))
        assertEquals(DurationParseResult.Valid(45), SetInputValidator.parseDurationSeconds("45"))
        assertTrue(SetInputValidator.parseDurationSeconds("0:00") is DurationParseResult.Invalid)
        assertTrue(SetInputValidator.parseDurationSeconds("1:65") is DurationParseResult.Invalid)
        assertEquals("01:30", SetInputValidator.formatDurationMmSs(90))
    }

    @Test
    fun weightParser_acceptsCommaOrDotAndMaxTwoDecimals() {
        assertEquals(WeightParseResult.Empty, SetInputValidator.parseWeightToMg("  ", WeightUnit.KG))
        assertEquals(WeightParseResult.Valid(0L), SetInputValidator.parseWeightToMg("0", WeightUnit.KG))
        assertEquals(WeightParseResult.Valid(82_500_000L), SetInputValidator.parseWeightToMg("82,5", WeightUnit.KG))
        assertEquals(WeightParseResult.Valid(82_250_000L), SetInputValidator.parseWeightToMg("82.25", WeightUnit.KG))
        assertTrue(SetInputValidator.parseWeightToMg("82.125", WeightUnit.KG) is WeightParseResult.Invalid)
        assertTrue(SetInputValidator.parseWeightToMg("-10", WeightUnit.KG) is WeightParseResult.Invalid)
    }

    @Test
    fun volumeCalculation_matchesPrdEligibilityRules() {
        val w80 = WeightConverter.kgToMg(80.0)
        val w10 = WeightConverter.kgToMg(10.0)

        assertEquals(
            w80 * 8L,
            WorkoutCalculations.calculateSetVolumeMgReps(ExerciseType.WEIGHTED, null, w80, 8),
        )
        assertEquals(
            w10 * 10L,
            WorkoutCalculations.calculateSetVolumeMgReps(ExerciseType.BODYWEIGHT, BodyweightMode.ADDED_WEIGHT, w10, 10),
        )
        assertEquals(
            0L,
            WorkoutCalculations.calculateSetVolumeMgReps(ExerciseType.BODYWEIGHT, BodyweightMode.REPS_ONLY, null, 12),
        )
        assertEquals(
            0L,
            WorkoutCalculations.calculateSetVolumeMgReps(ExerciseType.BODYWEIGHT, BodyweightMode.ASSISTED_WEIGHT, w10, 10),
        )
        assertEquals(
            0L,
            WorkoutCalculations.calculateSetVolumeMgReps(ExerciseType.DURATION, null, w10, null),
        )
        assertEquals("4,250 kg", WorkoutCalculations.formatVolume(4_250_000_000L, WeightUnit.KG))
    }

    @Test
    fun activeDurationAndTimerRemaining_derivedFromPersistedTimestamps() {
        val runningDraft = ActiveWorkoutDraft(
            draftUuid = "d1",
            planId = "p1",
            planNameSnapshot = "Push",
            startedAtEpochMs = 1_000L,
            timezoneId = "UTC",
            utcOffsetSeconds = 0,
            activeDurationSeconds = 120L,
            activeSegmentStartedAtEpochMs = 10_000L,
            note = "",
            workoutState = WorkoutDraftState.ACTIVE,
            timerStatus = RestTimerStatus.RUNNING,
            timerDurationSeconds = 180,
            timerStartedAtEpochMs = 10_000L,
            timerDueAtEpochMs = 190_000L,
            timerRemainingSecondsAtPause = null,
            updatedAtEpochMs = 10_000L,
        )

        assertEquals(150L, WorkoutCalculations.computeActiveDurationSeconds(runningDraft, nowEpochMs = 40_000L))
        assertEquals(150, WorkoutCalculations.computeRestTimerRemainingSeconds(runningDraft, nowEpochMs = 40_000L))
        assertEquals(0, WorkoutCalculations.computeRestTimerRemainingSeconds(runningDraft, nowEpochMs = 200_000L))

        val pausedDraft = runningDraft.copy(
            workoutState = WorkoutDraftState.PAUSED,
            activeDurationSeconds = 150L,
            activeSegmentStartedAtEpochMs = null,
            timerStatus = RestTimerStatus.PAUSED,
            timerDueAtEpochMs = null,
            timerRemainingSecondsAtPause = 75,
        )
        assertEquals(150L, WorkoutCalculations.computeActiveDurationSeconds(pausedDraft, nowEpochMs = 999_000L))
        assertEquals(75, WorkoutCalculations.computeRestTimerRemainingSeconds(pausedDraft, nowEpochMs = 999_000L))
    }

    @Test
    fun previousPerformanceFormatting_coversWeightedBodyweightAndDuration() {
        val weightedPrev = WorkoutSessionExercise(
            id = "se1",
            sessionId = "s1",
            exerciseId = "e1",
            exerciseNameSnapshot = "Bench Press",
            exerciseTypeSnapshot = ExerciseType.WEIGHTED,
            position = 0,
            status = SessionExerciseStatus.COMPLETED,
            sets = listOf(
                WorkoutSet("set1", "se1", 0, weightMg = WeightConverter.kgToMg(80.0), reps = 8, createdAtEpochMs = 1, updatedAtEpochMs = 1),
                WorkoutSet("set2", "se1", 1, weightMg = WeightConverter.kgToMg(82.5), reps = 6, createdAtEpochMs = 1, updatedAtEpochMs = 1),
            ),
        )
        assertEquals(
            "Previous: 80 kg × 8 · 82.5 kg × 6",
            WorkoutCalculations.formatPreviousPerformance(weightedPrev, WeightUnit.KG),
        )

        val bwPrev = WorkoutSessionExercise(
            id = "se2",
            sessionId = "s1",
            exerciseId = "e2",
            exerciseNameSnapshot = "Dips",
            exerciseTypeSnapshot = ExerciseType.BODYWEIGHT,
            position = 1,
            status = SessionExerciseStatus.COMPLETED,
            sets = listOf(
                WorkoutSet("set3", "se2", 0, bodyweightMode = BodyweightMode.REPS_ONLY, reps = 12, createdAtEpochMs = 1, updatedAtEpochMs = 1),
                WorkoutSet("set4", "se2", 1, bodyweightMode = BodyweightMode.ADDED_WEIGHT, weightMg = WeightConverter.kgToMg(10.0), reps = 8, createdAtEpochMs = 1, updatedAtEpochMs = 1),
            ),
        )
        assertEquals(
            "Previous: 12 reps · +10 kg × 8",
            WorkoutCalculations.formatPreviousPerformance(bwPrev, WeightUnit.KG),
        )
    }

    private fun draftSet(
        bodyweightMode: BodyweightMode? = null,
        weightMg: Long? = null,
        reps: Int? = null,
        durationSeconds: Int? = null,
    ) = ActiveDraftSet(
        id = "s1",
        draftExerciseId = "ex1",
        position = 0,
        isCompleted = false,
        bodyweightMode = bodyweightMode,
        weightMg = weightMg,
        reps = reps,
        durationSeconds = durationSeconds,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )
}
