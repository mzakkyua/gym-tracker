package com.cycoel.gymtracker.domain.datamanagement

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.export.CsvZipExportWriter
import com.cycoel.gymtracker.data.export.ExportDatasetBuilder
import com.cycoel.gymtracker.data.export.ExportFormat
import com.cycoel.gymtracker.data.export.ExportSelection
import com.cycoel.gymtracker.data.export.RawExportSource
import com.cycoel.gymtracker.data.export.XlsxExportWriter
import com.cycoel.gymtracker.data.local.dao.DataManagementDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

sealed interface ExportDataOutcome {
    data class Success(
        val format: ExportFormat,
        val totalRows: Int,
        val byteSize: Long,
    ) : ExportDataOutcome

    data class Failure(val reason: String) : ExportDataOutcome
}

/**
 * Read-only Full or Selective (1 filter) export to CSV (ZIP) or Excel (.xlsx) via Android SAF
 * (PRD §5.16; TA §10). Never modifies source workout data.
 */
class ExportDataUseCase @Inject constructor(
    private val transactionRunner: DatabaseTransactionRunner,
    private val dataManagementDao: DataManagementDao,
    private val workoutSessionRepository: WorkoutSessionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val directoryProvider: BackupDirectoryProvider,
    private val clockProvider: ClockProvider,
    private val idGenerator: IdGenerator,
) {
    fun suggestFileName(format: ExportFormat, selection: ExportSelection): String {
        val date = Instant.ofEpochMilli(clockProvider.nowEpochMs())
            .atZone(clockProvider.currentZoneId())
            .toLocalDate()
        val scope = if (selection is ExportSelection.Full) "full" else "selective"
        val ext = when (format) {
            ExportFormat.CSV_ZIP -> "zip"
            ExportFormat.XLSX -> "xlsx"
        }
        return "gym_export_${scope}_${FILE_DATE_FMT.format(date)}.$ext"
    }

    fun mimeTypeFor(format: ExportFormat): String = when (format) {
        ExportFormat.CSV_ZIP -> "application/zip"
        ExportFormat.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }

    suspend operator fun invoke(
        format: ExportFormat,
        selection: ExportSelection,
        openOutputStream: () -> OutputStream?,
    ): ExportDataOutcome = withContext(Dispatchers.IO) {
        val ext = if (format == ExportFormat.CSV_ZIP) "zip" else "xlsx"
        val stagingFile = File(
            directoryProvider.stagingDir(),
            "export_${idGenerator.nextId().take(8)}.$ext",
        )
        try {
            val prefs = preferencesRepository.preferences.first()
            val rawSource = transactionRunner.runInTransaction {
                RawExportSource(
                    categories = dataManagementDao.getAllCategories(),
                    exercises = dataManagementDao.getAllExercises(),
                    exerciseCategories = dataManagementDao.getAllExerciseCategories(),
                    plans = dataManagementDao.getAllWorkoutPlans(),
                    planExercises = dataManagementDao.getAllWorkoutPlanExercises(),
                    sessions = workoutSessionRepository.getAll(),
                    personalRecords = dataManagementDao.getAllPersonalRecords(),
                )
            }

            val workbook = ExportDatasetBuilder.build(
                source = rawSource,
                selection = selection,
                weightUnit = prefs.weightUnit,
            )

            FileOutputStream(stagingFile).use { fos ->
                when (format) {
                    ExportFormat.CSV_ZIP -> CsvZipExportWriter.write(workbook, fos)
                    ExportFormat.XLSX -> XlsxExportWriter.write(workbook, fos)
                }
            }

            val byteSize = stagingFile.length()
            val dest = openOutputStream()
                ?: return@withContext ExportDataOutcome.Failure("Unable to open export destination.")

            dest.use { out ->
                FileInputStream(stagingFile).use { src ->
                    src.copyTo(out, bufferSize = 32 * 1024)
                }
                out.flush()
            }

            ExportDataOutcome.Success(
                format = format,
                totalRows = workbook.totalRowCount,
                byteSize = byteSize,
            )
        } catch (t: Throwable) {
            ExportDataOutcome.Failure(t.message ?: "Export failed.")
        } finally {
            stagingFile.delete()
        }
    }

    companion object {
        private val FILE_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    }
}
