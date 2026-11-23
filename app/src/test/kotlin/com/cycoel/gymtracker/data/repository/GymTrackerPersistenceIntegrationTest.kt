package com.cycoel.gymtracker.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.domain.model.ActiveDraftExercise
import com.cycoel.gymtracker.domain.model.ActiveDraftSet
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Real SQLite / Room persistence integration tests verifying PRD §5 & TA §4–§5 data integrity rules.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GymTrackerPersistenceIntegrationTest {

    private lateinit var database: GymTrackerDatabase
    private lateinit var exerciseRepository: RoomExerciseRepository
    private lateinit var categoryRepository: RoomCategoryRepository
    private lateinit var workoutPlanRepository: RoomWorkoutPlanRepository
    private lateinit var workoutSessionRepository: RoomWorkoutSessionRepository
    private lateinit var activeDraftRepository: RoomActiveDraftRepository
    private lateinit var personalRecordRepository: RoomPersonalRecordRepository

    private var idCounter = 0
    private var currentTimeMs = 1_700_000_000_000L

    private val sequentialIds = object : IdGenerator {
        override fun nextId(): String = "id-${++idCounter}"
    }

    private val fakeClock = object : ClockProvider {
        override fun nowEpochMs(): Long = ++currentTimeMs
        override fun currentZoneId(): ZoneId = ZoneId.of("Asia/Jakarta")
    }

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val txRunner = RoomDatabaseTransactionRunner(database)

        exerciseRepository = RoomExerciseRepository(
            exerciseDao = database.exerciseDao(),
            transactionRunner = txRunner,
            idGenerator = sequentialIds,
            clock = fakeClock,
        )
        categoryRepository = RoomCategoryRepository(
            categoryDao = database.categoryDao(),
            transactionRunner = txRunner,
            idGenerator = sequentialIds,
            clock = fakeClock,
        )
        workoutPlanRepository = RoomWorkoutPlanRepository(
            workoutPlanDao = database.workoutPlanDao(),
            exerciseDao = database.exerciseDao(),
            transactionRunner = txRunner,
            idGenerator = sequentialIds,
            clock = fakeClock,
        )
        workoutSessionRepository = RoomWorkoutSessionRepository(
            workoutSessionDao = database.workoutSessionDao(),
            transactionRunner = txRunner,
        )
        activeDraftRepository = RoomActiveDraftRepository(
            activeDraftDao = database.activeDraftDao(),
            transactionRunner = txRunner,
        )
        personalRecordRepository = RoomPersonalRecordRepository(
            personalRecordDao = database.personalRecordDao(),
            transactionRunner = txRunner,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exerciseUniqueness_andGlobalRename_preserveStableId() = runTest {
        val chest = categoryRepository.create("Chest")
        val bench = exerciseRepository.create("  Bench   Press ", ExerciseType.WEIGHTED, listOf(chest.id))

        assertEquals("Bench Press", bench.name)
        assertEquals("bench press", bench.normalizedName)
        assertEquals(listOf(chest.id), bench.categoryIds)

        // Duplicate normalized name must be rejected.
        assertThrowsIllegalArgument {
            exerciseRepository.create("BENCH PRESS", ExerciseType.WEIGHTED)
        }

        // Archived exercise still reserves its normalized name (PRD §5.1).
        exerciseRepository.archive(bench.id)
        assertThrowsIllegalArgument {
            exerciseRepository.create("bench   press", ExerciseType.BODYWEIGHT)
        }

        // Restore and global rename keeps the exact same ID.
        exerciseRepository.restore(bench.id)
        val renamed = exerciseRepository.update(
            id = bench.id,
            name = "Flat Barbell Bench Press",
            type = ExerciseType.WEIGHTED,
            categoryIds = listOf(chest.id),
        )
        assertEquals(bench.id, renamed.id)
        assertEquals("Flat Barbell Bench Press", renamed.name)
    }

    @Test
    fun categoryDeletion_doesNotDeleteExercises_andAllowsNameReuseWithNewId() = runTest {
        val push = categoryRepository.create("Push")
        val upper = categoryRepository.create("Upper")
        categoryRepository.updateCustomOrder(listOf(upper.id, push.id))

        val customOrdered = categoryRepository.observeAll(CategorySortMode.CUSTOM).first()
        assertEquals(listOf(upper.id, push.id), customOrdered.map { it.id })

        val dip = exerciseRepository.create("Dips", ExerciseType.BODYWEIGHT, listOf(push.id, upper.id))

        // Delete Push category: Exercise survives, only the join row is removed.
        categoryRepository.delete(push.id)
        val dipAfterDelete = requireNotNull(exerciseRepository.getById(dip.id))
        assertEquals(listOf(upper.id), dipAfterDelete.categoryIds)

        // Deleted category name can be recreated with a new ID (PRD §5.2).
        val recreatedPush = categoryRepository.create("push")
        assertNotEquals(push.id, recreatedPush.id)
    }

    @Test
    fun workoutPlanRules_allowDuplicatePlanNames_forbidDuplicateOrArchivedExercises() = runTest {
        val squat = exerciseRepository.create("Squat", ExerciseType.WEIGHTED)
        val plank = exerciseRepository.create("Plank", ExerciseType.DURATION)
        exerciseRepository.archive(plank.id)

        // Plan must have at least one exercise.
        assertThrowsIllegalArgument {
            workoutPlanRepository.create("Empty Plan", emptyList())
        }

        // Duplicate exercise in same plan rejected.
        assertThrowsIllegalArgument {
            workoutPlanRepository.create("Legs", listOf(squat.id, squat.id))
        }

        // Archived exercise cannot be added to a new plan.
        assertThrowsIllegalArgument {
            workoutPlanRepository.create("Core", listOf(plank.id))
        }

        // Duplicate plan names are explicitly allowed with distinct IDs (PRD §5.3).
        val planA = workoutPlanRepository.create("Leg Day", listOf(squat.id))
        val planB = workoutPlanRepository.create("Leg Day", listOf(squat.id))
        assertNotEquals(planA.id, planB.id)
        assertEquals("Leg Day", planA.name)
        assertEquals("Leg Day", planB.name)
    }

    @Test
    fun deletedExerciseTombstone_remainsUsableInArchivedPlan_andReleasesNameOnceUnreferenced() = runTest {
        val pullUp = exerciseRepository.create("Pull Up", ExerciseType.BODYWEIGHT)
        val row = exerciseRepository.create("Barbell Row", ExerciseType.WEIGHTED)
        val plan = workoutPlanRepository.create("Pull Day", listOf(pullUp.id, row.id))
        workoutPlanRepository.archive(plan.id)

        // Permanent delete while referenced by an ARCHIVED plan: becomes DELETED tombstone & keeps name reserved!
        exerciseRepository.deletePermanently(pullUp.id)
        val tombstone = requireNotNull(exerciseRepository.getById(pullUp.id))
        assertEquals(EntityLifecycle.DELETED, tombstone.lifecycle)

        // Name is still reserved while archived plan references it (PRD §5.1).
        assertThrowsIllegalArgument {
            exerciseRepository.create("pull up", ExerciseType.BODYWEIGHT)
        }

        // Plan retains tombstone reference so old plan still works.
        val loadedPlan = requireNotNull(workoutPlanRepository.getById(plan.id))
        assertEquals(listOf(pullUp.id, row.id), loadedPlan.exercises.map { it.exerciseId })
        assertEquals(EntityLifecycle.DELETED, loadedPlan.exercises.first().exercise?.lifecycle)

        // Removing the deleted exercise from the plan releases its reserved name.
        workoutPlanRepository.update(plan.id, "Pull Day", listOf(row.id))
        val reused = exerciseRepository.create("Pull Up", ExerciseType.BODYWEIGHT)
        assertNotEquals(pullUp.id, reused.id)
        assertEquals(EntityLifecycle.ACTIVE, reused.lifecycle)
    }

    @Test
    fun historicalSnapshots_surviveMasterPlanAndExerciseMutationsAndDeletions() = runTest {
        val bench = exerciseRepository.create("Bench Press", ExerciseType.WEIGHTED)
        val plan = workoutPlanRepository.create("Push A", listOf(bench.id))

        val session = WorkoutSession(
            id = "session-1",
            planId = plan.id,
            planNameSnapshot = plan.name,
            startedAtEpochMs = 1_700_000_000_000L,
            endedAtEpochMs = 1_700_000_003_600L,
            activeDurationSeconds = 3_600L,
            timezoneId = "Asia/Jakarta",
            utcOffsetSeconds = 25_200,
            note = "Felt strong",
            savedAtEpochMs = 1_700_000_003_600L,
            schemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
            exercises = listOf(
                WorkoutSessionExercise(
                    id = "se-1",
                    sessionId = "session-1",
                    exerciseId = bench.id,
                    exerciseNameSnapshot = bench.name,
                    exerciseTypeSnapshot = bench.type,
                    position = 0,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "set-1",
                            sessionExerciseId = "se-1",
                            position = 0,
                            status = WorkoutSetStatus.COMPLETED,
                            weightMg = 80_000_000L,
                            reps = 8,
                            createdAtEpochMs = 1_700_000_000_500L,
                            updatedAtEpochMs = 1_700_000_000_500L,
                        ),
                    ),
                ),
            ),
        )
        workoutSessionRepository.saveSession(session)

        // Mutate master exercise type & name, then delete master plan and master exercise.
        exerciseRepository.update(bench.id, "Incline Press", ExerciseType.BODYWEIGHT, emptyList())
        workoutPlanRepository.deletePermanently(plan.id)
        exerciseRepository.deletePermanently(bench.id)

        // Saved session history MUST preserve snapshots & sets completely intact.
        val saved = requireNotNull(workoutSessionRepository.getById("session-1"))
        assertNull(saved.planId) // plan master deleted -> SET NULL
        assertEquals("Push A", saved.planNameSnapshot)
        assertEquals(1, saved.exercises.size)
        val savedExercise = saved.exercises.first()
        assertEquals(bench.id, savedExercise.exerciseId) // tombstone retained for history reference
        assertEquals("Bench Press", savedExercise.exerciseNameSnapshot)
        assertEquals(ExerciseType.WEIGHTED, savedExercise.exerciseTypeSnapshot)
        assertEquals(80_000_000L, savedExercise.sets.first().weightMg)

        // Because no plan references the deleted exercise anymore, its name is immediately reusable!
        val newExercise = exerciseRepository.create("Incline Press", ExerciseType.WEIGHTED)
        assertNotEquals(bench.id, newExercise.id)
    }

    @Test
    fun activeDraft_enforcesSingleRecord_andPersistsTimerAndSets() = runTest {
        val draft1 = ActiveWorkoutDraft(
            draftUuid = "draft-1",
            planId = "plan-x",
            planNameSnapshot = "Upper Body",
            startedAtEpochMs = 1_700_000_000_000L,
            timezoneId = "Asia/Jakarta",
            utcOffsetSeconds = 25_200,
            activeDurationSeconds = 420L,
            activeSegmentStartedAtEpochMs = null,
            note = "Paused mid-session",
            workoutState = WorkoutDraftState.PAUSED,
            timerStatus = RestTimerStatus.PAUSED,
            timerDurationSeconds = 180,
            timerStartedAtEpochMs = 1_700_000_000_000L,
            timerDueAtEpochMs = null,
            timerRemainingSecondsAtPause = 95,
            updatedAtEpochMs = 1_700_000_500_000L,
            exercises = listOf(
                ActiveDraftExercise(
                    id = "de-1",
                    exerciseId = "ex-1",
                    exerciseNameSnapshot = "Pull Up",
                    exerciseTypeSnapshot = ExerciseType.BODYWEIGHT,
                    position = 0,
                    sets = listOf(
                        ActiveDraftSet(
                            id = "ds-1",
                            draftExerciseId = "de-1",
                            position = 0,
                            isCompleted = true,
                            bodyweightMode = BodyweightMode.ADDED_WEIGHT,
                            weightMg = 10_000_000L,
                            reps = 10,
                            createdAtEpochMs = 1_700_000_100_000L,
                            updatedAtEpochMs = 1_700_000_100_000L,
                        ),
                    ),
                ),
            ),
        )
        activeDraftRepository.saveDraft(draft1)
        val loaded1 = requireNotNull(activeDraftRepository.observeActiveDraft().first())
        assertEquals("draft-1", loaded1.draftUuid)
        assertEquals(95, loaded1.timerRemainingSecondsAtPause)
        assertEquals(BodyweightMode.ADDED_WEIGHT, loaded1.exercises.first().sets.first().bodyweightMode)

        // Saving a second draft atomically replaces the single draft.
        val draft2 = draft1.copy(draftUuid = "draft-2", note = "Replaced draft", exercises = emptyList())
        activeDraftRepository.saveDraft(draft2)
        val loaded2 = requireNotNull(activeDraftRepository.getActiveDraft())
        assertEquals("draft-2", loaded2.draftUuid)
        assertTrue(loaded2.exercises.isEmpty())

        activeDraftRepository.clearDraft()
        assertNull(activeDraftRepository.getActiveDraft())
    }

    @Test
    fun personalRecordProjection_replacesAtomically_andCascadesOnSessionDelete() = runTest {
        val deadlift = exerciseRepository.create("Deadlift", ExerciseType.WEIGHTED)
        val session = WorkoutSession(
            id = "sess-pr",
            planId = null,
            planNameSnapshot = "Pull",
            startedAtEpochMs = 1_700_000_000_000L,
            endedAtEpochMs = 1_700_000_001_800L,
            activeDurationSeconds = 1_800L,
            timezoneId = "Asia/Jakarta",
            utcOffsetSeconds = 25_200,
            note = "",
            savedAtEpochMs = 1_700_000_001_800L,
            schemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
            exercises = listOf(
                WorkoutSessionExercise(
                    id = "se-pr",
                    sessionId = "sess-pr",
                    exerciseId = deadlift.id,
                    exerciseNameSnapshot = deadlift.name,
                    exerciseTypeSnapshot = deadlift.type,
                    position = 0,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "set-pr",
                            sessionExerciseId = "se-pr",
                            position = 0,
                            weightMg = 140_000_000L,
                            reps = 5,
                            createdAtEpochMs = 1_700_000_000_100L,
                            updatedAtEpochMs = 1_700_000_000_100L,
                        ),
                    ),
                ),
            ),
        )
        workoutSessionRepository.saveSession(session)

        personalRecordRepository.replaceForExercise(
            exerciseId = deadlift.id,
            projections = listOf(
                PersonalRecordProjection(
                    id = "pr-1",
                    exerciseId = deadlift.id,
                    recordType = PersonalRecordType.MAX_WEIGHT,
                    valueCanonical = 140_000_000L,
                    sourceSessionId = "sess-pr",
                    sourceSessionExerciseId = "se-pr",
                    sourceSetId = "set-pr",
                    achievedAtEpochMs = 1_700_000_001_800L,
                ),
            ),
        )

        val pr = personalRecordRepository.getByExerciseAndType(deadlift.id, PersonalRecordType.MAX_WEIGHT)
        assertNotNull(pr)
        assertEquals(140_000_000L, pr?.valueCanonical)

        // Deleting the source session cascades deletion of stale PR projections.
        workoutSessionRepository.deleteSession("sess-pr")
        assertTrue(personalRecordRepository.getForExercise(deadlift.id).isEmpty())
    }

    @Test
    fun limitedHistoryEditing_updatesNoteAndSets_rejectsExerciseStructureChanges() = runTest {
        val squat = exerciseRepository.create("Back Squat", ExerciseType.WEIGHTED)
        val session = WorkoutSession(
            id = "sess-edit",
            planId = null,
            planNameSnapshot = "Legs",
            startedAtEpochMs = 1_700_000_000_000L,
            endedAtEpochMs = 1_700_000_003_000L,
            activeDurationSeconds = 3_000L,
            timezoneId = "Asia/Jakarta",
            utcOffsetSeconds = 25_200,
            note = "Initial note",
            savedAtEpochMs = 1_700_000_003_000L,
            schemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
            exercises = listOf(
                WorkoutSessionExercise(
                    id = "se-edit",
                    sessionId = "sess-edit",
                    exerciseId = squat.id,
                    exerciseNameSnapshot = squat.name,
                    exerciseTypeSnapshot = squat.type,
                    position = 0,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "set-edit-1",
                            sessionExerciseId = "se-edit",
                            position = 0,
                            weightMg = 100_000_000L,
                            reps = 5,
                            createdAtEpochMs = 1_700_000_000_100L,
                            updatedAtEpochMs = 1_700_000_000_100L,
                        ),
                    ),
                ),
            ),
        )
        workoutSessionRepository.saveSession(session)

        // Allowed: edit note and add a second set on existing exercise.
        val updated = session.copy(
            note = "Corrected note",
            exercises = listOf(
                session.exercises.first().copy(
                    sets = session.exercises.first().sets + WorkoutSet(
                        id = "set-edit-2",
                        sessionExerciseId = "se-edit",
                        position = 1,
                        weightMg = 105_000_000L,
                        reps = 5,
                        createdAtEpochMs = 1_700_000_001_000L,
                        updatedAtEpochMs = 1_700_000_001_000L,
                    ),
                ),
            ),
        )
        workoutSessionRepository.updateSession(updated)
        val loaded = requireNotNull(workoutSessionRepository.getById("sess-edit"))
        assertEquals("Corrected note", loaded.note)
        assertEquals(2, loaded.exercises.first().sets.size)
        assertEquals(105_000_000L, loaded.exercises.first().sets[1].weightMg)

        // Forbidden: removing an exercise from a saved session (PRD §5.9).
        assertThrowsIllegalArgument {
            workoutSessionRepository.updateSession(loaded.copy(exercises = emptyList()))
        }
    }

    @Test
    fun unreferencedExerciseDelete_removesRowCleanly_andNeverReusesId() = runTest {
        val curl = exerciseRepository.create("Bicep Curl", ExerciseType.WEIGHTED)
        exerciseRepository.deletePermanently(curl.id)
        assertNull(exerciseRepository.getById(curl.id))

        val recreated = exerciseRepository.create("Bicep Curl", ExerciseType.WEIGHTED)
        assertNotEquals(curl.id, recreated.id)
    }

    private suspend fun assertThrowsIllegalArgument(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected IllegalArgumentException to be thrown")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }
}
