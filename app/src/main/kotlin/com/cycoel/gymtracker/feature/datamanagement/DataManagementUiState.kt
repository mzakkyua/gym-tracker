package com.cycoel.gymtracker.feature.datamanagement

import com.cycoel.gymtracker.data.backup.BackupPreview
import com.cycoel.gymtracker.data.export.ExportFormat
import com.cycoel.gymtracker.domain.history.HistoryFilterOption
import java.io.File
import java.time.LocalDate

enum class ExportScopeOption {
    FULL,
    DATE_RANGE,
    WORKOUT_PLAN,
    EXERCISE,
}

enum class ResetDialogStage {
    NONE,
    STAGE_1_EXPLAIN,
    STAGE_2_CONFIRM_TEXT,
}

data class ExportDialogState(
    val isOpen: Boolean = false,
    val format: ExportFormat = ExportFormat.CSV_ZIP,
    val scope: ExportScopeOption = ExportScopeOption.FULL,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val selectedPlanKey: String? = null,
    val selectedExerciseKey: String? = null,
)

data class PendingRestoreState(
    val stagedFile: File,
    val preview: BackupPreview,
)

data class DataManagementUiState(
    val isBusy: Boolean = false,
    val busyLabel: String? = null,
    val storedAutoBackupCount: Int = 0,
    val maxAutoBackupCount: Int = 7,
    val lastSuccessEpochMs: Long? = null,
    val lastSuccessFormatted: String = "No automatic backup yet",
    val lastFailureMessage: String? = null,
    val retryPending: Boolean = false,
    val retainedSafetyBackupCount: Int = 0,
    val availablePlans: List<HistoryFilterOption> = emptyList(),
    val availableExercises: List<HistoryFilterOption> = emptyList(),
    val pendingRestore: PendingRestoreState? = null,
    val exportDialog: ExportDialogState = ExportDialogState(),
    val resetStage: ResetDialogStage = ResetDialogStage.NONE,
    val resetConfirmationInput: String = "",
    val userMessage: String? = null,
    val errorMessage: String? = null,
) {
    val isResetPhraseValid: Boolean
        get() = resetConfirmationInput == RESET_CONFIRMATION_KEYWORD

    companion object {
        const val RESET_CONFIRMATION_KEYWORD = "RESET"
    }
}
