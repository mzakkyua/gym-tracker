package com.cycoel.gymtracker.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.domain.history.DeleteWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.history.EditableHistoryExerciseInput
import com.cycoel.gymtracker.domain.history.EditableHistorySetInput
import com.cycoel.gymtracker.domain.history.HistoryEditCommand
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.history.UpdateWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.FinalizeWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryEditDeletePersistenceTest {

    private class FakeClock(var now: Long) : ClockProvider {
        override fun nowEpochMs(): Long = now
        override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "hist_id_${++n}"
    }

    private lateinit var db: GymTrackerDatabase
    private lateinit var clock: FakeClock
    private lateinit var ids: SeqIds
    private lateinit var exerciseRepo: RoomExerciseRepository
    private lateinit var planRepo: RoomWorkoutPlanRepository
    private lateinit var draftRepo: RoomActiveDraftRepository
    private lateinit var sessionRepo: RoomWorkoutSessionRepository
    private lateinit var prRepo: RoomPersonalRecordRepository
    private lateinit var finalizeUseCase: FinalizeWorkoutSessionUseCase
    private lateinit var updateUseCase: UpdateWorkoutSessionUseCase
    private lateinit var deleteUseCase: DeleteWorkoutSessionUseCase

    private val utc = ZoneId.of("UTC")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val tx = RoomDatabaseTransactionRunner(db)
        clock = FakeClock(LocalDate.of(2026, 11, 17).atTime(18, 0).atZone(utc).toInstant().toEpochMilli())
        ids = SeqIds()
        exerciseRepo = RoomExerciseRepository(db.exerciseDao(), tx, ids, clock)
        planRepo = RoomWorkoutPlanRepository(db.workoutPlanDao(), db.exerciseDao(), tx, ids, clock)
        draftRepo = RoomActiveDraftRepository(db.activeDraftDao(), tx)
        sessionRepo = RoomWorkoutSessionRepository(db.workoutSessionDao(), tx)
        prRepo = RoomPersonalRecordRepository(db.personalRecordDao(), tx)
        finalizeUseCase = FinalizeWorkoutSessionUseCase(tx, draftRepo, sessionRepo, prRepo, ids, clock)
        updateUseCase = UpdateWorkoutSessionUseCase(tx, sessionRepo, prRepo, ids, clock)
        deleteUseCase = DeleteWorkoutSessionUseCase(tx, sessionRepo, prRepo, ids)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun recordWeightedSession(
        planId: String,
        benchKg: Double,
        benchReps: Int,
        squatKg: Double? = null,
        squatReps: Int? = null,
    ) = run {
        val plan = planRepo.getById(planId)!!
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan = plan,
            defaultRestDurationSeconds = 180,
            nowEpochMs = clock.now,
            zoneId = utc,
            idGenerator = ids,
        ) as EngineResult.Success).value

        val ex0 = draft.exercises[0]
        draft = (WorkoutSessionEngine.updateSet(
            draft, ex0.id, ex0.sets[0].id,
            weightMg = WeightConverter.kgToMg(benchKg), updateWeightMg = true,
            reps = benchReps, updateReps = true,
            nowEpochMs = clock.now + 10_000L,
        ) as EngineResult.Success).value

        if (squatKg != null && squatReps != null && draft.exercises.size > 1) {
            val ex1 = draft.exercises[1]
            draft = (WorkoutSessionEngine.updateSet(
                draft, ex1.id, ex1.sets[0].id,
                weightMg = WeightConverter.kgToMg(squatKg), updateWeightMg = true,
                reps = squatReps, updateReps = true,
                nowEpochMs = clock.now + 20_000L,
            ) as EngineResult.Success).value
        }

        draftRepo.saveDraft(draft)
        clock.now += 1_800_000L // +30 min active duration
        (finalizeUseCase() as EngineResult.Success).value.session
    }

    @Test
    fun limitedHistoryEdit_updatesDateNoteSets_preservesActiveDurationAndStructure_andRecalculatesPrs() =
        runTest {
            val bench = exerciseRepo.create("Bench Press", ExerciseType.WEIGHTED, emptyList())
            val squat = exerciseRepo.create("Squat", ExerciseType.WEIGHTED, emptyList())
            val plan = planRepo.create("Push Pull", listOf(bench.id, squat.id))

            // Session 1 on Nov 10: Bench 80x8
            clock.now = LocalDate.of(2026, 11, 10).atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
            val s1 = recordWeightedSession(plan.id, benchKg = 80.0, benchReps = 8)

            // Session 2 on Nov 17: Bench 90x5 (currently holds Max Weight PR = 90kg)
            clock.now = LocalDate.of(2026, 11, 17).atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
            val s2 = recordWeightedSession(plan.id, benchKg = 90.0, benchReps = 5)
            val originalActiveDuration = s2.activeDurationSeconds

            assertEquals(
                WeightConverter.kgToMg(90.0),
                prRepo.getByExerciseAndType(bench.id, PersonalRecordType.MAX_WEIGHT)!!.valueCanonical,
            )

            // Advance clock to Nov 18
            clock.now = LocalDate.of(2026, 11, 18).atTime(12, 0).atZone(utc).toInstant().toEpochMilli()

            // Edit Session 2: lower Bench to 75x6, add a valid set to previously skipped Squat (100x5),
            // include an incomplete empty set (ignored), change time & note
            val benchEx = s2.exercises[0]
            val squatEx = s2.exercises[1]
            val editResult = updateUseCase(
                HistoryEditCommand(
                    sessionId = s2.id,
                    date = LocalDate.of(2026, 11, 16),
                    startTime = LocalTime.of(19, 0),
                    endTime = LocalTime.of(20, 15),
                    endsNextDay = false,
                    note = "Corrected weight after checking plates",
                    exercises = listOf(
                        EditableHistoryExerciseInput(
                            sessionExerciseId = benchEx.id,
                            exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                            sets = listOf(
                                EditableHistorySetInput(
                                    id = benchEx.sets[0].id,
                                    bodyweightMode = null,
                                    weightMg = WeightConverter.kgToMg(75.0),
                                    reps = 6,
                                    durationSeconds = null,
                                    createdAtEpochMs = benchEx.sets[0].createdAtEpochMs,
                                ),
                                // Empty row should be excluded
                                EditableHistorySetInput(
                                    id = "empty_row",
                                    bodyweightMode = null,
                                    weightMg = null,
                                    reps = null,
                                    durationSeconds = null,
                                    createdAtEpochMs = clock.now,
                                ),
                            ),
                        ),
                        EditableHistoryExerciseInput(
                            sessionExerciseId = squatEx.id,
                            exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                            sets = listOf(
                                EditableHistorySetInput(
                                    id = "new_squat_set",
                                    bodyweightMode = null,
                                    weightMg = WeightConverter.kgToMg(100.0),
                                    reps = 5,
                                    durationSeconds = null,
                                    createdAtEpochMs = clock.now,
                                ),
                            ),
                        ),
                    ),
                ),
            )

            assertTrue(editResult is EngineResult.Success)
            val updated = (editResult as EngineResult.Success).value
            // Active Duration preserved unchanged despite date/time edit (PRD §5.14)
            assertEquals(originalActiveDuration, updated.activeDurationSeconds)
            assertEquals("Corrected weight after checking plates", updated.note)
            // Squat transitioned from SKIPPED -> COMPLETED
            assertEquals(SessionExerciseStatus.COMPLETED, updated.exercises[1].status)
            assertEquals(1, updated.exercises[0].sets.size) // empty set excluded

            // PR recalculated: Bench Max Weight fell back to Session 1 (80 kg), Squat gained new PR (100 kg)
            val benchMaxWeight = prRepo.getByExerciseAndType(bench.id, PersonalRecordType.MAX_WEIGHT)!!
            assertEquals(WeightConverter.kgToMg(80.0), benchMaxWeight.valueCanonical)
            assertEquals(s1.id, benchMaxWeight.sourceSessionId)
            assertNotNull(benchMaxWeight.sourceSetId)

            val squatMaxWeight = prRepo.getByExerciseAndType(squat.id, PersonalRecordType.MAX_WEIGHT)!!
            assertEquals(WeightConverter.kgToMg(100.0), squatMaxWeight.valueCanonical)
            assertEquals(s2.id, squatMaxWeight.sourceSessionId)

            // Reject structure tamper (removing an exercise)
            val tamperResult = updateUseCase(
                HistoryEditCommand(
                    sessionId = s2.id,
                    date = LocalDate.of(2026, 11, 16),
                    startTime = LocalTime.of(19, 0),
                    endTime = LocalTime.of(20, 15),
                    endsNextDay = false,
                    note = "",
                    exercises = listOf(
                        EditableHistoryExerciseInput(
                            sessionExerciseId = benchEx.id,
                            exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                            sets = listOf(
                                EditableHistorySetInput(
                                    id = benchEx.sets[0].id,
                                    bodyweightMode = null,
                                    weightMg = WeightConverter.kgToMg(75.0),
                                    reps = 6,
                                    durationSeconds = null,
                                    createdAtEpochMs = benchEx.sets[0].createdAtEpochMs,
                                ),
                            ),
                        ),
                    ),
                ),
            )
            assertTrue(tamperResult is EngineResult.Error)
        }

    @Test
    fun deleteWith5SecondUndo_cancelsLosslesslyOnUndo_andCommitsWithPrRecalcAfterTimeout() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val coordinator = PendingSessionDeletionCoordinator.createForTest(
                deleteWorkoutSessionUseCase = deleteUseCase,
                dispatcher = dispatcher,
                undoWindowSeconds = 5,
                tickMillis = 1_000L,
            )

            val bench = exerciseRepo.create("Bench Press", ExerciseType.WEIGHTED, emptyList())
            val plan = planRepo.create("Push Day", listOf(bench.id))

            clock.now = LocalDate.of(2026, 11, 10).atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
            val s1 = recordWeightedSession(plan.id, benchKg = 80.0, benchReps = 8)

            clock.now = LocalDate.of(2026, 11, 17).atTime(18, 0).atZone(utc).toInstant().toEpochMilli()
            val s2 = recordWeightedSession(plan.id, benchKg = 95.0, benchReps = 5)

            // 1. Schedule delete then Undo at 2s -> nothing deleted
            coordinator.scheduleDelete(s2.id, s2.planNameSnapshot)
            runCurrent()
            assertTrue(s2.id in coordinator.state.value.pendingSessionIds)
            advanceTimeBy(2_000L)
            runCurrent()
            coordinator.undoDelete()
            runCurrent()

            assertTrue(coordinator.state.value.pendingSessionIds.isEmpty())
            assertNull(coordinator.state.value.activeUndo)
            assertNotNull(sessionRepo.getById(s2.id))

            // 2. Schedule delete and let 5s window expire -> permanently deleted, PR falls back to s1, master intact
            coordinator.scheduleDelete(s2.id, s2.planNameSnapshot)
            advanceTimeBy(5_100L)
            runCurrent()

            assertNull(sessionRepo.getById(s2.id))
            assertNotNull(planRepo.getById(plan.id))
            assertNotNull(exerciseRepo.getById(bench.id))
            val benchPr = prRepo.getByExerciseAndType(bench.id, PersonalRecordType.MAX_WEIGHT)!!
            assertEquals(WeightConverter.kgToMg(80.0), benchPr.valueCanonical)
            assertEquals(s1.id, benchPr.sourceSessionId)
            assertEquals(1, sessionRepo.observeAll().first().size)
        }
}
