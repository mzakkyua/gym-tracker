package com.cycoel.gymtracker.domain.datamanagement

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.backup.BackupArchiveCodec
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupFormatSpec
import com.cycoel.gymtracker.data.backup.BackupSnapshotBuilder
import com.cycoel.gymtracker.data.backup.DataManagementOperationLock
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ManualBackupOutcome {
    data class Success(val sessionCount: Int, val byteSize: Long) : ManualBackupOutcome
    data class Failure(val reason: String) : ManualBackupOutcome
}

/**
 * Writes a verified manual `.gymbackup` archive to a user-selected Android SAF [OutputStream]
 * (PRD §5.15; TA §9). Excludes Active Workout Draft and App Settings.
 */
class CreateManualBackupUseCase @Inject constructor(
    private val snapshotBuilder: BackupSnapshotBuilder,
    private val directoryProvider: BackupDirectoryProvider,
    private val operationLock: DataManagementOperationLock,
    private val clockProvider: ClockProvider,
    private val idGenerator: IdGenerator,
) {
    fun suggestDefaultFileName(): String {
        val date = Instant.ofEpochMilli(clockProvider.nowEpochMs())
            .atZone(clockProvider.currentZoneId())
            .toLocalDate()
        return "gym_${FILE_DATE_FMT.format(date)}${BackupFormatSpec.FILE_EXTENSION}"
    }

    suspend operator fun invoke(openOutputStream: () -> OutputStream?): ManualBackupOutcome =
        withContext(Dispatchers.IO) {
            operationLock.mutex.withLock {
                val stagingFile = File(
                    directoryProvider.stagingDir(),
                    "manual_${idGenerator.nextId().take(8)}${BackupFormatSpec.FILE_EXTENSION}",
                )
                try {
                    val payload = snapshotBuilder.buildSnapshot(backupType = "MANUAL")
                    // Write and post-verify locally before streaming to user destination
                    BackupArchiveCodec.writeVerifiedArchiveAtomically(payload, stagingFile)
                    val byteSize = stagingFile.length()

                    val output = openOutputStream()
                        ?: return@withLock ManualBackupOutcome.Failure("Unable to open destination file.")

                    output.use { dest ->
                        FileInputStream(stagingFile).use { src ->
                            src.copyTo(dest, bufferSize = 32 * 1024)
                        }
                        dest.flush()
                    }
                    ManualBackupOutcome.Success(
                        sessionCount = payload.manifest.counts.workoutSessions,
                        byteSize = byteSize,
                    )
                } catch (t: Throwable) {
                    ManualBackupOutcome.Failure(t.message ?: "Manual backup failed.")
                } finally {
                    stagingFile.delete()
                }
            }
        }

    companion object {
        private val FILE_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    }
}
