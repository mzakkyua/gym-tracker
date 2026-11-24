package com.cycoel.gymtracker.data.backup

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstraction for scheduling/canceling WorkManager retry work for failed automatic backups
 * (PRD §5.15; TA §8).
 */
interface BackupRetryScheduler {
    fun scheduleRetry()
    fun cancelRetry()
}

@Singleton
class WorkManagerBackupRetryScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : BackupRetryScheduler {

    override fun scheduleRetry() {
        val request = OneTimeWorkRequestBuilder<AutoBackupRetryWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .addTag(WORK_TAG)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancelRetry() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    companion object {
        const val UNIQUE_WORK_NAME = "gym_tracker_auto_backup_retry"
        const val WORK_TAG = "auto_backup_retry"
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutoBackupWorkerEntryPoint {
    fun automaticBackupManager(): AutomaticBackupManager
}

/**
 * Persistent WorkManager worker that retries failed automatic backups without blocking the UI
 * or touching saved workout sessions (PRD §5.15; TA §8).
 */
class AutoBackupRetryWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val manager = EntryPointAccessors.fromApplication(
            applicationContext,
            AutoBackupWorkerEntryPoint::class.java,
        ).automaticBackupManager()

        return when (val outcome = manager.runAutomaticBackup(trigger = "WORKMANAGER_RETRY", scheduleRetryOnFailure = false)) {
            is AutoBackupOutcome.Success -> {
                Log.i(TAG, "Automatic backup retry succeeded (${outcome.file.name}).")
                Result.success()
            }
            is AutoBackupOutcome.SkippedAlreadyBackedUpToday -> Result.success()
            is AutoBackupOutcome.Failure -> {
                Log.w(TAG, "Automatic backup retry attempt $runAttemptCount failed: ${outcome.reason}")
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        private const val TAG = "AutoBackupRetryWorker"
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
