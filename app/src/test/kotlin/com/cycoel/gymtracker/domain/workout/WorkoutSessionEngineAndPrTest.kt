package com.cycoel.gymtracker.domain.workout

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.domain.model.WorkoutPlanExercise
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSessionEngineAndPrTest {

    private class SeqIdGen : IdGenerator {
        private var n = 0
        override fun nextId(): String = "id_${++n}"
    }

    private fun samplePlan(lifecycle: EntityLifecycle = EntityLifecycle.ACTIVE): WorkoutPlan {
        val bench = Exercise(
            id = "ex_bench",
            name = "Bench Press",
            normalizedName = "bench press",
            type = ExerciseType.WEIGHTED,
            lifecycle = EntityLifecycle.ACTIVE,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
        )
        val dips = Exercise(
            id = "ex_dips",
            name = "Dips",
            normalizedName = "dips",
            type = ExerciseType.BODYWEIGHT,
            lifecycle = EntityLifecycle.DELETED, // Tombstone exercise retained in plan!
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
            deletedAtEpochMs = 200L,
        )
        val plank = Exercise(
            id = "ex_plank",
            name = "Plank",
            normalizedName = "plank",
            type = ExerciseType.DURATION,
            lifecycle = EntityLifecycle.ARCHIVED,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
        )
        return WorkoutPlan(
            id = "plan_1",
            name = "Push Day A",
            lifecycle = lifecycle,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
            exercises = listOf(
                WorkoutPlanExercise("pe1", "plan_1", "ex_bench", 0, 100L, bench),
                WorkoutPlanExercise("pe2", "plan_1", "ex_dips", 1, 100L, dips),
                WorkoutPlanExercise("pe3", "plan_1", "ex_plank", 2, 100L, plank),
            ),
        )
    }

    @Test
    fun startSessionFromPlan_rejectsArchivedOrEmpty_andSnapshotsTombstoneExercises() {
        val idGen = SeqIdGen()
        val archivedResult = WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan(EntityLifecycle.ARCHIVED),
            defaultRestDurationSeconds = 180,
            nowEpochMs = 1_000L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        )
        assertTrue(archivedResult is EngineResult.Error)

        val emptyPlanResult = WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan().copy(exercises = emptyList()),
            defaultRestDurationSeconds = 180,
            nowEpochMs = 1_000L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        )
        assertTrue(emptyPlanResult is EngineResult.Error)

        val ok = WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan(),
            defaultRestDurationSeconds = 180,
            nowEpochMs = 1_000L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        ) as EngineResult.Success

        assertEquals("Push Day A", ok.value.planNameSnapshot)
        assertEquals(3, ok.value.exercises.size)
        assertEquals("Dips", ok.value.exercises[1].exerciseNameSnapshot)
        assertEquals(BodyweightMode.REPS_ONLY, ok.value.exercises[1].sets.single().bodyweightMode)
        assertEquals(WorkoutDraftState.ACTIVE, ok.value.workoutState)
        assertEquals(RestTimerStatus.IDLE, ok.value.timerStatus)
    }

    @Test
    fun completeSet_startsTimer_editingCompletedSetPreservesStateAndTimer_deleteUndoLeavesTimerUntouched() {
        val idGen = SeqIdGen()
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan(),
            defaultRestDurationSeconds = 120,
            nowEpochMs = 10_000L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        ) as EngineResult.Success).value

        val benchEx = draft.exercises[0]
        val set1Id = benchEx.sets[0].id

        // Completing an empty set must fail
        val emptyComplete = WorkoutSessionEngine.toggleCompleteSet(draft, benchEx.id, set1Id, 120, 11_000L)
        assertTrue(emptyComplete is EngineResult.Error)

        // Fill valid values and complete
        draft = (WorkoutSessionEngine.updateSet(
            draft = draft,
            draftExerciseId = benchEx.id,
            setId = set1Id,
            weightMg = WeightConverter.kgToMg(80.0),
            updateWeightMg = true,
            reps = 8,
            updateReps = true,
            nowEpochMs = 12_000L,
        ) as EngineResult.Success).value

        val (completedDraft, startedTimer) = (WorkoutSessionEngine.toggleCompleteSet(
            draft,
            benchEx.id,
            set1Id,
            120,
            15_000L,
        ) as EngineResult.Success).value
        assertTrue(startedTimer)
        assertEquals(RestTimerStatus.RUNNING, completedDraft.timerStatus)
        assertEquals(15_000L + 120_000L, completedDraft.timerDueAtEpochMs)
        assertTrue(completedDraft.exercises[0].sets[0].isCompleted)

        // Editing a completed set MUST NOT clear isCompleted or reset timerDueAtEpochMs
        val editedDraft = (WorkoutSessionEngine.updateSet(
            draft = completedDraft,
            draftExerciseId = benchEx.id,
            setId = set1Id,
            weightMg = WeightConverter.kgToMg(85.0),
            updateWeightMg = true,
            nowEpochMs = 20_000L,
        ) as EngineResult.Success).value
        assertTrue(editedDraft.exercises[0].sets[0].isCompleted)
        assertEquals(15_000L + 120_000L, editedDraft.timerDueAtEpochMs)

        // Delete set leaves timer unaffected and undo restores it cleanly
        val deleteOutcome = (WorkoutSessionEngine.deleteSet(
            editedDraft,
            benchEx.id,
            set1Id,
            25_000L,
        ) as EngineResult.Success).value
        assertEquals(0, deleteOutcome.updatedDraft.exercises[0].sets.size)
        assertEquals(15_000L + 120_000L, deleteOutcome.updatedDraft.timerDueAtEpochMs)

        val restored = (WorkoutSessionEngine.restoreDeletedSet(
            deleteOutcome.updatedDraft,
            deleteOutcome.deleted,
            26_000L,
        ) as EngineResult.Success).value
        assertEquals(1, restored.exercises[0].sets.size)
        assertEquals(WeightConverter.kgToMg(85.0), restored.exercises[0].sets[0].weightMg)
    }

    @Test
    fun pauseAndResume_excludesPausedTime_pausesAndResumesTimer_andLocksMutationsWhilePaused() {
        val idGen = SeqIdGen()
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan(),
            defaultRestDurationSeconds = 90,
            nowEpochMs = 0L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        ) as EngineResult.Success).value

        // Start timer at t=60s (due at t=150s)
        draft = (WorkoutSessionEngine.startRestTimer(draft, 90, nowEpochMs = 60_000L) as StartTimerOutcome.Started).updatedDraft

        // Pause workout at t=100s (active duration = 100s, timer remaining = 50s)
        val paused = WorkoutSessionEngine.pauseWorkout(draft, nowEpochMs = 100_000L)
        assertEquals(WorkoutDraftState.PAUSED, paused.workoutState)
        assertEquals(100L, paused.activeDurationSeconds)
        assertNull(paused.activeSegmentStartedAtEpochMs)
        assertEquals(RestTimerStatus.PAUSED, paused.timerStatus)
        assertEquals(50, paused.timerRemainingSecondsAtPause)

        // Mutations must be rejected while paused
        assertTrue(WorkoutSessionEngine.addSet(paused, paused.exercises[0].id, 200_000L, idGen) is EngineResult.Error)
        assertTrue(WorkoutSessionEngine.updateNote(paused, "blocked", 200_000L) is EngineResult.Error)

        // Resume at t=700s (10 minutes paused MUST be excluded!)
        val resumed = WorkoutSessionEngine.resumeWorkout(paused, nowEpochMs = 700_000L)
        assertEquals(WorkoutDraftState.ACTIVE, resumed.workoutState)
        assertEquals(RestTimerStatus.RUNNING, resumed.timerStatus)
        assertEquals(700_000L + 50_000L, resumed.timerDueAtEpochMs)
        assertEquals(120L, WorkoutCalculations.computeActiveDurationSeconds(resumed, nowEpochMs = 720_000L))
    }

    @Test
    fun restTimer_manualStartWhileRunningSignalsConflict_andSelectingDurationDoesNotDisturbRunning() {
        val idGen = SeqIdGen()
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan(),
            defaultRestDurationSeconds = 180,
            nowEpochMs = 0L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        ) as EngineResult.Success).value

        draft = (WorkoutSessionEngine.startRestTimer(draft, 180, nowEpochMs = 1_000L) as StartTimerOutcome.Started).updatedDraft

        // Starting again while running returns AlreadyRunning conflict
        val conflict = WorkoutSessionEngine.startRestTimer(draft, 90, nowEpochMs = 10_000L, forceRestart = false)
        assertTrue(conflict is StartTimerOutcome.AlreadyRunning)

        // Selecting preset without applyImmediately keeps running deadline unchanged
        val presetSelected = WorkoutSessionEngine.selectRestTimerDuration(
            draft = draft,
            durationSeconds = 90,
            applyImmediately = false,
            nowEpochMs = 10_000L,
        )
        assertEquals(90, presetSelected.timerDurationSeconds)
        assertEquals(1_000L + 180_000L, presetSelected.timerDueAtEpochMs)

        // Finishing at deadline does not auto-restart
        val finished = WorkoutSessionEngine.markTimerFinishedIfDue(presetSelected, nowEpochMs = 181_000L)
        assertEquals(RestTimerStatus.FINISHED, finished.timerStatus)
        assertNull(finished.timerDueAtEpochMs)
    }

    @Test
    fun finishAndPrCalculation_autoCompletesValidRows_ignoresIncomplete_derivesStatus_andHandlesPrTies() {
        val idGen = SeqIdGen()
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan(),
            defaultRestDurationSeconds = 180,
            nowEpochMs = 1_000L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        ) as EngineResult.Success).value

        // Session with 0 valid sets cannot be saved
        val emptyEval = WorkoutSessionEngine.evaluateForFinish(draft)
        assertFalse(emptyEval.canSave)
        assertTrue(WorkoutSessionEngine.buildFinalSession(draft, 5_000L, 1, idGen) is EngineResult.Error)

        // Bench Press: 1 completed valid set + 1 UNCOMPLETED valid set (must auto-complete) + 1 incomplete set (ignored)
        val benchExId = draft.exercises[0].id
        val benchSet1 = draft.exercises[0].sets[0].id
        draft = (WorkoutSessionEngine.updateSet(
            draft, benchExId, benchSet1,
            weightMg = WeightConverter.kgToMg(80.0), updateWeightMg = true,
            reps = 8, updateReps = true, nowEpochMs = 2_000L,
        ) as EngineResult.Success).value
        draft = (WorkoutSessionEngine.toggleCompleteSet(draft, benchExId, benchSet1, 180, 3_000L) as EngineResult.Success).value.first

        draft = (WorkoutSessionEngine.addSet(draft, benchExId, 4_000L, idGen) as EngineResult.Success).value
        val benchSet2 = draft.exercises[0].sets[1].id
        draft = (WorkoutSessionEngine.updateSet(
            draft, benchExId, benchSet2,
            weightMg = WeightConverter.kgToMg(85.0), updateWeightMg = true,
            reps = 6, updateReps = true, nowEpochMs = 5_000L,
        ) as EngineResult.Success).value // intentionally NOT marked completed!

        draft = (WorkoutSessionEngine.addSet(draft, benchExId, 6_000L, idGen, copyPreviousValues = false) as EngineResult.Success).value
        val benchSet3 = draft.exercises[0].sets[2].id
        draft = (WorkoutSessionEngine.updateSet(
            draft, benchExId, benchSet3,
            weightMg = WeightConverter.kgToMg(85.0), updateWeightMg = true,
            nowEpochMs = 7_000L,
        ) as EngineResult.Success).value // missing reps -> incomplete!

        // Dips: 1 assisted weight set (should count for MAX_REPS, NOT MAX_WEIGHT or MAX_VOLUME)
        val dipsExId = draft.exercises[1].id
        val dipsSet1 = draft.exercises[1].sets[0].id
        draft = (WorkoutSessionEngine.updateSet(
            draft, dipsExId, dipsSet1,
            bodyweightMode = BodyweightMode.ASSISTED_WEIGHT, updateBodyweightMode = true,
            weightMg = WeightConverter.kgToMg(15.0), updateWeightMg = true,
            reps = 10, updateReps = true, nowEpochMs = 8_000L,
        ) as EngineResult.Success).value

        // Plank left empty -> SKIPPED!
        val eval = WorkoutSessionEngine.evaluateForFinish(draft)
        assertTrue(eval.canSave)
        assertEquals(3, eval.totalValidSetCount)
        assertEquals(2, eval.autoCompletedValidCount) // benchSet2 + dipsSet1
        assertEquals(1, eval.incompleteSetCount) // benchSet3
        assertEquals(1, eval.emptySetCount) // plank set 1
        assertEquals(2, eval.completedExerciseCount)
        assertEquals(1, eval.skippedExerciseCount)

        val session = (WorkoutSessionEngine.buildFinalSession(draft, 61_000L, 1, idGen) as EngineResult.Success).value
        assertEquals(SessionExerciseStatus.COMPLETED, session.exercises[0].status)
        assertEquals(2, session.exercises[0].sets.size)
        assertEquals(SessionExerciseStatus.COMPLETED, session.exercises[1].status)
        assertEquals(SessionExerciseStatus.SKIPPED, session.exercises[2].status)
        assertEquals(0, session.exercises[2].sets.size)

        // PR evaluation against existing Bench Max Weight = 85 kg (TIE -> must NOT be new PR!)
        val existingBenchWeightPr = PersonalRecordProjection(
            id = "old_pr_1",
            exerciseId = "ex_bench",
            recordType = PersonalRecordType.MAX_WEIGHT,
            valueCanonical = WeightConverter.kgToMg(85.0),
            sourceSessionId = "old_session",
            sourceSessionExerciseId = "old_se",
            sourceSetId = "old_set",
            achievedAtEpochMs = 500L,
        )
        val prEval = PersonalRecordCalculator.evaluateSession(
            session = session,
            existingByExerciseId = mapOf("ex_bench" to listOf(existingBenchWeightPr)),
            idGenerator = idGen,
        )

        // Bench Max Weight tied -> excluded; Bench Max Reps (8) & Max Volume (80*8 + 85*6 = 1150 kg) -> NEW PRs!
        assertFalse(prEval.newRecords.any { it.exerciseId == "ex_bench" && it.recordType == PersonalRecordType.MAX_WEIGHT })
        assertTrue(prEval.newRecords.any { it.exerciseId == "ex_bench" && it.recordType == PersonalRecordType.MAX_REPS && it.valueCanonical == 8L })
        assertTrue(prEval.newRecords.any { it.exerciseId == "ex_bench" && it.recordType == PersonalRecordType.MAX_VOLUME && it.valueCanonical == 1_150_000_000L })

        // Dips Assisted Weight -> MAX_REPS (10) IS a PR, MAX_WEIGHT and MAX_VOLUME MUST NOT be created!
        assertTrue(prEval.newRecords.any { it.exerciseId == "ex_dips" && it.recordType == PersonalRecordType.MAX_REPS && it.valueCanonical == 10L })
        assertFalse(prEval.newRecords.any { it.exerciseId == "ex_dips" && it.recordType == PersonalRecordType.MAX_WEIGHT })
        assertFalse(prEval.newRecords.any { it.exerciseId == "ex_dips" && it.recordType == PersonalRecordType.MAX_VOLUME })
        assertNotNull(prEval.updatedProjections.firstOrNull { it.exerciseId == "ex_bench" && it.recordType == PersonalRecordType.MAX_VOLUME })
    }

    @Test
    fun addSet_copiesPreviousValues_andBuildFinalSessionRespectsIncludeUncompletedFlag() {
        val idGen = SeqIdGen()
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan = samplePlan(),
            defaultRestDurationSeconds = 180,
            nowEpochMs = 1_000L,
            zoneId = ZoneId.of("UTC"),
            idGenerator = idGen,
        ) as EngineResult.Success).value

        val benchExId = draft.exercises[0].id
        val benchSet1 = draft.exercises[0].sets[0].id
        draft = (WorkoutSessionEngine.updateSet(
            draft, benchExId, benchSet1,
            weightMg = WeightConverter.kgToMg(60.0), updateWeightMg = true,
            reps = 10, updateReps = true, nowEpochMs = 2_000L,
        ) as EngineResult.Success).value
        draft = (WorkoutSessionEngine.toggleCompleteSet(draft, benchExId, benchSet1, 180, 3_000L) as EngineResult.Success).value.first

        // Adding set 2 copies previous weight & reps, leaving isCompleted = false
        draft = (WorkoutSessionEngine.addSet(draft, benchExId, 4_000L, idGen) as EngineResult.Success).value
        val benchSet2 = draft.exercises[0].sets[1]
        assertEquals(WeightConverter.kgToMg(60.0), benchSet2.weightMg)
        assertEquals(10, benchSet2.reps)
        assertFalse(benchSet2.isCompleted)

        // Option 2: ignoring unchecked valid sets keeps only the checked set 1
        val ignoredUnchecked = (WorkoutSessionEngine.buildFinalSession(
            draft = draft,
            nowEpochMs = 10_000L,
            schemaVersion = 1,
            idGenerator = idGen,
            includeUncompletedValidSets = false,
        ) as EngineResult.Success).value
        assertEquals(1, ignoredUnchecked.exercises[0].sets.size)

        // Including unchecked valid sets keeps both set 1 and set 2
        val includedUnchecked = (WorkoutSessionEngine.buildFinalSession(
            draft = draft,
            nowEpochMs = 10_000L,
            schemaVersion = 1,
            idGenerator = idGen,
            includeUncompletedValidSets = true,
        ) as EngineResult.Success).value
        assertEquals(2, includedUnchecked.exercises[0].sets.size)
    }
}
