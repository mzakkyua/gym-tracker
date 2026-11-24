package com.cycoel.gymtracker.domain.datamanagement

import com.cycoel.gymtracker.data.backup.AutomaticBackupManager
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupRetryScheduler
import com.cycoel.gymtracker.data.backup.DataManagementOperationLock
import com.cycoel.gymtracker.data.local.dao.DataManagementDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ResetAllDataOutcome {
    data object Success : ResetAllDataOutcome
    data class Failure(val reason: String) : ResetAllDataOutcome
}

/**
 * Permanently resets all workout data (PRD §5.18; HANDOFF §7):
 * - Cancels active Rest Timer alarms, pending Undo deletions, and WorkManager backup retries.
 * - Clears all 12 Room tables (History, Plans, Exercises, Categories, PRs, and Active Workout Draft).
 * - Deletes all internal automatic backups (and temporary safety/staging archives).
 * - Preserves App Settings (`UserPreferences` in DataStore) and external user manual backup files.
 */
class ResetAllDataUseCase @Inject constructor(
    private val transactionRunner: DatabaseTransactionRunner,
    private val dataManagementDao: DataManagementDao,
    private val automaticBackupManager: AutomaticBackupManager,
    private val directoryProvider: BackupDirectoryProvider,
    private val retryScheduler: BackupRetryScheduler,
    private val restTimerScheduler: RestTimerScheduler,
    private val pendingDeletionCoordinator: PendingSessionDeletionCoordinator,
    private val operationLock: DataManagementOperationLock,
) {
    suspend operator fun invoke(): ResetAllDataOutcome = withContext(Dispatchers.IO) {
        operationLock.mutex.withLock {
            try {
                // Cancel active Rest Timer alarm, pending Undo timer, and retry WorkManager job
                pendingDeletionCoordinator.undoDelete()
                restTimerScheduler.cancel()
                retryScheduler.cancelRetry()

                // Atomically clear all 12 tables (draft + 9 permanent tables child -> parent)
                transactionRunner.runInTransaction {
                    dataManagementDao.deleteAllActiveDrafts()
                    dataManagementDao.deleteAllPersonalRecords()
                    dataManagementDao.deleteAllWorkoutSets()
                    dataManagementDao.deleteAllWorkoutSessionExercises()
                    dataManagementDao.deleteAllWorkoutSessions()
                    dataManagementDao.deleteAllWorkoutPlanExercises()
                    dataManagementDao.deleteAllWorkoutPlans()
                    dataManagementDao.deleteAllExerciseCategories()
                    dataManagementDao.deleteAllExercises()
                    dataManagementDao.deleteAllCategories()
                }

                // Clear all internal automatic backups & temporary backup files; keep UserPreferences untouched
                automaticBackupManager.deleteAllAutoBackups()
                directoryProvider.safetyBackupDir().listFiles()?.forEach { it.delete() }
                directoryProvider.stagingDir().listFiles()?.forEach { it.delete() }

                ResetAllDataOutcome.Success
            } catch (t: Throwable) {
                ResetAllDataOutcome.Failure(t.message ?: "Failed to reset data.")
            }
        }
    }
}
