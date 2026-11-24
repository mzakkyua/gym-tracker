package com.cycoel.gymtracker.core.i18n

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.R
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.backup.AutoBackupStatusMetadata
import com.cycoel.gymtracker.data.backup.AutomaticBackupManager
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupMetadataStore
import com.cycoel.gymtracker.data.backup.BackupRetryScheduler
import com.cycoel.gymtracker.data.backup.BackupSnapshotBuilder
import com.cycoel.gymtracker.data.backup.DataManagementOperationLock
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.data.preferences.DataStorePreferencesRepository
import com.cycoel.gymtracker.data.repository.RoomExerciseRepository
import com.cycoel.gymtracker.data.repository.RoomPersonalRecordRepository
import com.cycoel.gymtracker.data.repository.RoomWorkoutPlanRepository
import com.cycoel.gymtracker.data.repository.RoomWorkoutSessionRepository
import com.cycoel.gymtracker.domain.datamanagement.ResetAllDataOutcome
import com.cycoel.gymtracker.domain.datamanagement.ResetAllDataUseCase
import com.cycoel.gymtracker.domain.history.DeleteWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import java.io.File
import java.nio.file.Files
import java.time.ZoneId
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalizationAndM7RegressionTest {

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var dsScope: CoroutineScope
    private lateinit var db: GymTrackerDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = Files.createTempDirectory("gym_m7_reg_test").toFile()
        dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        db = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        dsScope.cancel()
        tempDir.deleteRecursively()
    }

    @Test
    fun localizedContext_resolvesIndonesianAndEnglishResourcesCorrectly() {
        val idCtx = AppLocaleManager.localizedContext(context, AppLanguage.INDONESIAN)
        val enCtx = AppLocaleManager.localizedContext(context, AppLanguage.ENGLISH)

        assertEquals("Pilih bahasa", idCtx.getString(R.string.onboarding_language_title))
        assertEquals("Lewati setup", idCtx.getString(R.string.onboarding_skip))
        assertEquals("Waktu istirahat selesai", idCtx.getString(R.string.rest_timer_finished_title))

        assertEquals("Choose language", enCtx.getString(R.string.onboarding_language_title))
        assertEquals("Skip setup", enCtx.getString(R.string.onboarding_skip))
        assertEquals("Rest timer finished", enCtx.getString(R.string.rest_timer_finished_title))
    }

    @Test
    fun autoStartRestTimer_disabled_completesSetWithoutStartingTimer() {
        val ids = object : IdGenerator {
            private var n = 0
            override fun nextId(): String = "m7_eng_${++n}"
        }
        val clock = object : ClockProvider {
            override fun nowEpochMs(): Long = 1_700_000_000_000L
            override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
        }
        val tx = RoomDatabaseTransactionRunner(db)
        val exRepo = RoomExerciseRepository(db.exerciseDao(), tx, ids, clock)
        val planRepo = RoomWorkoutPlanRepository(db.workoutPlanDao(), db.exerciseDao(), tx, ids, clock)

        runBlocking {
            val bench = exRepo.create("Bench Press", ExerciseType.WEIGHTED, emptyList())
            val plan = planRepo.create("Push", listOf(bench.id))
            var draft = (WorkoutSessionEngine.startSessionFromPlan(
                plan, 180, clock.nowEpochMs(), clock.currentZoneId(), ids,
            ) as EngineResult.Success).value
            val exId = draft.exercises[0].id
            val setId = draft.exercises[0].sets[0].id
            draft = (WorkoutSessionEngine.updateSet(
                draft, exId, setId,
                weightMg = WeightConverter.kgToMg(60.0), updateWeightMg = true,
                reps = 10, updateReps = true, nowEpochMs = clock.nowEpochMs() + 1_000L,
            ) as EngineResult.Success).value

            val (afterComplete, didStart) = (WorkoutSessionEngine.toggleCompleteSet(
                draft = draft,
                draftExerciseId = exId,
                setId = setId,
                defaultRestDurationSeconds = 180,
                nowEpochMs = clock.nowEpochMs() + 2_000L,
                autoStartRestTimer = false,
            ) as EngineResult.Success).value

            assertTrue(afterComplete.exercises[0].sets[0].isCompleted)
            assertFalse(didStart)
            assertEquals(RestTimerStatus.IDLE, afterComplete.timerStatus)
        }
    }

    @Test
    fun resetAllData_preservesAllM7PreferencesIncludingOnboardingCompletedAndAutoStart() = runBlocking {
        val prefsRepo = DataStorePreferencesRepository(
            PreferenceDataStoreFactory.create(
                scope = dsScope,
                produceFile = { File(tempDir, "m7_prefs.preferences_pb") },
            ),
        )
        prefsRepo.setLanguage(AppLanguage.ENGLISH)
        prefsRepo.setTheme(AppTheme.DARK)
        prefsRepo.setWeightUnit(WeightUnit.LB)
        prefsRepo.setDefaultRestDurationSeconds(90)
        prefsRepo.setAutoStartRestTimer(false)
        prefsRepo.setRestTimerAudioEnabled(false)
        prefsRepo.setOnboardingCompleted(true)

        val tx = RoomDatabaseTransactionRunner(db)
        val clock = object : ClockProvider {
            override fun nowEpochMs(): Long = 1_700_000_000_000L
            override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
        }
        val ids = object : IdGenerator {
            private var n = 0
            override fun nextId(): String = "m7_rst_${++n}"
        }
        val dirProvider = object : BackupDirectoryProvider {
            override fun autoBackupDir(): File = File(tempDir, "auto").apply { mkdirs() }
            override fun safetyBackupDir(): File = File(tempDir, "safety").apply { mkdirs() }
            override fun stagingDir(): File = File(tempDir, "staging").apply { mkdirs() }
        }
        val metaStore = object : BackupMetadataStore {
            private val s = MutableStateFlow(AutoBackupStatusMetadata())
            override val status: Flow<AutoBackupStatusMetadata> = s
            override suspend fun getSnapshot() = s.value
            override suspend fun recordSuccess(epochMs: Long, localDateIso: String) {}
            override suspend fun recordFailure(epochMs: Long, message: String, retryScheduled: Boolean) {}
            override suspend fun clear() { s.value = AutoBackupStatusMetadata() }
        }
        val retry = object : BackupRetryScheduler {
            override fun scheduleRetry() = Unit
            override fun cancelRetry() = Unit
        }
        val timer = object : RestTimerScheduler {
            override fun schedule(dueAtEpochMs: Long) = RestTimerScheduleMode.EXACT
            override fun cancel() = Unit
            override fun canScheduleExactAlarms() = true
            override fun hasNotificationPermission() = true
        }
        val lock = DataManagementOperationLock()
        val sessionRepo = RoomWorkoutSessionRepository(db.workoutSessionDao(), tx)
        val prRepo = RoomPersonalRecordRepository(db.personalRecordDao(), tx)
        val pendingDel = PendingSessionDeletionCoordinator(DeleteWorkoutSessionUseCase(tx, sessionRepo, prRepo, ids))
        val autoMgr = AutomaticBackupManager(
            BackupSnapshotBuilder(tx, db.dataManagementDao(), clock),
            dirProvider, metaStore, retry, lock, clock, ids,
        )
        val resetUseCase = ResetAllDataUseCase(
            tx, db.dataManagementDao(), autoMgr, dirProvider, retry, timer, pendingDel, lock,
        )

        assertEquals(ResetAllDataOutcome.Success, resetUseCase())

        val afterReset = prefsRepo.preferences.first()
        assertEquals(AppLanguage.ENGLISH, afterReset.language)
        assertEquals(AppTheme.DARK, afterReset.theme)
        assertEquals(WeightUnit.LB, afterReset.weightUnit)
        assertEquals(90, afterReset.defaultRestDurationSeconds)
        assertFalse(afterReset.autoStartRestTimer)
        assertFalse(afterReset.restTimerAudioEnabled)
        assertTrue("Onboarding must NOT re-trigger after Reset All Data", afterReset.onboardingCompleted)
    }
}
