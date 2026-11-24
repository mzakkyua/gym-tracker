package com.cycoel.gymtracker.domain.datamanagement

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.backup.BackupArchiveCodec
import com.cycoel.gymtracker.data.backup.BackupArchiveReadResult
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupFormatSpec
import com.cycoel.gymtracker.data.backup.BackupPreview
import com.cycoel.gymtracker.data.backup.BackupSnapshotBuilder
import com.cycoel.gymtracker.data.backup.DataManagementOperationLock
import com.cycoel.gymtracker.data.backup.ValidatedBackupEntities
import com.cycoel.gymtracker.data.local.dao.DataManagementDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface BackupInspectOutcome {
    data class Valid(
        val stagedFile: File,
        val preview: BackupPreview,
    ) : BackupInspectOutcome

    data class Invalid(val reason: String) : BackupInspectOutcome
}

sealed interface RestoreBackupOutcome {
    data class Success(val preview: BackupPreview) : RestoreBackupOutcome
    data class Failure(
        val reason: String,
        val retainedSafetyBackupFile: File? = null,
    ) : RestoreBackupOutcome
}

/**
 * Pre-flight backup inspection & Atomic Replace All Restore with Safety Backup and rollback
 * (PRD §5.15; TA §9; Decision #4).
 *
 * Guardrails:
 * - Validates format, version, ZIP safety, SHA-256 checksums, counts, enums, and FKs before touching DB.
 * - Creates & verifies a temporary Safety Backup before mutating active DB.
 * - Replaces ONLY the 9 permanent tables atomically inside a single Room transaction.
 * - Preserves Active Workout Draft (`active_workout_draft*`) and App Settings (`UserPreferences`) untouched.
 * - Deletes temporary Safety Backup ONLY after restore transaction succeeds and is verified.
 * - On failure, SQLite rolls back automatically and Safety Backup is retained on disk.
 */
class RestoreBackupUseCase @Inject constructor(
    private val transactionRunner: DatabaseTransactionRunner,
    private val dataManagementDao: DataManagementDao,
    private val workoutSessionRepository: WorkoutSessionRepository,
    private val personalRecordRepository: PersonalRecordRepository,
    private val snapshotBuilder: BackupSnapshotBuilder,
    private val directoryProvider: BackupDirectoryProvider,
    private val operationLock: DataManagementOperationLock,
    private val pendingDeletionCoordinator: PendingSessionDeletionCoordinator,
    private val idGenerator: IdGenerator,
    private val clockProvider: ClockProvider,
) {

    /**
     * Copies a user-selected backup stream into private staging storage (bounded to prevent OOM)
     * and validates it completely before displaying the Restore Preview confirmation modal.
     */
    suspend fun inspectFromStream(
        displayFileName: String,
        openInputStream: () -> InputStream?,
    ): BackupInspectOutcome = withContext(Dispatchers.IO) {
        val stagedFile = File(
            directoryProvider.stagingDir(),
            "restore_stage_${idGenerator.nextId().take(8)}${BackupFormatSpec.FILE_EXTENSION}",
        )
        try {
            val input = openInputStream()
                ?: return@withContext BackupInspectOutcome.Invalid("Unable to open selected backup file.")

            input.use { src ->
                FileOutputStream(stagedFile).use { dst ->
                    val buf = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val read = src.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > BackupFormatSpec.MAX_COMPRESSED_BYTES) {
                            stagedFile.delete()
                            return@withContext BackupInspectOutcome.Invalid(
                                "Selected file exceeds the maximum allowed backup size (50 MB).",
                            )
                        }
                        dst.write(buf, 0, read)
                    }
                    dst.flush()
                }
            }

            when (val readResult = BackupArchiveCodec.readAndValidate(stagedFile)) {
                is BackupArchiveReadResult.Invalid -> {
                    stagedFile.delete()
                    BackupInspectOutcome.Invalid(readResult.reason)
                }
                is BackupArchiveReadResult.Valid -> {
                    BackupInspectOutcome.Valid(
                        stagedFile = stagedFile,
                        preview = buildPreview(displayFileName, readResult.entities),
                    )
                }
            }
        } catch (t: Throwable) {
            stagedFile.delete()
            BackupInspectOutcome.Invalid(t.message ?: "Failed to read backup file.")
        }
    }

    fun inspectFromFile(
        archiveFile: File,
        displayFileName: String = archiveFile.name,
    ): BackupInspectOutcome = when (val readResult = BackupArchiveCodec.readAndValidate(archiveFile)) {
        is BackupArchiveReadResult.Invalid -> BackupInspectOutcome.Invalid(readResult.reason)
        is BackupArchiveReadResult.Valid -> BackupInspectOutcome.Valid(
            stagedFile = archiveFile,
            preview = buildPreview(displayFileName, readResult.entities),
        )
    }

    suspend fun restoreFromStagedFile(
        stagedFile: File,
        displayFileName: String = stagedFile.name,
        deleteStagedAfterward: Boolean = true,
        injectMidTransactionFailureForTest: (suspend () -> Unit)? = null,
    ): RestoreBackupOutcome = withContext(Dispatchers.IO) {
        operationLock.mutex.withLock {
            // 1. Re-validate staged archive before touching anything
            val validated = when (val readResult = BackupArchiveCodec.readAndValidate(stagedFile)) {
                is BackupArchiveReadResult.Invalid -> {
                    if (deleteStagedAfterward) stagedFile.delete()
                    return@withLock RestoreBackupOutcome.Failure(reason = readResult.reason)
                }
                is BackupArchiveReadResult.Valid -> readResult.entities
            }

            // Commit or discard any pending undo deletions before snapshot/restore
            pendingDeletionCoordinator.commitActiveNow()

            // 2. Create & verify Safety Backup of current active data BEFORE mutating DB
            val safetyFile = File(
                directoryProvider.safetyBackupDir(),
                "safety_${clockProvider.nowEpochMs()}_${idGenerator.nextId().take(6)}${BackupFormatSpec.FILE_EXTENSION}",
            )
            try {
                val currentSnapshot = snapshotBuilder.buildSnapshot(backupType = "SAFETY")
                BackupArchiveCodec.writeVerifiedArchiveAtomically(currentSnapshot, safetyFile)
            } catch (t: Throwable) {
                safetyFile.delete()
                if (deleteStagedAfterward) stagedFile.delete()
                return@withLock RestoreBackupOutcome.Failure(
                    reason = "Could not create Safety Backup before restore: ${t.message ?: "I/O error"}. Current data was not modified.",
                )
            }

            // 3. Execute atomic Replace All of the 9 permanent tables (leaving Active Draft & Settings untouched)
            try {
                transactionRunner.runInTransaction {
                    // Delete strictly child -> parent (honors workout_plan_exercises ON DELETE RESTRICT)
                    dataManagementDao.deleteAllPersonalRecords()
                    dataManagementDao.deleteAllWorkoutSets()
                    dataManagementDao.deleteAllWorkoutSessionExercises()
                    dataManagementDao.deleteAllWorkoutSessions()
                    dataManagementDao.deleteAllWorkoutPlanExercises()
                    dataManagementDao.deleteAllWorkoutPlans()
                    dataManagementDao.deleteAllExerciseCategories()
                    dataManagementDao.deleteAllExercises()
                    dataManagementDao.deleteAllCategories()

                    // Insert strictly parent -> child
                    if (validated.categories.isNotEmpty()) {
                        dataManagementDao.insertCategories(validated.categories)
                    }
                    if (validated.exercises.isNotEmpty()) {
                        dataManagementDao.insertExercises(validated.exercises)
                    }
                    if (validated.exerciseCategories.isNotEmpty()) {
                        dataManagementDao.insertExerciseCategories(validated.exerciseCategories)
                    }
                    if (validated.workoutPlans.isNotEmpty()) {
                        dataManagementDao.insertWorkoutPlans(validated.workoutPlans)
                    }
                    if (validated.planExercises.isNotEmpty()) {
                        dataManagementDao.insertWorkoutPlanExercises(validated.planExercises)
                    }
                    if (validated.workoutSessions.isNotEmpty()) {
                        dataManagementDao.insertWorkoutSessions(validated.workoutSessions)
                    }
                    if (validated.sessionExercises.isNotEmpty()) {
                        dataManagementDao.insertWorkoutSessionExercises(validated.sessionExercises)
                    }
                    if (validated.workoutSets.isNotEmpty()) {
                        dataManagementDao.insertWorkoutSets(validated.workoutSets)
                    }

                    // Test hook for simulating mid-transaction failure & verifying rollback + retained Safety Backup
                    injectMidTransactionFailureForTest?.invoke()

                    // Rebuild PR projections deterministically from restored sessions for 100% consistency
                    val restoredSessions = workoutSessionRepository.getAll()
                    val rebuilt = PersonalRecordCalculator.rebuildAll(restoredSessions, idGenerator)
                    val allRebuiltPrs = rebuilt.projectionsByExercise.values.flatten()
                    personalRecordRepository.replaceAll(allRebuiltPrs)
                }

                // 4. Restore succeeded & committed — safe to clean up temporary Safety Backup & staged file
                safetyFile.delete()
                if (deleteStagedAfterward) stagedFile.delete()

                RestoreBackupOutcome.Success(buildPreview(displayFileName, validated))
            } catch (t: Throwable) {
                // Transaction rolled back automatically by Room; RETAIN Safety Backup on disk (PRD §5.15; TA §9)
                if (deleteStagedAfterward) stagedFile.delete()
                RestoreBackupOutcome.Failure(
                    reason = "Restore failed and was rolled back (${t.message ?: "database error"}). A Safety Backup was retained.",
                    retainedSafetyBackupFile = safetyFile.takeIf { it.exists() },
                )
            }
        }
    }

    fun listRetainedSafetyBackups(): List<File> =
        directoryProvider.safetyBackupDir()
            .listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(BackupFormatSpec.FILE_EXTENSION) }
            .sortedByDescending { it.lastModified() }

    private fun buildPreview(
        displayFileName: String,
        entities: ValidatedBackupEntities,
    ): BackupPreview {
        val m = entities.manifest
        return BackupPreview(
            displayFileName = displayFileName,
            createdAtEpochMs = m.createdAtEpochMs,
            createdAtIso = m.createdAtIso,
            appVersionName = m.appVersionName,
            backupFormatVersion = m.backupFormatVersion,
            roomSchemaVersion = m.roomSchemaVersion,
            sessionCount = m.counts.workoutSessions,
            planCount = m.counts.workoutPlans,
            exerciseCount = m.counts.exercises,
            categoryCount = m.counts.categories,
            setCount = m.counts.workoutSets,
            personalRecordCount = m.counts.personalRecords,
            checksumValid = true,
        )
    }
}
