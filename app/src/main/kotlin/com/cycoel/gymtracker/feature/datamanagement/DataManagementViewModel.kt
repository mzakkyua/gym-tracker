package com.cycoel.gymtracker.feature.datamanagement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.backup.AutoBackupOutcome
import com.cycoel.gymtracker.data.backup.AutomaticBackupManager
import com.cycoel.gymtracker.data.export.ExportFormat
import com.cycoel.gymtracker.data.export.ExportSelection
import com.cycoel.gymtracker.domain.datamanagement.BackupInspectOutcome
import com.cycoel.gymtracker.domain.datamanagement.CreateManualBackupUseCase
import com.cycoel.gymtracker.domain.datamanagement.ExportDataOutcome
import com.cycoel.gymtracker.domain.datamanagement.ExportDataUseCase
import com.cycoel.gymtracker.domain.datamanagement.ManualBackupOutcome
import com.cycoel.gymtracker.domain.datamanagement.ResetAllDataOutcome
import com.cycoel.gymtracker.domain.datamanagement.ResetAllDataUseCase
import com.cycoel.gymtracker.domain.datamanagement.RestoreBackupOutcome
import com.cycoel.gymtracker.domain.datamanagement.RestoreBackupUseCase
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DataManagementEvent {
    data class LaunchManualBackupSaf(val suggestedFileName: String) : DataManagementEvent
    data object LaunchRestoreSaf : DataManagementEvent
    data class LaunchExportSaf(val suggestedFileName: String, val mimeType: String) : DataManagementEvent
}

@HiltViewModel
class DataManagementViewModel @Inject constructor(
    private val automaticBackupManager: AutomaticBackupManager,
    private val createManualBackupUseCase: CreateManualBackupUseCase,
    private val restoreBackupUseCase: RestoreBackupUseCase,
    private val exportDataUseCase: ExportDataUseCase,
    private val resetAllDataUseCase: ResetAllDataUseCase,
    workoutSessionRepository: WorkoutSessionRepository,
    exerciseRepository: ExerciseRepository,
    private val clockProvider: ClockProvider,
) : ViewModel() {

    private data class LocalState(
        val isBusy: Boolean = false,
        val busyLabel: String? = null,
        val pendingRestore: PendingRestoreState? = null,
        val exportDialog: ExportDialogState = ExportDialogState(),
        val pendingExportRequest: Pair<ExportFormat, ExportSelection>? = null,
        val resetStage: ResetDialogStage = ResetDialogStage.NONE,
        val resetConfirmationInput: String = "",
        val userMessage: String? = null,
        val errorMessage: String? = null,
    )

    private val localFlow = MutableStateFlow(LocalState())
    private val _events = MutableSharedFlow<DataManagementEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<DataManagementEvent> = _events.asSharedFlow()

    val uiState: StateFlow<DataManagementUiState> = combine(
        automaticBackupManager.observeOverview(),
        workoutSessionRepository.observeAll(),
        exerciseRepository.observeActiveAndArchived(),
        localFlow,
    ) { overview, sessions, exercises, local ->
        val liveNames = exercises.associate { it.id to it.name }
        val planOptions = HistoryFilterEngine.extractPlanOptions(sessions)
        val exerciseOptions = HistoryFilterEngine.extractExerciseOptions(sessions, liveNames)

        val formattedSuccess = overview.lastSuccessEpochMs?.let { ms ->
            val zdt = Instant.ofEpochMilli(ms).atZone(clockProvider.currentZoneId())
            "Last succeeded: ${TIMESTAMP_FMT.format(zdt)}"
        } ?: "No automatic backup yet"

        DataManagementUiState(
            isBusy = local.isBusy,
            busyLabel = local.busyLabel,
            storedAutoBackupCount = overview.storedBackupCount,
            maxAutoBackupCount = overview.maxRetentionCount,
            lastSuccessEpochMs = overview.lastSuccessEpochMs,
            lastSuccessFormatted = formattedSuccess,
            lastFailureMessage = overview.lastFailureMessage,
            retryPending = overview.retryPending,
            retainedSafetyBackupCount = restoreBackupUseCase.listRetainedSafetyBackups().size,
            availablePlans = planOptions,
            availableExercises = exerciseOptions,
            pendingRestore = local.pendingRestore,
            exportDialog = local.exportDialog,
            resetStage = local.resetStage,
            resetConfirmationInput = local.resetConfirmationInput,
            userMessage = local.userMessage,
            errorMessage = local.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DataManagementUiState(),
    )

    // ── Automatic Backup Manual Trigger ──────────────────────────────────────

    fun onRunAutoBackupNow() {
        if (localFlow.value.isBusy) return
        viewModelScope.launch {
            localFlow.update { it.copy(isBusy = true, busyLabel = "Creating automatic backup...") }
            when (val outcome = automaticBackupManager.runAutomaticBackup(trigger = "MANUAL_TRIGGER")) {
                is AutoBackupOutcome.Success -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            userMessage = "Automatic backup saved (${outcome.retainedCount} of 7 stored).",
                        )
                    }
                }
                is AutoBackupOutcome.SkippedAlreadyBackedUpToday -> {
                    localFlow.update { it.copy(isBusy = false, busyLabel = null) }
                }
                is AutoBackupOutcome.Failure -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            errorMessage = "Automatic backup failed: ${outcome.reason}",
                        )
                    }
                }
            }
        }
    }

    // ── Manual Backup (SAF) ──────────────────────────────────────────────────

    fun onRequestManualBackup() {
        if (localFlow.value.isBusy) return
        _events.tryEmit(
            DataManagementEvent.LaunchManualBackupSaf(createManualBackupUseCase.suggestDefaultFileName()),
        )
    }

    fun onManualBackupDestinationSelected(openOutputStream: () -> OutputStream?) {
        if (localFlow.value.isBusy) return
        viewModelScope.launch {
            localFlow.update { it.copy(isBusy = true, busyLabel = "Creating manual backup...") }
            when (val outcome = createManualBackupUseCase(openOutputStream)) {
                is ManualBackupOutcome.Success -> {
                    val kb = (outcome.byteSize / 1024L).coerceAtLeast(1L)
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            userMessage = "Manual backup saved (${outcome.sessionCount} sessions · ${kb} KB).",
                        )
                    }
                }
                is ManualBackupOutcome.Failure -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            errorMessage = outcome.reason,
                        )
                    }
                }
            }
        }
    }

    // ── Restore (SAF -> Inspect -> Preview -> Atomic Replace All) ────────────

    fun onRequestRestore() {
        if (localFlow.value.isBusy) return
        _events.tryEmit(DataManagementEvent.LaunchRestoreSaf)
    }

    fun onRestoreFileSelected(
        displayFileName: String,
        openInputStream: () -> InputStream?,
    ) {
        if (localFlow.value.isBusy) return
        viewModelScope.launch {
            localFlow.update { it.copy(isBusy = true, busyLabel = "Validating backup archive...") }
            when (val inspect = restoreBackupUseCase.inspectFromStream(displayFileName, openInputStream)) {
                is BackupInspectOutcome.Valid -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            pendingRestore = PendingRestoreState(
                                stagedFile = inspect.stagedFile,
                                preview = inspect.preview,
                            ),
                        )
                    }
                }
                is BackupInspectOutcome.Invalid -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            errorMessage = inspect.reason,
                        )
                    }
                }
            }
        }
    }

    fun onDismissRestorePreview() {
        val staged = localFlow.value.pendingRestore?.stagedFile
        staged?.delete()
        localFlow.update { it.copy(pendingRestore = null) }
    }

    fun onConfirmRestore() {
        val pending = localFlow.value.pendingRestore ?: return
        if (localFlow.value.isBusy) return
        viewModelScope.launch {
            localFlow.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Creating Safety Backup & restoring...",
                    pendingRestore = null,
                )
            }
            when (
                val outcome = restoreBackupUseCase.restoreFromStagedFile(
                    stagedFile = pending.stagedFile,
                    displayFileName = pending.preview.displayFileName,
                )
            ) {
                is RestoreBackupOutcome.Success -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            userMessage = "Restore complete (${outcome.preview.sessionCount} sessions · ${outcome.preview.planCount} plans). Draft and Settings unchanged.",
                        )
                    }
                }
                is RestoreBackupOutcome.Failure -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            errorMessage = outcome.reason,
                        )
                    }
                }
            }
        }
    }

    // ── Export (CSV ZIP & Excel .xlsx; Full / Selective 1-filter) ────────────

    fun onOpenExportDialog() {
        if (localFlow.value.isBusy) return
        localFlow.update {
            it.copy(
                exportDialog = ExportDialogState(isOpen = true),
            )
        }
    }

    fun onDismissExportDialog() {
        localFlow.update { it.copy(exportDialog = it.exportDialog.copy(isOpen = false)) }
    }

    fun onSelectExportFormat(format: ExportFormat) {
        localFlow.update { it.copy(exportDialog = it.exportDialog.copy(format = format)) }
    }

    fun onSelectExportScope(scope: ExportScopeOption) {
        val state = uiState.value
        val today = Instant.ofEpochMilli(clockProvider.nowEpochMs())
            .atZone(clockProvider.currentZoneId())
            .toLocalDate()
        localFlow.update { current ->
            val dlg = current.exportDialog
            current.copy(
                exportDialog = dlg.copy(
                    scope = scope,
                    startDate = if (scope == ExportScopeOption.DATE_RANGE) {
                        dlg.startDate ?: today.minusDays(29)
                    } else {
                        dlg.startDate
                    },
                    endDate = if (scope == ExportScopeOption.DATE_RANGE) {
                        dlg.endDate ?: today
                    } else {
                        dlg.endDate
                    },
                    selectedPlanKey = if (scope == ExportScopeOption.WORKOUT_PLAN) {
                        dlg.selectedPlanKey ?: state.availablePlans.firstOrNull()?.key
                    } else {
                        dlg.selectedPlanKey
                    },
                    selectedExerciseKey = if (scope == ExportScopeOption.EXERCISE) {
                        dlg.selectedExerciseKey ?: state.availableExercises.firstOrNull()?.key
                    } else {
                        dlg.selectedExerciseKey
                    },
                ),
            )
        }
    }

    fun onSetExportDateRange(start: LocalDate?, end: LocalDate?) {
        localFlow.update {
            it.copy(exportDialog = it.exportDialog.copy(startDate = start, endDate = end ?: start))
        }
    }

    fun onSetExportPlanKey(planKey: String) {
        localFlow.update { it.copy(exportDialog = it.exportDialog.copy(selectedPlanKey = planKey)) }
    }

    fun onSetExportExerciseKey(exerciseKey: String) {
        localFlow.update { it.copy(exportDialog = it.exportDialog.copy(selectedExerciseKey = exerciseKey)) }
    }

    fun onConfirmExportConfig() {
        val dlg = localFlow.value.exportDialog
        val selection: ExportSelection = when (dlg.scope) {
            ExportScopeOption.FULL -> ExportSelection.Full
            ExportScopeOption.DATE_RANGE -> {
                val s = dlg.startDate
                val e = dlg.endDate ?: s
                if (s == null || e == null) {
                    localFlow.update { it.copy(errorMessage = "Select a date range to export.") }
                    return
                }
                ExportSelection.ByDateRange(s, e)
            }
            ExportScopeOption.WORKOUT_PLAN -> {
                val key = dlg.selectedPlanKey
                if (key.isNullOrBlank()) {
                    localFlow.update { it.copy(errorMessage = "Select a workout plan to export.") }
                    return
                }
                ExportSelection.ByPlan(key)
            }
            ExportScopeOption.EXERCISE -> {
                val key = dlg.selectedExerciseKey
                if (key.isNullOrBlank()) {
                    localFlow.update { it.copy(errorMessage = "Select an exercise to export.") }
                    return
                }
                ExportSelection.ByExercise(key)
            }
        }

        val suggested = exportDataUseCase.suggestFileName(dlg.format, selection)
        val mime = exportDataUseCase.mimeTypeFor(dlg.format)
        localFlow.update {
            it.copy(
                exportDialog = dlg.copy(isOpen = false),
                pendingExportRequest = dlg.format to selection,
            )
        }
        _events.tryEmit(DataManagementEvent.LaunchExportSaf(suggested, mime))
    }

    fun onExportDestinationSelected(openOutputStream: () -> OutputStream?) {
        val req = localFlow.value.pendingExportRequest ?: return
        if (localFlow.value.isBusy) return
        val (format, selection) = req
        viewModelScope.launch {
            localFlow.update {
                it.copy(
                    isBusy = true,
                    busyLabel = if (format == ExportFormat.XLSX) "Exporting Excel workbook..." else "Exporting CSV ZIP...",
                    pendingExportRequest = null,
                )
            }
            when (val outcome = exportDataUseCase(format, selection, openOutputStream)) {
                is ExportDataOutcome.Success -> {
                    val formatLabel = if (outcome.format == ExportFormat.XLSX) "Excel (.xlsx)" else "CSV (.zip)"
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            userMessage = "$formatLabel exported (${outcome.totalRows} rows).",
                        )
                    }
                }
                is ExportDataOutcome.Failure -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            errorMessage = outcome.reason,
                        )
                    }
                }
            }
        }
    }

    // ── Reset All Data (2-Stage Confirmation + Exact "RESET" Phrase) ─────────

    fun onRequestResetAllData() {
        if (localFlow.value.isBusy) return
        localFlow.update {
            it.copy(
                resetStage = ResetDialogStage.STAGE_1_EXPLAIN,
                resetConfirmationInput = "",
            )
        }
    }

    fun onProceedToResetStage2() {
        localFlow.update {
            it.copy(
                resetStage = ResetDialogStage.STAGE_2_CONFIRM_TEXT,
                resetConfirmationInput = "",
            )
        }
    }

    fun onResetConfirmationInputChange(text: String) {
        localFlow.update { it.copy(resetConfirmationInput = text) }
    }

    fun onDismissResetDialog() {
        localFlow.update {
            it.copy(
                resetStage = ResetDialogStage.NONE,
                resetConfirmationInput = "",
            )
        }
    }

    fun onConfirmResetAllData() {
        val current = localFlow.value
        if (current.isBusy || current.resetStage != ResetDialogStage.STAGE_2_CONFIRM_TEXT) return
        if (current.resetConfirmationInput != DataManagementUiState.RESET_CONFIRMATION_KEYWORD) return

        viewModelScope.launch {
            localFlow.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Resetting all workout data...",
                    resetStage = ResetDialogStage.NONE,
                    resetConfirmationInput = "",
                )
            }
            when (val outcome = resetAllDataUseCase()) {
                is ResetAllDataOutcome.Success -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            userMessage = "All workout data and automatic backups deleted. App Settings preserved.",
                        )
                    }
                }
                is ResetAllDataOutcome.Failure -> {
                    localFlow.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = null,
                            errorMessage = outcome.reason,
                        )
                    }
                }
            }
        }
    }

    fun onConsumeMessages() {
        localFlow.update { it.copy(userMessage = null, errorMessage = null) }
    }

    companion object {
        private val TIMESTAMP_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)
    }
}
