package com.cycoel.gymtracker.feature.datamanagement

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.backup.AutoBackupStatusMetadata
import com.cycoel.gymtracker.data.backup.AutomaticBackupManager
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupMetadataStore
import com.cycoel.gymtracker.data.backup.BackupRetryScheduler
import com.cycoel.gymtracker.data.backup.BackupSnapshotBuilder
import com.cycoel.gymtracker.data.backup.DataManagementOperationLock
import com.cycoel.gymtracker.data.export.ExportFormat
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.data.preferences.DataStorePreferencesRepository
import com.cycoel.gymtracker.data.repository.RoomActiveDraftRepository
import com.cycoel.gymtracker.data.repository.RoomCategoryRepository
import com.cycoel.gymtracker.data.repository.RoomExerciseRepository
import com.cycoel.gymtracker.data.repository.RoomPersonalRecordRepository
import com.cycoel.gymtracker.data.repository.RoomWorkoutPlanRepository
import com.cycoel.gymtracker.data.repository.RoomWorkoutSessionRepository
import com.cycoel.gymtracker.domain.datamanagement.CreateManualBackupUseCase
import com.cycoel.gymtracker.domain.datamanagement.ExportDataUseCase
import com.cycoel.gymtracker.domain.datamanagement.ResetAllDataUseCase
import com.cycoel.gymtracker.domain.datamanagement.RestoreBackupUseCase
import com.cycoel.gymtracker.domain.history.DeleteWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.testing.MainDispatcherRule
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataManagementViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeClock(var now: Long) : ClockProvider {
        override fun nowEpochMs(): Long = now
        override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "vm_dm_${++n}"
    }

    private class TestDirectoryProvider(root: File) : BackupDirectoryProvider {
        private val auto = File(root, "auto").apply { mkdirs() }
        private val safety = File(root, "safety").apply { mkdirs() }
        private val staging = File(root, "staging").apply { mkdirs() }
        override fun autoBackupDir(): File = auto
        override fun safetyBackupDir(): File = safety
        override fun stagingDir(): File = staging
    }

    private class InMemoryMetaStore : BackupMetadataStore {
        private val state = MutableStateFlow(AutoBackupStatusMetadata())
        override val status: Flow<AutoBackupStatusMetadata> = state
        override suspend fun getSnapshot(): AutoBackupStatusMetadata = state.value
        override suspend fun recordSuccess(epochMs: Long, localDateIso: String) {
            state.value = AutoBackupStatusMetadata(epochMs, localDateIso)
        }
        override suspend fun recordFailure(epochMs: Long, message: String, retryScheduled: Boolean) {
            state.value = state.value.copy(lastFailureEpochMs = epochMs, lastFailureMessage = message, retryPending = retryScheduled)
        }
        override suspend fun clear() { state.value = AutoBackupStatusMetadata() }
    }

    private class NoopRetryScheduler : BackupRetryScheduler {
        override fun scheduleRetry() = Unit
        override fun cancelRetry() = Unit
    }

    private class NoopRestTimerScheduler : RestTimerScheduler {
        override fun schedule(dueAtEpochMs: Long) = RestTimerScheduleMode.EXACT
        override fun cancel() = Unit
        override fun canScheduleExactAlarms() = true
        override fun hasNotificationPermission() = true
    }

    private lateinit var tempDir: File
    private lateinit var dsScope: CoroutineScope
    private lateinit var db: GymTrackerDatabase
    private lateinit var exerciseRepo: RoomExerciseRepository
    private lateinit var viewModel: DataManagementViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        tempDir = Files.createTempDirectory("gym_dm_vm_test").toFile()
        dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        db = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val tx = RoomDatabaseTransactionRunner(db)
        val clock = FakeClock(LocalDate.of(2026, 6, 1).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli())
        val ids = SeqIds()
        val dirProvider = TestDirectoryProvider(File(tempDir, "backups"))
        val metaStore = InMemoryMetaStore()
        val retryScheduler = NoopRetryScheduler()
        val restTimerScheduler = NoopRestTimerScheduler()
        val lock = DataManagementOperationLock()
        val prefs = DataStorePreferencesRepository(
            PreferenceDataStoreFactory.create(
                scope = dsScope,
                produceFile = { File(tempDir, "prefs.preferences_pb") },
            ),
        )

        exerciseRepo = RoomExerciseRepository(db.exerciseDao(), tx, ids, clock)
        val sessionRepo = RoomWorkoutSessionRepository(db.workoutSessionDao(), tx)
        val prRepo = RoomPersonalRecordRepository(db.personalRecordDao(), tx)
        val pendingDel = PendingSessionDeletionCoordinator(DeleteWorkoutSessionUseCase(tx, sessionRepo, prRepo, ids))
        val snapshotBuilder = BackupSnapshotBuilder(tx, db.dataManagementDao(), clock)

        val autoBackupManager = AutomaticBackupManager(
            snapshotBuilder, dirProvider, metaStore, retryScheduler, lock, clock, ids,
        )
        val manualBackupUseCase = CreateManualBackupUseCase(snapshotBuilder, dirProvider, lock, clock, ids)
        val restoreUseCase = RestoreBackupUseCase(
            tx, db.dataManagementDao(), sessionRepo, prRepo, snapshotBuilder, dirProvider, lock, pendingDel, ids, clock,
        )
        val exportUseCase = ExportDataUseCase(
            tx, db.dataManagementDao(), sessionRepo, prefs, dirProvider, clock, ids,
        )
        val resetUseCase = ResetAllDataUseCase(
            tx, db.dataManagementDao(), autoBackupManager, dirProvider, retryScheduler, restTimerScheduler, pendingDel, lock,
        )

        viewModel = DataManagementViewModel(
            automaticBackupManager = autoBackupManager,
            createManualBackupUseCase = manualBackupUseCase,
            restoreBackupUseCase = restoreUseCase,
            exportDataUseCase = exportUseCase,
            resetAllDataUseCase = resetUseCase,
            workoutSessionRepository = sessionRepo,
            exerciseRepository = exerciseRepo,
            clockProvider = clock,
        )
    }

    @After
    fun tearDown() {
        db.close()
        dsScope.cancel()
        tempDir.deleteRecursively()
    }

    @Test
    fun resetAllData_enforcesTwoStages_andRequiresExactUppercaseRESETPhrase() = runTest {
        exerciseRepo.create("Bench Press", ExerciseType.WEIGHTED, emptyList())
        val collector = launch { viewModel.uiState.collect() }

        fun awaitUiState(predicate: (DataManagementUiState) -> Boolean) {
            val deadline = System.currentTimeMillis() + 3_000L
            while (!predicate(viewModel.uiState.value) && System.currentTimeMillis() < deadline) {
                advanceUntilIdle()
                Thread.sleep(15)
            }
            advanceUntilIdle()
        }

        // Stage 1
        viewModel.onRequestResetAllData()
        awaitUiState { it.resetStage == ResetDialogStage.STAGE_1_EXPLAIN }
        assertEquals(ResetDialogStage.STAGE_1_EXPLAIN, viewModel.uiState.value.resetStage)
        assertFalse(viewModel.uiState.value.isResetPhraseValid)

        // Stage 2
        viewModel.onProceedToResetStage2()
        awaitUiState { it.resetStage == ResetDialogStage.STAGE_2_CONFIRM_TEXT }
        assertEquals(ResetDialogStage.STAGE_2_CONFIRM_TEXT, viewModel.uiState.value.resetStage)

        // Reject lowercase, partial, and trailing space
        listOf("", "reset", "RESE", "RESET ", " RESET").forEach { invalid ->
            viewModel.onResetConfirmationInputChange(invalid)
            awaitUiState { it.resetConfirmationInput == invalid }
            assertFalse("Expected '$invalid' to be invalid", viewModel.uiState.value.isResetPhraseValid)
            viewModel.onConfirmResetAllData()
            advanceUntilIdle()
            // Data must NOT be deleted
            assertEquals(1, db.dataManagementDao().getAllExercises().size)
        }

        // Exact "RESET" enables and executes Reset All Data
        viewModel.onResetConfirmationInputChange("RESET")
        awaitUiState { it.isResetPhraseValid }
        assertTrue(viewModel.uiState.value.isResetPhraseValid)

        viewModel.onConfirmResetAllData()
        awaitUiState { it.resetStage == ResetDialogStage.NONE && !it.isBusy && it.userMessage != null }

        assertEquals(0, db.dataManagementDao().getAllExercises().size)
        assertEquals(ResetDialogStage.NONE, viewModel.uiState.value.resetStage)

        collector.cancel()
    }

    @Test
    fun exportConfig_emitsCorrectSafEventAndMimeType_forCsvZipAndXlsx() = runTest {
        val collector = launch { viewModel.uiState.collect() }
        val events = mutableListOf<DataManagementEvent>()
        val eventJob = launch { viewModel.events.collect { events += it } }
        advanceUntilIdle()

        // CSV ZIP Full Export
        viewModel.onOpenExportDialog()
        viewModel.onSelectExportFormat(ExportFormat.CSV_ZIP)
        viewModel.onSelectExportScope(ExportScopeOption.FULL)
        viewModel.onConfirmExportConfig()
        advanceUntilIdle()

        // Excel Selective Date Range Export
        viewModel.onOpenExportDialog()
        viewModel.onSelectExportFormat(ExportFormat.XLSX)
        viewModel.onSelectExportScope(ExportScopeOption.DATE_RANGE)
        viewModel.onSetExportDateRange(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31))
        viewModel.onConfirmExportConfig()
        advanceUntilIdle()

        assertEquals(2, events.size)
        val csvEv = events[0] as DataManagementEvent.LaunchExportSaf
        assertEquals("application/zip", csvEv.mimeType)
        assertTrue(csvEv.suggestedFileName.endsWith(".zip"))

        val xlsxEv = events[1] as DataManagementEvent.LaunchExportSaf
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsxEv.mimeType)
        assertTrue(xlsxEv.suggestedFileName.endsWith(".xlsx"))
        assertTrue(xlsxEv.suggestedFileName.contains("selective"))

        collector.cancel()
        eventJob.cancel()
    }
}
