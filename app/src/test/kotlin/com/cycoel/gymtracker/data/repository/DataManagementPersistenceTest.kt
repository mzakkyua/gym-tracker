package com.cycoel.gymtracker.data.repository

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.backup.AutoBackupOutcome
import com.cycoel.gymtracker.data.backup.AutoBackupStatusMetadata
import com.cycoel.gymtracker.data.backup.AutomaticBackupManager
import com.cycoel.gymtracker.data.backup.BackupArchiveCodec
import com.cycoel.gymtracker.data.backup.BackupArchiveReadResult
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupMetadataStore
import com.cycoel.gymtracker.data.backup.BackupRetryScheduler
import com.cycoel.gymtracker.data.backup.BackupSnapshotBuilder
import com.cycoel.gymtracker.data.backup.DataManagementOperationLock
import com.cycoel.gymtracker.data.backup.WorkManagerBackupRetryScheduler
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.data.preferences.DataStorePreferencesRepository
import com.cycoel.gymtracker.domain.datamanagement.BackupInspectOutcome
import com.cycoel.gymtracker.domain.datamanagement.CreateManualBackupUseCase
import com.cycoel.gymtracker.domain.datamanagement.ManualBackupOutcome
import com.cycoel.gymtracker.domain.datamanagement.ResetAllDataOutcome
import com.cycoel.gymtracker.domain.datamanagement.ResetAllDataUseCase
import com.cycoel.gymtracker.domain.datamanagement.RestoreBackupOutcome
import com.cycoel.gymtracker.domain.datamanagement.RestoreBackupUseCase
import com.cycoel.gymtracker.domain.history.DeleteWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.FinalizeWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class DataManagementPersistenceTest {

    private class FakeClock(var now: Long) : ClockProvider {
        override fun nowEpochMs(): Long = now
        override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "dm_id_${++n}"
    }

    private class TestDirectoryProvider(root: File) : BackupDirectoryProvider {
        private val auto = File(root, "auto").apply { mkdirs() }
        private val safety = File(root, "safety").apply { mkdirs() }
        private val staging = File(root, "staging").apply { mkdirs() }
        override fun autoBackupDir(): File = auto
        override fun safetyBackupDir(): File = safety
        override fun stagingDir(): File = staging
    }

    private class InMemoryBackupMetadataStore : BackupMetadataStore {
        private val state = MutableStateFlow(AutoBackupStatusMetadata())
        override val status: Flow<AutoBackupStatusMetadata> = state
        override suspend fun getSnapshot(): AutoBackupStatusMetadata = state.value
        override suspend fun recordSuccess(epochMs: Long, localDateIso: String) {
            state.value = AutoBackupStatusMetadata(
                lastSuccessEpochMs = epochMs,
                lastSuccessLocalDate = localDateIso,
                lastFailureEpochMs = null,
                lastFailureMessage = null,
                retryPending = false,
            )
        }
        override suspend fun recordFailure(epochMs: Long, message: String, retryScheduled: Boolean) {
            state.value = state.value.copy(
                lastFailureEpochMs = epochMs,
                lastFailureMessage = message,
                retryPending = retryScheduled,
            )
        }
        override suspend fun clear() {
            state.value = AutoBackupStatusMetadata()
        }
    }

    private class FakeRetryScheduler : BackupRetryScheduler {
        var scheduleCalls = 0
        var cancelCalls = 0
        override fun scheduleRetry() { scheduleCalls++ }
        override fun cancelRetry() { cancelCalls++ }
    }

    private class FakeRestTimerScheduler : RestTimerScheduler {
        var cancelCalls = 0
        override fun schedule(dueAtEpochMs: Long): RestTimerScheduleMode = RestTimerScheduleMode.EXACT
        override fun cancel() { cancelCalls++ }
        override fun canScheduleExactAlarms(): Boolean = true
        override fun hasNotificationPermission(): Boolean = true
    }

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var dsScope: CoroutineScope
    private lateinit var db: GymTrackerDatabase
    private lateinit var tx: RoomDatabaseTransactionRunner
    private lateinit var clock: FakeClock
    private lateinit var ids: SeqIds
    private lateinit var dirProvider: TestDirectoryProvider
    private lateinit var metadataStore: InMemoryBackupMetadataStore
    private lateinit var retryScheduler: FakeRetryScheduler
    private lateinit var restTimerScheduler: FakeRestTimerScheduler
    private lateinit var operationLock: DataManagementOperationLock
    private lateinit var preferencesRepo: DataStorePreferencesRepository

    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var exerciseRepo: RoomExerciseRepository
    private lateinit var planRepo: RoomWorkoutPlanRepository
    private lateinit var draftRepo: RoomActiveDraftRepository
    private lateinit var sessionRepo: RoomWorkoutSessionRepository
    private lateinit var prRepo: RoomPersonalRecordRepository
    private lateinit var pendingDeletionCoordinator: PendingSessionDeletionCoordinator

    private lateinit var snapshotBuilder: BackupSnapshotBuilder
    private lateinit var finalizeUseCase: FinalizeWorkoutSessionUseCase
    private lateinit var autoBackupManager: AutomaticBackupManager
    private lateinit var createManualBackupUseCase: CreateManualBackupUseCase
    private lateinit var restoreBackupUseCase: RestoreBackupUseCase
    private lateinit var resetAllDataUseCase: ResetAllDataUseCase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = Files.createTempDirectory("gym_dm_persistence_test").toFile()
        dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        db = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tx = RoomDatabaseTransactionRunner(db)
        clock = FakeClock(LocalDate.of(2026, 5, 10).atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli())
        ids = SeqIds()
        dirProvider = TestDirectoryProvider(File(tempDir, "backups"))
        metadataStore = InMemoryBackupMetadataStore()
        retryScheduler = FakeRetryScheduler()
        restTimerScheduler = FakeRestTimerScheduler()
        operationLock = DataManagementOperationLock()

        val dataStore = PreferenceDataStoreFactory.create(
            scope = dsScope,
            produceFile = { File(tempDir, "user_prefs.preferences_pb") },
        )
        preferencesRepo = DataStorePreferencesRepository(dataStore)

        categoryRepo = RoomCategoryRepository(db.categoryDao(), tx, ids, clock)
        exerciseRepo = RoomExerciseRepository(db.exerciseDao(), tx, ids, clock)
        planRepo = RoomWorkoutPlanRepository(db.workoutPlanDao(), db.exerciseDao(), tx, ids, clock)
        draftRepo = RoomActiveDraftRepository(db.activeDraftDao(), tx)
        sessionRepo = RoomWorkoutSessionRepository(db.workoutSessionDao(), tx)
        prRepo = RoomPersonalRecordRepository(db.personalRecordDao(), tx)

        val deleteSessionUseCase = DeleteWorkoutSessionUseCase(tx, sessionRepo, prRepo, ids)
        pendingDeletionCoordinator = PendingSessionDeletionCoordinator(deleteSessionUseCase)

        snapshotBuilder = BackupSnapshotBuilder(tx, db.dataManagementDao(), clock)
        finalizeUseCase = FinalizeWorkoutSessionUseCase(
            tx, draftRepo, sessionRepo, prRepo, ids, clock, db.dataManagementDao(),
        )
        autoBackupManager = AutomaticBackupManager(
            snapshotBuilder = snapshotBuilder,
            directoryProvider = dirProvider,
            metadataStore = metadataStore,
            retryScheduler = retryScheduler,
            operationLock = operationLock,
            clockProvider = clock,
            idGenerator = ids,
        )
        createManualBackupUseCase = CreateManualBackupUseCase(
            snapshotBuilder = snapshotBuilder,
            directoryProvider = dirProvider,
            operationLock = operationLock,
            clockProvider = clock,
            idGenerator = ids,
        )
        restoreBackupUseCase = RestoreBackupUseCase(
            transactionRunner = tx,
            dataManagementDao = db.dataManagementDao(),
            workoutSessionRepository = sessionRepo,
            personalRecordRepository = prRepo,
            snapshotBuilder = snapshotBuilder,
            directoryProvider = dirProvider,
            operationLock = operationLock,
            pendingDeletionCoordinator = pendingDeletionCoordinator,
            idGenerator = ids,
            clockProvider = clock,
        )
        resetAllDataUseCase = ResetAllDataUseCase(
            transactionRunner = tx,
            dataManagementDao = db.dataManagementDao(),
            automaticBackupManager = autoBackupManager,
            directoryProvider = dirProvider,
            retryScheduler = retryScheduler,
            restTimerScheduler = restTimerScheduler,
            pendingDeletionCoordinator = pendingDeletionCoordinator,
            operationLock = operationLock,
        )
    }

    @After
    fun tearDown() {
        db.close()
        dsScope.cancel()
        tempDir.deleteRecursively()
    }

    @Test
    fun automaticBackup_retainsAtMost7ValidBackups_andFailurePreservesOldBackupsAndSchedulesRetry() = runBlocking {
        // Create 9 sequential automatic backups
        repeat(9) { idx ->
            clock.now += 60_000L
            val out = autoBackupManager.runAutomaticBackup(trigger = "TEST_$idx")
            assertTrue(out is AutoBackupOutcome.Success)
        }

        val retained = autoBackupManager.listBackupFiles()
        assertEquals(7, retained.size)
        retained.forEach { file ->
            assertTrue(BackupArchiveCodec.readAndValidate(file) is BackupArchiveReadResult.Valid)
        }
        val namesBeforeFailure = retained.map { it.name }.toSet()

        // Simulate write failure -> old 7 backups MUST stay intact and retry MUST be scheduled
        val failingManager = AutomaticBackupManager(
            snapshotBuilder = snapshotBuilder,
            directoryProvider = dirProvider,
            metadataStore = metadataStore,
            retryScheduler = retryScheduler,
            operationLock = operationLock,
            clockProvider = clock,
            idGenerator = ids,
            archiveWriter = { _, _ -> throw IOException("Simulated ENOSPC disk full") },
        )
        clock.now += 60_000L
        val failed = failingManager.runAfterSaveBackup()
        assertTrue(failed is AutoBackupOutcome.Failure)
        assertEquals(1, retryScheduler.scheduleCalls)
        assertTrue(metadataStore.getSnapshot().retryPending)
        assertEquals(namesBeforeFailure, autoBackupManager.listBackupFiles().map { it.name }.toSet())
    }

    @Test
    fun dailyBackup_runsOncePerLocalDay_skipsSecondCallSameDay_andRunsNextDay() = runBlocking {
        val first = autoBackupManager.runDailyBackupIfNeeded()
        assertTrue(first is AutoBackupOutcome.Success)

        // Same local day -> skipped
        clock.now += 3_600_000L
        val second = autoBackupManager.runDailyBackupIfNeeded()
        assertEquals(AutoBackupOutcome.SkippedAlreadyBackedUpToday, second)
        assertEquals(1, autoBackupManager.listBackupFiles().size)

        // Advance to next local day -> runs again
        clock.now = LocalDate.of(2026, 5, 11).atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val nextDay = autoBackupManager.runDailyBackupIfNeeded()
        assertTrue(nextDay is AutoBackupOutcome.Success)
        assertEquals(2, autoBackupManager.listBackupFiles().size)
    }

    @Test
    fun afterSaveBackupFailure_neverRollsBackSavedWorkoutSession() = runBlocking {
        val bench = exerciseRepo.create("Bench Press", ExerciseType.WEIGHTED, emptyList())
        val plan = planRepo.create("Push Day", listOf(bench.id))
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan, 180, clock.now, clock.currentZoneId(), ids,
        ) as EngineResult.Success).value
        draft = (WorkoutSessionEngine.updateSet(
            draft, draft.exercises[0].id, draft.exercises[0].sets[0].id,
            weightMg = WeightConverter.kgToMg(80.0), updateWeightMg = true,
            reps = 8, updateReps = true, nowEpochMs = clock.now + 5_000L,
        ) as EngineResult.Success).value
        draft = (WorkoutSessionEngine.toggleCompleteSet(
            draft, draft.exercises[0].id, draft.exercises[0].sets[0].id, 180, clock.now + 10_000L,
        ) as EngineResult.Success).value.first
        draftRepo.saveDraft(draft)

        clock.now += 300_000L
        val finalized = finalizeUseCase()
        assertTrue(finalized is EngineResult.Success)

        val failingManager = AutomaticBackupManager(
            snapshotBuilder = snapshotBuilder,
            directoryProvider = dirProvider,
            metadataStore = metadataStore,
            retryScheduler = retryScheduler,
            operationLock = operationLock,
            clockProvider = clock,
            idGenerator = ids,
            archiveWriter = { _, _ -> throw IOException("Storage unavailable") },
        )
        val backupOutcome = failingManager.runAfterSaveBackup()
        assertTrue(backupOutcome is AutoBackupOutcome.Failure)
        assertEquals(1, retryScheduler.scheduleCalls)

        // Workout session & PRs MUST remain permanently saved in Room
        assertEquals(1, sessionRepo.getAll().size)
        assertEquals(3, prRepo.getForExercise(bench.id).size)
    }

    @Test
    fun workManagerRetryScheduler_enqueuesAndCancelsUniqueRetryWork() {
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        val scheduler = WorkManagerBackupRetryScheduler(context)
        scheduler.scheduleRetry()

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(WorkManagerBackupRetryScheduler.UNIQUE_WORK_NAME)
            .get()
        assertTrue("Expected scheduled WorkManager retry entry", workInfos.isNotEmpty())
        assertTrue(
            "Expected retry work tag on scheduled work",
            workInfos.any { WorkManagerBackupRetryScheduler.WORK_TAG in it.tags },
        )

        scheduler.cancelRetry()
        val afterCancel = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(WorkManagerBackupRetryScheduler.UNIQUE_WORK_NAME)
            .get()
        assertTrue(
            "Expected no ENQUEUED or RUNNING work after cancelRetry()",
            afterCancel.none { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING },
        )
    }

    @Test
    fun restoreFullCycle_restoresAll9TablesAndTombstones_preservesDataStoreAndActiveDraft_andCleansSafetyBackup() =
        runBlocking {
            // Configure custom App Settings in real DataStore
            preferencesRepo.setWeightUnit(WeightUnit.LB)
            preferencesRepo.setDefaultRestDurationSeconds(90)
            preferencesRepo.setTheme(AppTheme.DARK)

            // Seed permanent data including archived & deleted tombstones
            val catPush = categoryRepo.create("Push")
            val bench = exerciseRepo.create("Bench Press", ExerciseType.WEIGHTED, listOf(catPush.id))
            val archivedEx = exerciseRepo.create("Incline Press", ExerciseType.WEIGHTED, listOf(catPush.id))
            exerciseRepo.archive(archivedEx.id)
            val deletedEx = exerciseRepo.create("Old Press", ExerciseType.WEIGHTED, emptyList())
            val plan = planRepo.create("Push Day", listOf(bench.id, deletedEx.id))

            // Save 1 completed workout referencing bench & deletedEx, then soft-delete deletedEx
            saveSimpleWorkout(plan, listOf(bench.id to 80.0, deletedEx.id to 40.0))
            // Detach deletedEx from plan and soft-delete it so it becomes a DELETED tombstone referenced by history
            planRepo.update(plan.id, "Push Day", listOf(bench.id))
            exerciseRepo.deletePermanently(deletedEx.id)
            assertEquals(EntityLifecycle.DELETED, db.dataManagementDao().getAllExercises().first { it.id == deletedEx.id }.lifecycle)

            // Create manual backup file
            val backupFile = File(tempDir, "manual_v1.gymbackup")
            val manualOut = createManualBackupUseCase { FileOutputStream(backupFile) }
            assertTrue(manualOut is ManualBackupOutcome.Success)
            assertTrue(backupFile.exists())

            // Start an Active Workout Draft AFTER the backup (to prove Restore leaves Active Draft untouched!)
            val activeDraft = (WorkoutSessionEngine.startSessionFromPlan(
                planRepo.getById(plan.id)!!, 90, clock.now + 10_000L, clock.currentZoneId(), ids,
            ) as EngineResult.Success).value
            draftRepo.saveDraft(activeDraft)

            // Mutate DB heavily: add new category/exercise/plan/session, rename bench
            val catExtra = categoryRepo.create("Extra")
            val extraEx = exerciseRepo.create("Extra Curl", ExerciseType.WEIGHTED, listOf(catExtra.id))
            val extraPlan = planRepo.create("Arms", listOf(extraEx.id))
            exerciseRepo.update(bench.id, "Renamed Bench", ExerciseType.WEIGHTED, listOf(catPush.id))
            assertEquals(2, db.dataManagementDao().getAllCategories().size)
            assertEquals(4, db.dataManagementDao().getAllExercises().size)
            assertEquals(2, db.dataManagementDao().getAllWorkoutPlans().size)
            assertNotNull(extraPlan)

            // Inspect & Restore manual backup
            val inspect = restoreBackupUseCase.inspectFromStream("manual_v1.gymbackup") { FileInputStream(backupFile) }
            assertTrue(inspect is BackupInspectOutcome.Valid)
            val validInspect = inspect as BackupInspectOutcome.Valid
            assertEquals(1, validInspect.preview.sessionCount)
            assertEquals(1, validInspect.preview.planCount)
            assertEquals(3, validInspect.preview.exerciseCount)
            assertTrue(validInspect.preview.checksumValid)

            val restoreOutcome = restoreBackupUseCase.restoreFromStagedFile(
                stagedFile = validInspect.stagedFile,
                displayFileName = validInspect.preview.displayFileName,
            )
            assertTrue("Expected restore success, got: $restoreOutcome", restoreOutcome is RestoreBackupOutcome.Success)

            // Verify all 9 tables restored accurately
            assertEquals(1, db.dataManagementDao().getAllCategories().size)
            val restoredExercises = db.dataManagementDao().getAllExercises()
            assertEquals(3, restoredExercises.size)
            assertEquals("Bench Press", restoredExercises.first { it.id == bench.id }.name)
            assertEquals(EntityLifecycle.ARCHIVED, restoredExercises.first { it.id == archivedEx.id }.lifecycle)
            assertEquals(EntityLifecycle.DELETED, restoredExercises.first { it.id == deletedEx.id }.lifecycle)
            assertEquals(1, sessionRepo.getAll().size)
            assertTrue(prRepo.getForExercise(bench.id).isNotEmpty())

            // Verify DataStore Preferences UNCHANGED
            val prefsAfter = preferencesRepo.preferences.first()
            assertEquals(WeightUnit.LB, prefsAfter.weightUnit)
            assertEquals(90, prefsAfter.defaultRestDurationSeconds)
            assertEquals(AppTheme.DARK, prefsAfter.theme)

            // Verify Active Workout Draft UNCHANGED
            val draftAfter = draftRepo.getActiveDraft()
            assertNotNull(draftAfter)
            assertEquals(activeDraft.draftUuid, draftAfter!!.draftUuid)

            // Verify temporary Safety Backup was cleaned up on success
            assertTrue(restoreBackupUseCase.listRetainedSafetyBackups().isEmpty())
        }

    @Test
    fun postRestoreActiveDraft_referencingMissingPlanAndExercise_canBeResumedEditedAndFinalizedSafely() =
        runBlocking {
            // Backup B1 contains only Exercise E1 and Plan P1
            val ex1 = exerciseRepo.create("Bench Press", ExerciseType.WEIGHTED, emptyList())
            val plan1 = planRepo.create("Plan P1", listOf(ex1.id))
            val backupB1 = File(tempDir, "backup_b1.gymbackup")
            assertTrue(createManualBackupUseCase { FileOutputStream(backupB1) } is ManualBackupOutcome.Success)

            // Now create Exercise E2 and Plan P2 (NOT in Backup B1) and start an Active Draft from P2
            val ex2 = exerciseRepo.create("Bulgarian Split Squat", ExerciseType.WEIGHTED, emptyList())
            val plan2 = planRepo.create("Plan P2 Legs", listOf(ex2.id))
            var draft = (WorkoutSessionEngine.startSessionFromPlan(
                plan2, 120, clock.now + 10_000L, clock.currentZoneId(), ids,
            ) as EngineResult.Success).value
            draftRepo.saveDraft(draft)

            // Restore Backup B1 -> P2 and E2 disappear from workout_plans & exercises!
            val inspect = restoreBackupUseCase.inspectFromFile(backupB1) as BackupInspectOutcome.Valid
            val restoreResult = restoreBackupUseCase.restoreFromStagedFile(
                stagedFile = inspect.stagedFile,
                deleteStagedAfterward = false,
            )
            assertTrue(restoreResult is RestoreBackupOutcome.Success)
            assertNull(planRepo.getById(plan2.id))
            assertNull(exerciseRepo.getById(ex2.id))
            assertNotNull(planRepo.getById(plan1.id))

            // Resume preserved Active Draft, log a completed set, and finalize -> MUST NOT throw SQLite FK crash!
            val resumed = draftRepo.getActiveDraft()
            assertNotNull(resumed)
            assertEquals(plan2.id, resumed!!.planId)
            assertEquals("Plan P2 Legs", resumed.planNameSnapshot)

            draft = (WorkoutSessionEngine.updateSet(
                resumed, resumed.exercises[0].id, resumed.exercises[0].sets[0].id,
                weightMg = WeightConverter.kgToMg(50.0), updateWeightMg = true,
                reps = 10, updateReps = true, nowEpochMs = clock.now + 20_000L,
            ) as EngineResult.Success).value
            draft = (WorkoutSessionEngine.toggleCompleteSet(
                draft, draft.exercises[0].id, draft.exercises[0].sets[0].id, 120, clock.now + 25_000L,
            ) as EngineResult.Success).value.first
            draftRepo.saveDraft(draft)

            clock.now += 600_000L
            val finalized = finalizeUseCase()
            assertTrue("Finalizing post-restore draft must succeed, got: $finalized", finalized is EngineResult.Success)
            val savedSession = (finalized as EngineResult.Success).value.session

            // Dangling FKs were safely sanitized to null while snapshots remain intact
            assertNull(savedSession.planId)
            assertEquals("Plan P2 Legs", savedSession.planNameSnapshot)
            assertNull(savedSession.exercises[0].exerciseId)
            assertEquals("Bulgarian Split Squat", savedSession.exercises[0].exerciseNameSnapshot)
            assertNull(draftRepo.getActiveDraft())
            assertEquals(1, sessionRepo.getAll().size)
        }

    @Test
    fun restoreFailure_corruptedFileLeavesDbUntouched_andMidTransactionFailureRollsBackAndRetainsSafetyBackup() =
        runBlocking {
            val cat = categoryRepo.create("Pull")
            val ex = exerciseRepo.create("Deadlift", ExerciseType.WEIGHTED, listOf(cat.id))
            val plan = planRepo.create("Pull Day", listOf(ex.id))
            saveSimpleWorkout(plan, listOf(ex.id to 140.0))

            // 1. Corrupted file must not touch DB
            val corruptFile = File(tempDir, "corrupt.gymbackup").apply { writeBytes("broken".toByteArray()) }
            val corruptOut = restoreBackupUseCase.restoreFromStagedFile(corruptFile, deleteStagedAfterward = false)
            assertTrue(corruptOut is RestoreBackupOutcome.Failure)
            assertEquals(1, sessionRepo.getAll().size)

            // 2. Valid backup created when DB has 1 session, then we add a 2nd session to active DB
            val backup1 = File(tempDir, "backup_1_session.gymbackup")
            assertTrue(createManualBackupUseCase { FileOutputStream(backup1) } is ManualBackupOutcome.Success)
            saveSimpleWorkout(plan, listOf(ex.id to 150.0))
            assertEquals(2, sessionRepo.getAll().size)

            // 3. Inject mid-transaction failure during restore -> Room rolls back active DB (still 2 sessions)
            //    AND Safety Backup containing the 2 sessions MUST be retained on disk!
            val failOut = restoreBackupUseCase.restoreFromStagedFile(
                stagedFile = backup1,
                deleteStagedAfterward = false,
                injectMidTransactionFailureForTest = {
                    throw IllegalStateException("Simulated mid-transaction crash")
                },
            )
            assertTrue(failOut is RestoreBackupOutcome.Failure)
            val failure = failOut as RestoreBackupOutcome.Failure
            assertNotNull("Safety backup must be retained on rollback", failure.retainedSafetyBackupFile)
            assertTrue(failure.retainedSafetyBackupFile!!.exists())

            // Active DB was rolled back to the pre-restore state (still 2 sessions!)
            assertEquals(2, sessionRepo.getAll().size)
            assertEquals(1, restoreBackupUseCase.listRetainedSafetyBackups().size)

            // Verify retained Safety Backup itself is a valid, restorable archive containing the 2 sessions
            val safetyCheck = BackupArchiveCodec.readAndValidate(failure.retainedSafetyBackupFile!!)
            assertTrue(safetyCheck is BackupArchiveReadResult.Valid)
            assertEquals(2, (safetyCheck as BackupArchiveReadResult.Valid).entities.workoutSessions.size)
        }

    @Test
    fun resetAllData_clearsAll12TablesAndInternalBackups_cancelsTimersAndWorkers_preservesSettingsAndExternalFiles() =
        runBlocking {
            // Set custom App Settings
            preferencesRepo.setWeightUnit(WeightUnit.LB)
            preferencesRepo.setDefaultRestDurationSeconds(75)
            preferencesRepo.setTheme(AppTheme.LIGHT)

            // Populate permanent tables + Active Workout Draft
            val cat = categoryRepo.create("Full Body")
            val ex = exerciseRepo.create("Squat", ExerciseType.WEIGHTED, listOf(cat.id))
            val plan = planRepo.create("Starter", listOf(ex.id))
            saveSimpleWorkout(plan, listOf(ex.id to 100.0))

            val draft = (WorkoutSessionEngine.startSessionFromPlan(
                plan, 75, clock.now + 5_000L, clock.currentZoneId(), ids,
            ) as EngineResult.Success).value
            draftRepo.saveDraft(draft)

            // Create internal auto backup AND external manual backup file
            assertTrue(autoBackupManager.runAutomaticBackup("TEST") is AutoBackupOutcome.Success)
            assertEquals(1, autoBackupManager.listBackupFiles().size)

            val externalDir = File(tempDir, "user_external_downloads").apply { mkdirs() }
            val externalManualBackup = File(externalDir, "my_manual_backup.gymbackup")
            assertTrue(createManualBackupUseCase { FileOutputStream(externalManualBackup) } is ManualBackupOutcome.Success)
            assertTrue(externalManualBackup.exists())

            // Reset call counters right before Reset All Data so we assert Reset's own cancellations
            retryScheduler.cancelCalls = 0
            restTimerScheduler.cancelCalls = 0

            // Execute Reset All Data
            val resetResult = resetAllDataUseCase()
            assertEquals(ResetAllDataOutcome.Success, resetResult)

            // 1. All 12 Room tables MUST be completely empty
            val dao = db.dataManagementDao()
            assertTrue(dao.getAllCategories().isEmpty())
            assertTrue(dao.getAllExercises().isEmpty())
            assertTrue(dao.getAllExerciseCategories().isEmpty())
            assertTrue(dao.getAllWorkoutPlans().isEmpty())
            assertTrue(dao.getAllWorkoutPlanExercises().isEmpty())
            assertTrue(dao.getAllWorkoutSessions().isEmpty())
            assertTrue(dao.getAllWorkoutSessionExercises().isEmpty())
            assertTrue(dao.getAllWorkoutSets().isEmpty())
            assertTrue(dao.getAllPersonalRecords().isEmpty())
            assertNull(draftRepo.getActiveDraft())

            // 2. All internal automatic backups deleted
            assertTrue(autoBackupManager.listBackupFiles().isEmpty())
            assertNull(metadataStore.getSnapshot().lastSuccessEpochMs)

            // 3. Rest Timer and WorkManager retry worker cancelled
            assertEquals(1, restTimerScheduler.cancelCalls)
            assertEquals(1, retryScheduler.cancelCalls)

            // 4. App Settings in DataStore preserved untouched
            val prefs = preferencesRepo.preferences.first()
            assertEquals(WeightUnit.LB, prefs.weightUnit)
            assertEquals(75, prefs.defaultRestDurationSeconds)
            assertEquals(AppTheme.LIGHT, prefs.theme)

            // 5. External manual backup file untouched and still valid
            assertTrue(externalManualBackup.exists())
            assertTrue(BackupArchiveCodec.readAndValidate(externalManualBackup) is BackupArchiveReadResult.Valid)
        }

    // ── Helper ───────────────────────────────────────────────────────────────

    private suspend fun saveSimpleWorkout(
        plan: com.cycoel.gymtracker.domain.model.WorkoutPlan,
        weightsByExerciseId: List<Pair<String, Double>>,
    ) {
        clock.now += 60_000L
        var draft = (WorkoutSessionEngine.startSessionFromPlan(
            plan, 180, clock.now, clock.currentZoneId(), ids,
        ) as EngineResult.Success).value
        weightsByExerciseId.forEach { (exId, kg) ->
            val draftEx = draft.exercises.first { it.exerciseId == exId }
            val setId = draftEx.sets[0].id
            draft = (WorkoutSessionEngine.updateSet(
                draft, draftEx.id, setId,
                weightMg = WeightConverter.kgToMg(kg), updateWeightMg = true,
                reps = 8, updateReps = true, nowEpochMs = clock.now + 5_000L,
            ) as EngineResult.Success).value
            draft = (WorkoutSessionEngine.toggleCompleteSet(
                draft, draftEx.id, setId, 180, clock.now + 10_000L,
            ) as EngineResult.Success).value.first
        }
        draftRepo.saveDraft(draft)
        clock.now += 600_000L
        val res = finalizeUseCase()
        assertTrue(res is EngineResult.Success)
    }
}
