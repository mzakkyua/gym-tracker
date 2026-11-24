package com.cycoel.gymtracker.data.backup

import com.cycoel.gymtracker.BuildConfig
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.local.dao.DataManagementDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import java.time.Instant
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Captures a consistent transactional snapshot of all 9 permanent Room tables
 * (explicitly excluding Active Workout Draft and App Settings — PRD §5.15).
 */
class BackupSnapshotBuilder @Inject constructor(
    private val transactionRunner: DatabaseTransactionRunner,
    private val dataManagementDao: DataManagementDao,
    private val clockProvider: ClockProvider,
) {
    suspend fun buildSnapshot(backupType: String): BackupPayloadDto {
        return transactionRunner.runInTransaction {
            val nowMs = clockProvider.nowEpochMs()
            val zone = clockProvider.currentZoneId()
            val createdAtIso = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
                Instant.ofEpochMilli(nowMs).atZone(zone),
            )

            val categories = dataManagementDao.getAllCategories().map { it.toBackupDto() }
            val exercises = dataManagementDao.getAllExercises().map { it.toBackupDto() }
            val exerciseCategories = dataManagementDao.getAllExerciseCategories().map { it.toBackupDto() }
            val workoutPlans = dataManagementDao.getAllWorkoutPlans().map { it.toBackupDto() }
            val planExercises = dataManagementDao.getAllWorkoutPlanExercises().map { it.toBackupDto() }
            val workoutSessions = dataManagementDao.getAllWorkoutSessions().map { it.toBackupDto() }
            val sessionExercises = dataManagementDao.getAllWorkoutSessionExercises().map { it.toBackupDto() }
            val workoutSets = dataManagementDao.getAllWorkoutSets().map { it.toBackupDto() }
            val personalRecords = dataManagementDao.getAllPersonalRecords().map { it.toBackupDto() }

            val counts = BackupCountsDto(
                categories = categories.size,
                exercises = exercises.size,
                exerciseCategories = exerciseCategories.size,
                workoutPlans = workoutPlans.size,
                planExercises = planExercises.size,
                workoutSessions = workoutSessions.size,
                sessionExercises = sessionExercises.size,
                workoutSets = workoutSets.size,
                personalRecords = personalRecords.size,
            )

            val manifest = BackupManifestDto(
                format = BackupFormatSpec.FORMAT_IDENTIFIER,
                backupFormatVersion = BackupFormatSpec.BACKUP_FORMAT_VERSION,
                roomSchemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                createdAtEpochMs = nowMs,
                createdAtIso = createdAtIso,
                backupType = backupType,
                counts = counts,
            )

            BackupPayloadDto(
                manifest = manifest,
                categories = categories,
                exercises = exercises,
                exerciseCategories = exerciseCategories,
                workoutPlans = workoutPlans,
                planExercises = planExercises,
                workoutSessions = workoutSessions,
                sessionExercises = sessionExercises,
                workoutSets = workoutSets,
                personalRecords = personalRecords,
            )
        }
    }
}
