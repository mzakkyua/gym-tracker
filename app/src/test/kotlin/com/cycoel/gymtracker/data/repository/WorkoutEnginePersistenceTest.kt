package com.cycoel.gymtracker.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.FinalizeWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import java.time.ZoneId
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutEnginePersistenceTest {

    private class FakeClock(var now: Long) : ClockProvider {
        override fun nowEpochMs(): Long = now
        override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "uuid_${++n}"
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

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val tx = RoomDatabaseTransactionRunner(db)
        clock = FakeClock(1_700_000_000_000L)
        ids = SeqIds()
        exerciseRepo = RoomExerciseRepository(db.exerciseDao(), tx, ids, clock)
        planRepo = RoomWorkoutPlanRepository(db.workoutPlanDao(), db.exerciseDao(), tx, ids, clock)
        draftRepo = RoomActiveDraftRepository(db.activeDraftDao(), tx)
        sessionRepo = RoomWorkoutSessionRepository(db.workoutSessionDao(), tx)
        prRepo = RoomPersonalRecordRepository(db.personalRecordDao(), tx)
        finalizeUseCase = FinalizeWorkoutSessionUseCase(tx, draftRepo, sessionRepo, prRepo, ids, clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun finalizeSession_atomicallySavesSessionUpdatesPrsClearsDraft_preventsDoubleSave_andPowersPreviousPerformance() =
        runTest {
            val bench = exerciseRepo.create("Bench Press", ExerciseType.WEIGHTED, emptyList())
            val squat = exerciseRepo.create("Squat", ExerciseType.WEIGHTED, emptyList())
            val plan = planRepo.create("Full Body", listOf(bench.id, squat.id))

            // Start session 1
            var draft = (WorkoutSessionEngine.startSessionFromPlan(
                plan = plan,
                defaultRestDurationSeconds = 180,
                nowEpochMs = clock.now,
                zoneId = clock.currentZoneId(),
                idGenerator = ids,
            ) as EngineResult.Success).value

            val benchEx = draft.exercises[0]
            draft = (WorkoutSessionEngine.updateSet(
                draft, benchEx.id, benchEx.sets[0].id,
                weightMg = WeightConverter.kgToMg(80.0), updateWeightMg = true,
                reps = 8, updateReps = true, nowEpochMs = clock.now + 5_000L,
            ) as EngineResult.Success).value
            draft = (WorkoutSessionEngine.toggleCompleteSet(
                draft, benchEx.id, benchEx.sets[0].id, 180, clock.now + 6_000L,
            ) as EngineResult.Success).value.first
            draftRepo.saveDraft(draft)

            // Verify draft survives fresh DB read (simulating process restart)
            val recovered = draftRepo.getActiveDraft()
            assertNotNull(recovered)
            assertEquals(RestTimerStatus.RUNNING, recovered!!.timerStatus)
            assertEquals(WeightConverter.kgToMg(80.0), recovered.exercises[0].sets[0].weightMg)

            // Rename master plan while draft active -> draft snapshot stays immutable!
            planRepo.update(plan.id, "Renamed Master Plan", listOf(bench.id, squat.id))

            // Finalize session 1
            clock.now += 600_000L
            val result1 = finalizeUseCase() as EngineResult.Success
            assertEquals("Full Body", result1.value.session.planNameSnapshot)
            assertNull(draftRepo.getActiveDraft())
            assertEquals(1, sessionRepo.observeAll().first().size)
            assertEquals(3, prRepo.getForExercise(bench.id).size) // Max Weight, Max Reps, Max Volume

            // Double-save prevention
            val duplicateSave = finalizeUseCase()
            assertTrue(duplicateSave is EngineResult.Error)
            assertEquals(1, sessionRepo.observeAll().first().size)

            // Previous Performance lookup returns bench (completed) and omits squat (skipped)
            val prevMap = sessionRepo.getPreviousPerformanceByExerciseIds(listOf(bench.id, squat.id))
            assertEquals(1, prevMap.size)
            assertEquals(WeightConverter.kgToMg(80.0), prevMap[bench.id]!!.sets.single().weightMg)

            // Session 2 with higher Bench weight (90 kg x 5) updates Max Weight PR while keeping Max Reps (8) intact!
            clock.now += 86_400_000L
            val refreshedPlan = planRepo.getById(plan.id)!!
            var draft2 = (WorkoutSessionEngine.startSessionFromPlan(
                plan = refreshedPlan,
                defaultRestDurationSeconds = 180,
                nowEpochMs = clock.now,
                zoneId = clock.currentZoneId(),
                idGenerator = ids,
            ) as EngineResult.Success).value
            val benchEx2 = draft2.exercises[0]
            draft2 = (WorkoutSessionEngine.updateSet(
                draft2, benchEx2.id, benchEx2.sets[0].id,
                weightMg = WeightConverter.kgToMg(90.0), updateWeightMg = true,
                reps = 5, updateReps = true, nowEpochMs = clock.now + 1_000L,
            ) as EngineResult.Success).value
            draftRepo.saveDraft(draft2)

            clock.now += 300_000L
            val result2 = finalizeUseCase() as EngineResult.Success
            assertEquals(1, result2.value.newRecords.size)
            assertEquals(PersonalRecordType.MAX_WEIGHT, result2.value.newRecords.single().recordType)

            val benchPrs = prRepo.getForExercise(bench.id).associateBy { it.recordType }
            assertEquals(WeightConverter.kgToMg(90.0), benchPrs[PersonalRecordType.MAX_WEIGHT]!!.valueCanonical)
            assertEquals(8L, benchPrs[PersonalRecordType.MAX_REPS]!!.valueCanonical)
            assertEquals(WeightConverter.kgToMg(80.0) * 8L, benchPrs[PersonalRecordType.MAX_VOLUME]!!.valueCanonical)

            // Previous Performance now points to Session 2 (90 kg x 5)
            val prevMap2 = sessionRepo.getPreviousPerformanceByExerciseIds(listOf(bench.id))
            assertEquals(WeightConverter.kgToMg(90.0), prevMap2[bench.id]!!.sets.single().weightMg)
        }
}
