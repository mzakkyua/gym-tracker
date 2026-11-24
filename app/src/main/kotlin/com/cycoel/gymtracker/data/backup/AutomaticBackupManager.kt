package com.cycoel.gymtracker.data.backup

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import java.io.File
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface AutoBackupOutcome {
    data class Success(val file: File, val retainedCount: Int) : AutoBackupOutcome
    data object SkippedAlreadyBackedUpToday : AutoBackupOutcome
    data class Failure(val reason: String) : AutoBackupOutcome
}

data class AutoBackupOverview(
    val storedBackupCount: Int,
    val maxRetentionCount: Int = AutomaticBackupManager.MAX_RETENTION_COUNT,
    val lastSuccessEpochMs: Long? = null,
    val lastFailureMessage: String? = null,
    val retryPending: Boolean = false,
)

/**
 * Manages automatic internal `.gymbackup` snapshots (PRD §5.15; TA §8, §9):
 * - Triggered after each successfully saved workout (never rolls back a workout on failure).
 * - Triggered once per local day on first app open if no successful backup exists today.
 * - Writes atomically via `.tmp` + full SHA-256 verification before renaming.
 * - Retains at most 7 verified backups; NEVER deletes prior backups before the new backup succeeds.
 * - Enqueues WorkManager retry on failure.
 */
@Singleton
class AutomaticBackupManager(
    private val snapshotBuilder: BackupSnapshotBuilder,
    private val directoryProvider: BackupDirectoryProvider,
    private val metadataStore: BackupMetadataStore,
    private val retryScheduler: BackupRetryScheduler,
    private val operationLock: DataManagementOperationLock,
    private val clockProvider: ClockProvider,
    private val idGenerator: IdGenerator,
    private val archiveWriter: (BackupPayloadDto, File) -> Unit,
) {
    @Inject
    constructor(
        snapshotBuilder: BackupSnapshotBuilder,
        directoryProvider: BackupDirectoryProvider,
        metadataStore: BackupMetadataStore,
        retryScheduler: BackupRetryScheduler,
        operationLock: DataManagementOperationLock,
        clockProvider: ClockProvider,
        idGenerator: IdGenerator,
    ) : this(
        snapshotBuilder = snapshotBuilder,
        directoryProvider = directoryProvider,
        metadataStore = metadataStore,
        retryScheduler = retryScheduler,
        operationLock = operationLock,
        clockProvider = clockProvider,
        idGenerator = idGenerator,
        archiveWriter = BackupArchiveCodec::writeVerifiedArchiveAtomically,
    )

    private val refreshTick = MutableStateFlow(0L)

    fun observeOverview(): Flow<AutoBackupOverview> = combine(
        metadataStore.status,
        refreshTick,
    ) { meta, _ ->
        AutoBackupOverview(
            storedBackupCount = listBackupFiles().size,
            maxRetentionCount = MAX_RETENTION_COUNT,
            lastSuccessEpochMs = meta.lastSuccessEpochMs,
            lastFailureMessage = meta.lastFailureMessage,
            retryPending = meta.retryPending,
        )
    }

    suspend fun cleanupOrphanTempFiles() = withContext(Dispatchers.IO) {
        listOf(
            directoryProvider.autoBackupDir(),
            directoryProvider.safetyBackupDir(),
            directoryProvider.stagingDir(),
        ).forEach { dir ->
            dir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }
        }
    }

    suspend fun runAfterSaveBackup(): AutoBackupOutcome =
        runAutomaticBackup(trigger = "AFTER_SAVE", scheduleRetryOnFailure = true)

    suspend fun runDailyBackupIfNeeded(): AutoBackupOutcome = withContext(Dispatchers.IO) {
        val todayIso = currentLocalDateIso()
        val meta = metadataStore.getSnapshot()
        val hasExistingFile = listBackupFiles().isNotEmpty()
        if (meta.lastSuccessLocalDate == todayIso && hasExistingFile) {
            return@withContext AutoBackupOutcome.SkippedAlreadyBackedUpToday
        }
        runAutomaticBackup(trigger = "DAILY", scheduleRetryOnFailure = true)
    }

    suspend fun runAutomaticBackup(
        trigger: String,
        scheduleRetryOnFailure: Boolean = true,
    ): AutoBackupOutcome = withContext(Dispatchers.IO) {
        operationLock.mutex.withLock {
            val nowMs = clockProvider.nowEpochMs()
            val todayIso = currentLocalDateIso(nowMs)
            try {
                val payload = snapshotBuilder.buildSnapshot(backupType = "AUTOMATIC_$trigger")
                val fileName = buildAutoBackupFileName(nowMs)
                val targetFile = File(directoryProvider.autoBackupDir(), fileName)

                // Atomic write + post-write verification; throws if anything fails so prior backups stay intact
                archiveWriter(payload, targetFile)

                if (!targetFile.exists() || targetFile.length() <= 0L) {
                    throw IllegalStateException("Committed backup file is missing or empty.")
                }

                // Prune older backups ONLY AFTER new backup is fully committed & verified (PRD §5.15)
                val retained = pruneRetention()
                metadataStore.recordSuccess(epochMs = nowMs, localDateIso = todayIso)
                retryScheduler.cancelRetry()
                notifyChanged()
                AutoBackupOutcome.Success(file = targetFile, retainedCount = retained.size)
            } catch (t: Throwable) {
                val msg = t.message?.take(200) ?: "Automatic backup failed."
                metadataStore.recordFailure(
                    epochMs = nowMs,
                    message = msg,
                    retryScheduled = scheduleRetryOnFailure,
                )
                if (scheduleRetryOnFailure) {
                    runCatching { retryScheduler.scheduleRetry() }
                }
                notifyChanged()
                AutoBackupOutcome.Failure(msg)
            }
        }
    }

    fun listBackupFiles(): List<File> {
        val dir = directoryProvider.autoBackupDir()
        return dir.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(BackupFormatSpec.FILE_EXTENSION) }
            .sortedByDescending { it.name }
    }

    suspend fun deleteAllAutoBackups() = withContext(Dispatchers.IO) {
        listBackupFiles().forEach { it.delete() }
        directoryProvider.autoBackupDir()
            .listFiles()
            .orEmpty()
            .filter { it.name.endsWith(".tmp") }
            .forEach { it.delete() }
        metadataStore.clear()
        notifyChanged()
    }

    private fun pruneRetention(): List<File> {
        val files = listBackupFiles()
        if (files.size > MAX_RETENTION_COUNT) {
            files.drop(MAX_RETENTION_COUNT).forEach { oldFile ->
                oldFile.delete()
            }
        }
        return listBackupFiles()
    }

    private fun buildAutoBackupFileName(epochMs: Long): String {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(clockProvider.currentZoneId())
        val stamp = FILE_STAMP_FMT.format(zdt)
        val suffix = idGenerator.nextId().replace("-", "").take(6)
        return "auto_${stamp}_$suffix${BackupFormatSpec.FILE_EXTENSION}"
    }

    private fun currentLocalDateIso(epochMs: Long = clockProvider.nowEpochMs()): String =
        Instant.ofEpochMilli(epochMs)
            .atZone(clockProvider.currentZoneId())
            .toLocalDate()
            .toString()

    private fun notifyChanged() {
        refreshTick.value = refreshTick.value + 1L
    }

    companion object {
        const val MAX_RETENTION_COUNT = 7
        private val FILE_STAMP_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.US)
    }
}
