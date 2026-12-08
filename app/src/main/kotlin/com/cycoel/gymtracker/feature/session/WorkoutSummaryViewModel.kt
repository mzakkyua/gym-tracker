package com.cycoel.gymtracker.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.backup.AutoBackupOutcome
import com.cycoel.gymtracker.data.backup.AutomaticBackupManager
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.pr.NewPersonalRecord
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.FinalizeWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.workout.FinalizedWorkoutResult
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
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

@HiltViewModel
class WorkoutSummaryViewModel(
    private val activeDraftRepository: ActiveDraftRepository,
    private val personalRecordRepository: PersonalRecordRepository,
    private val preferencesRepository: PreferencesRepository,
    private val finalizeWorkoutSessionUseCase: FinalizeWorkoutSessionUseCase,
    private val restTimerScheduler: RestTimerScheduler,
    private val idGenerator: IdGenerator,
    private val clockProvider: ClockProvider,
) : ViewModel() {
    private var automaticBackupManager: AutomaticBackupManager? = null

    @Inject
    constructor(
        activeDraftRepository: ActiveDraftRepository,
        personalRecordRepository: PersonalRecordRepository,
        preferencesRepository: PreferencesRepository,
        finalizeWorkoutSessionUseCase: FinalizeWorkoutSessionUseCase,
        restTimerScheduler: RestTimerScheduler,
        idGenerator: IdGenerator,
        clockProvider: ClockProvider,
        automaticBackupManager: AutomaticBackupManager,
    ) : this(
        activeDraftRepository = activeDraftRepository,
        personalRecordRepository = personalRecordRepository,
        preferencesRepository = preferencesRepository,
        finalizeWorkoutSessionUseCase = finalizeWorkoutSessionUseCase,
        restTimerScheduler = restTimerScheduler,
        idGenerator = idGenerator,
        clockProvider = clockProvider,
    ) {
        this.automaticBackupManager = automaticBackupManager
    }

    private data class OverlayState(
        val isSaving: Boolean = false,
        val showUncompletedSetsDialog: Boolean = false,
        val showIncompleteSetsDialog: Boolean = false,
        val showConfirmSaveDialog: Boolean = false,
        val showNoValidSetsDialog: Boolean = false,
        val showDiscardDialog: Boolean = false,
        val errorMessage: String? = null,
    )

    private val expandedExerciseIdsFlow = MutableStateFlow<Set<String>?>(null)
    private val overlayFlow = MutableStateFlow(OverlayState())
    private val savedResultFlow = MutableStateFlow<FinalizedWorkoutResult?>(null)
    private val previewTimestampMs = clockProvider.nowEpochMs()

    private val _events = MutableSharedFlow<WorkoutSummaryEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<WorkoutSummaryEvent> = _events.asSharedFlow()

    val uiState: StateFlow<WorkoutSummaryUiState> = combine(
        activeDraftRepository.observeActiveDraft(),
        personalRecordRepository.observeAll(),
        preferencesRepository.preferences,
        savedResultFlow,
        combine(expandedExerciseIdsFlow, overlayFlow) { expanded, overlay -> expanded to overlay },
    ) { draft, allPrs, prefs, savedResult, (expandedIds, overlay) ->
        val unit = prefs.weightUnit
        if (savedResult != null) {
            buildUiFromSavedSession(
                session = savedResult.session,
                newRecords = savedResult.newRecords,
                unit = unit,
                expandedIds = expandedIds,
                overlay = overlay,
            )
        } else if (draft == null) {
            WorkoutSummaryUiState(
                isLoading = false,
                hasDraftOrSaved = false,
                weightUnit = unit,
                errorMessage = overlay.errorMessage,
            )
        } else {
            val evaluation = WorkoutSessionEngine.evaluateForFinish(draft)
            val endedAt = maxOf(previewTimestampMs, draft.startedAtEpochMs)
            val activeDuration = WorkoutCalculations.computeActiveDurationSeconds(draft, endedAt)
            val previewBuild = if (evaluation.canSave) {
                WorkoutSessionEngine.buildFinalSession(
                    draft = draft,
                    nowEpochMs = endedAt,
                    schemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
                    idGenerator = PreviewIdGenerator,
                )
            } else {
                null
            }

            val previewSession = (previewBuild as? EngineResult.Success)?.value
            val existingPrsByExercise: Map<String, List<PersonalRecordProjection>> =
                allPrs.groupBy { it.exerciseId }
            val previewPrs = if (previewSession != null) {
                PersonalRecordCalculator.evaluateSession(
                    session = previewSession,
                    existingByExerciseId = existingPrsByExercise,
                    idGenerator = PreviewIdGenerator,
                ).newRecords
            } else {
                emptyList()
            }

            val details = if (previewSession != null) {
                val resolvedExpanded = expandedIds ?: defaultExpandedIds(previewSession)
                previewSession.exercises.sortedBy { it.position }.map { ex ->
                    SummaryExerciseDetailUi(
                        id = ex.id,
                        name = ex.exerciseNameSnapshot,
                        type = ex.exerciseTypeSnapshot,
                        status = ex.status,
                        setDescriptions = ex.sets.sortedBy { it.position }.mapIndexed { idx, set ->
                            "Set ${idx + 1} · ${WorkoutCalculations.formatSetSummary(ex.exerciseTypeSnapshot, set, unit)}"
                        },
                        isExpanded = ex.id in resolvedExpanded,
                    )
                }
            } else {
                draft.exercises.sortedBy { it.position }.map { ex ->
                    SummaryExerciseDetailUi(
                        id = ex.id,
                        name = ex.exerciseNameSnapshot,
                        type = ex.exerciseTypeSnapshot,
                        status = SessionExerciseStatus.SKIPPED,
                        setDescriptions = emptyList(),
                        isExpanded = false,
                    )
                }
            }

            val totalVolumeMg = previewSession?.let { WorkoutCalculations.calculateSessionVolumeMgReps(it) } ?: 0L
            val totalReps = previewSession?.let { WorkoutCalculations.calculateSessionTotalReps(it) } ?: 0

            WorkoutSummaryUiState(
                isLoading = false,
                hasDraftOrSaved = true,
                isSaved = false,
                isSaving = overlay.isSaving,
                planName = draft.planNameSnapshot,
                startedAtEpochMs = draft.startedAtEpochMs,
                endedAtEpochMs = endedAt,
                timezoneId = draft.timezoneId,
                activeDurationSeconds = activeDuration,
                totalValidSets = evaluation.totalValidSetCount,
                totalReps = totalReps,
                totalVolumeFormatted = WorkoutCalculations.formatVolume(totalVolumeMg, unit),
                completedExerciseCount = evaluation.completedExerciseCount,
                skippedExerciseCount = evaluation.skippedExerciseCount,
                ignoredRowCount = evaluation.ignoredRowCount,
                autoCompletedValidCount = evaluation.autoCompletedValidCount,
                checkedValidSetCount = (evaluation.totalValidSetCount - evaluation.autoCompletedValidCount).coerceAtLeast(0),
                canSave = evaluation.canSave,
                note = draft.note.trim(),
                weightUnit = unit,
                newRecords = previewPrs,
                exerciseDetails = details,
                showUncompletedSetsDialog = overlay.showUncompletedSetsDialog,
                showIncompleteSetsDialog = overlay.showIncompleteSetsDialog,
                showConfirmSaveDialog = overlay.showConfirmSaveDialog,
                showNoValidSetsDialog = overlay.showNoValidSetsDialog,
                showDiscardDialog = overlay.showDiscardDialog,
                errorMessage = overlay.errorMessage,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutSummaryUiState(isLoading = true),
    )

    fun onToggleExerciseExpanded(exerciseId: String) {
        val currentExpanded = expandedExerciseIdsFlow.value ?: uiState.value.exerciseDetails
            .filter { it.isExpanded }
            .map { it.id }
            .toSet()
        expandedExerciseIdsFlow.value = if (exerciseId in currentExpanded) {
            currentExpanded - exerciseId
        } else {
            currentExpanded + exerciseId
        }
    }

    fun onRequestSave() {
        val state = uiState.value
        if (state.isSaved || state.isSaving) return
        when {
            !state.canSave -> overlayFlow.update { it.copy(showNoValidSetsDialog = true) }
            state.autoCompletedValidCount > 0 -> overlayFlow.update { it.copy(showUncompletedSetsDialog = true) }
            state.ignoredRowCount > 0 -> overlayFlow.update { it.copy(showIncompleteSetsDialog = true) }
            else -> overlayFlow.update { it.copy(showConfirmSaveDialog = true) }
        }
    }

    fun onDismissDialogs() {
        overlayFlow.update {
            it.copy(
                showUncompletedSetsDialog = false,
                showIncompleteSetsDialog = false,
                showConfirmSaveDialog = false,
                showNoValidSetsDialog = false,
                showDiscardDialog = false,
            )
        }
    }

    fun onConfirmSave(includeUncompletedValidSets: Boolean = true) {
        if (overlayFlow.value.isSaving || savedResultFlow.value != null) return
        viewModelScope.launch {
            overlayFlow.update {
                it.copy(
                    isSaving = true,
                    showUncompletedSetsDialog = false,
                    showIncompleteSetsDialog = false,
                    showConfirmSaveDialog = false,
                    errorMessage = null,
                )
            }
            when (val result = finalizeWorkoutSessionUseCase(includeUncompletedValidSets = includeUncompletedValidSets)) {
                is EngineResult.Error -> {
                    overlayFlow.update {
                        it.copy(isSaving = false, errorMessage = result.message)
                    }
                }
                is EngineResult.Success -> {
                    restTimerScheduler.cancel()
                    savedResultFlow.value = result.value
                    expandedExerciseIdsFlow.value = defaultExpandedIds(result.value.session)
                    overlayFlow.update { it.copy(isSaving = false) }
                    // PRD §5.15: Trigger automatic backup AFTER workout commit; failure never rolls back workout.
                    automaticBackupManager?.let { backupManager ->
                        viewModelScope.launch {
                            val backupOutcome = backupManager.runAfterSaveBackup()
                            if (backupOutcome is AutoBackupOutcome.Failure) {
                                overlayFlow.update {
                                    it.copy(
                                        errorMessage = "Workout saved, but automatic backup failed (${backupOutcome.reason}). Retry scheduled.",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun onRequestDiscard() {
        overlayFlow.update {
            it.copy(
                showNoValidSetsDialog = false,
                showDiscardDialog = true,
            )
        }
    }

    fun onConfirmDiscard() {
        viewModelScope.launch {
            restTimerScheduler.cancel()
            activeDraftRepository.clearDraft()
            overlayFlow.update { it.copy(showDiscardDialog = false) }
            _events.emit(WorkoutSummaryEvent.NavigateAfterDiscard)
        }
    }

    fun onConsumeError() {
        overlayFlow.update { it.copy(errorMessage = null) }
    }

    private fun buildUiFromSavedSession(
        session: WorkoutSession,
        newRecords: List<NewPersonalRecord>,
        unit: WeightUnit,
        expandedIds: Set<String>?,
        overlay: OverlayState,
    ): WorkoutSummaryUiState {
        val resolvedExpanded = expandedIds ?: defaultExpandedIds(session)
        val completedCount = session.exercises.count { it.status == SessionExerciseStatus.COMPLETED }
        val skippedCount = session.exercises.count { it.status == SessionExerciseStatus.SKIPPED }
        val totalVolume = WorkoutCalculations.calculateSessionVolumeMgReps(session)
        return WorkoutSummaryUiState(
            isLoading = false,
            hasDraftOrSaved = true,
            isSaved = true,
            isSaving = false,
            planName = session.planNameSnapshot,
            startedAtEpochMs = session.startedAtEpochMs,
            endedAtEpochMs = session.endedAtEpochMs,
            timezoneId = session.timezoneId,
            activeDurationSeconds = session.activeDurationSeconds,
            totalValidSets = WorkoutCalculations.calculateSessionTotalValidSets(session),
            totalReps = WorkoutCalculations.calculateSessionTotalReps(session),
            totalVolumeFormatted = WorkoutCalculations.formatVolume(totalVolume, unit),
            completedExerciseCount = completedCount,
            skippedExerciseCount = skippedCount,
            ignoredRowCount = 0,
            autoCompletedValidCount = 0,
            canSave = false,
            note = session.note,
            weightUnit = unit,
            newRecords = newRecords,
            exerciseDetails = session.exercises.sortedBy { it.position }.map { ex ->
                SummaryExerciseDetailUi(
                    id = ex.id,
                    name = ex.exerciseNameSnapshot,
                    type = ex.exerciseTypeSnapshot,
                    status = ex.status,
                    setDescriptions = ex.sets.sortedBy { it.position }.mapIndexed { idx, set ->
                        "Set ${idx + 1} · ${WorkoutCalculations.formatSetSummary(ex.exerciseTypeSnapshot, set, unit)}"
                    },
                    isExpanded = ex.id in resolvedExpanded,
                )
            },
            errorMessage = overlay.errorMessage,
        )
    }

    private fun defaultExpandedIds(session: WorkoutSession): Set<String> =
        session.exercises
            .sortedBy { it.position }
            .firstOrNull { it.status == SessionExerciseStatus.COMPLETED }
            ?.let { setOf(it.id) }
            ?: emptySet()

    private object PreviewIdGenerator : IdGenerator {
        private var counter = 0
        override fun nextId(): String = "preview_${counter++}"
    }
}
