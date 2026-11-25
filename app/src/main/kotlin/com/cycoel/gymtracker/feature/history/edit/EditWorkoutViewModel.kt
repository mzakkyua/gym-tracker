package com.cycoel.gymtracker.feature.history.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.history.DateTimeValidationResult
import com.cycoel.gymtracker.domain.history.EditableHistoryExerciseInput
import com.cycoel.gymtracker.domain.history.EditableHistorySetInput
import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.history.HistoryEditCommand
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.history.UpdateWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.DurationParseResult
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.RepsParseResult
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.WeightParseResult
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import com.cycoel.gymtracker.feature.history.detail.WorkoutDetailViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EditWorkoutEvent {
    data object SavedSuccessfully : EditWorkoutEvent
    data object NavigateBack : EditWorkoutEvent
}

@HiltViewModel
class EditWorkoutViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val workoutSessionRepository: WorkoutSessionRepository,
    private val exerciseRepository: ExerciseRepository,
    private val preferencesRepository: PreferencesRepository,
    private val updateWorkoutSessionUseCase: UpdateWorkoutSessionUseCase,
    private val idGenerator: IdGenerator,
    private val clockProvider: ClockProvider,
) : ViewModel() {

    private val sessionId: String = checkNotNull(savedStateHandle[WorkoutDetailViewModel.ARG_SESSION_ID])
    private var sessionZoneId: ZoneId = clockProvider.currentZoneId()

    private val _uiState = MutableStateFlow(EditWorkoutUiState(isLoading = true, sessionId = sessionId))
    val uiState: StateFlow<EditWorkoutUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<EditWorkoutEvent>()
    val events: SharedFlow<EditWorkoutEvent> = _events.asSharedFlow()

    init {
        loadSession()
    }

    private fun loadSession() {
        viewModelScope.launch {
            val session = workoutSessionRepository.getById(sessionId)
            if (session == null) {
                _uiState.update { it.copy(isLoading = false, notFound = true) }
                return@launch
            }
            val prefs = preferencesRepository.preferences.first()
            val liveNames = exerciseRepository.observeActiveAndArchived().first()
                .associate { it.id to it.name }
            val editableDt = HistoryDateTimeValidator.extractEditableDateTime(session)
            sessionZoneId = editableDt.zoneId

            val editableExercises = session.exercises
                .sortedBy { it.position }
                .map { ex ->
                    val setRows = ex.sets
                        .sortedBy { it.position }
                        .map { set ->
                            EditableSetRowUi(
                                id = set.id,
                                createdAtEpochMs = set.createdAtEpochMs,
                                bodyweightMode = set.bodyweightMode ?: if (ex.exerciseTypeSnapshot == ExerciseType.BODYWEIGHT) {
                                    BodyweightMode.REPS_ONLY
                                } else {
                                    null
                                },
                                weightText = set.weightMg?.let {
                                    SetInputValidator.formatWeightValue(it, prefs.weightUnit)
                                }.orEmpty(),
                                repsText = set.reps?.toString().orEmpty(),
                                durationText = set.durationSeconds?.let {
                                    SetInputValidator.formatDurationMmSs(it)
                                }.orEmpty(),
                                weightMg = set.weightMg,
                                reps = set.reps,
                                durationSeconds = set.durationSeconds,
                            )
                        }
                    EditableExerciseUi(
                        sessionExerciseId = ex.id,
                        displayName = HistoryFilterEngine.resolveExerciseDisplayName(ex, liveNames),
                        exerciseType = ex.exerciseTypeSnapshot,
                        sets = setRows,
                    )
                }

            _uiState.value = EditWorkoutUiState(
                isLoading = false,
                notFound = false,
                sessionId = session.id,
                planName = session.planNameSnapshot,
                weightUnit = prefs.weightUnit,
                date = editableDt.date,
                startTime = editableDt.startTime,
                endTime = editableDt.endTime,
                endsNextDay = editableDt.endsNextDay,
                activeDurationFormatted = SetInputValidator.formatElapsedDuration(session.activeDurationSeconds),
                dateTimeError = null,
                note = session.note,
                exercises = editableExercises,
                hasUnsavedChanges = false,
            )
        }
    }

    fun onDateSelected(newDate: LocalDate) {
        updateDateTime(date = newDate)
    }

    fun onStartTimeSelected(hour: Int, minute: Int) {
        updateDateTime(startTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
    }

    fun onEndTimeSelected(hour: Int, minute: Int) {
        updateDateTime(endTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
    }

    fun onToggleEndsNextDay(enabled: Boolean) {
        updateDateTime(endsNextDay = enabled)
    }

    private fun updateDateTime(
        date: LocalDate = _uiState.value.date,
        startTime: LocalTime = _uiState.value.startTime,
        endTime: LocalTime = _uiState.value.endTime,
        endsNextDay: Boolean = _uiState.value.endsNextDay,
    ) {
        val validation = HistoryDateTimeValidator.validateAndBuild(
            date = date,
            startTime = startTime,
            endTime = endTime,
            endsNextDay = endsNextDay,
            zoneId = sessionZoneId,
            nowEpochMs = clockProvider.nowEpochMs(),
        )
        val invalid = validation as? DateTimeValidationResult.Invalid
        _uiState.update {
            it.copy(
                date = date,
                startTime = startTime,
                endTime = endTime,
                endsNextDay = endsNextDay,
                dateTimeError = invalid?.message,
                dateTimeErrorType = invalid?.errorType,
                hasUnsavedChanges = true,
            )
        }
    }

    fun onNoteChange(rawNote: String) {
        val clipped = rawNote.take(WorkoutSessionEngine.MAX_NOTE_LENGTH)
        _uiState.update { it.copy(note = clipped, hasUnsavedChanges = true) }
    }

    fun onAddSet(sessionExerciseId: String) {
        val now = clockProvider.nowEpochMs()
        _uiState.update { current ->
            val updated = current.exercises.map { ex ->
                if (ex.sessionExerciseId != sessionExerciseId) return@map ex
                val defaultMode = if (ex.exerciseType == ExerciseType.BODYWEIGHT) {
                    ex.sets.lastOrNull()?.bodyweightMode ?: BodyweightMode.REPS_ONLY
                } else {
                    null
                }
                val newSet = EditableSetRowUi(
                    id = idGenerator.nextId(),
                    createdAtEpochMs = now,
                    bodyweightMode = defaultMode,
                    weightText = "",
                    repsText = "",
                    durationText = "",
                    weightMg = null,
                    reps = null,
                    durationSeconds = null,
                )
                ex.copy(sets = ex.sets + newSet)
            }
            current.copy(exercises = updated, hasUnsavedChanges = true)
        }
    }

    fun onDeleteSet(sessionExerciseId: String, setId: String) {
        _uiState.update { current ->
            val updated = current.exercises.map { ex ->
                if (ex.sessionExerciseId != sessionExerciseId) return@map ex
                ex.copy(sets = ex.sets.filterNot { it.id == setId })
            }
            current.copy(exercises = updated, hasUnsavedChanges = true)
        }
    }

    fun onBodyweightModeChange(sessionExerciseId: String, setId: String, mode: BodyweightMode) {
        _uiState.update { current ->
            val updated = current.exercises.map { ex ->
                if (ex.sessionExerciseId != sessionExerciseId) return@map ex
                ex.copy(
                    sets = ex.sets.map { set ->
                        if (set.id != setId) return@map set
                        if (mode == BodyweightMode.REPS_ONLY) {
                            set.copy(
                                bodyweightMode = mode,
                                weightText = "",
                                weightMg = null,
                                weightError = null,
                            )
                        } else {
                            set.copy(bodyweightMode = mode)
                        }
                    },
                )
            }
            current.copy(exercises = updated, hasUnsavedChanges = true)
        }
    }

    fun onWeightTextChange(sessionExerciseId: String, setId: String, raw: String) {
        val unit = _uiState.value.weightUnit
        val parsed = SetInputValidator.parseWeightToMg(raw, unit)
        val (weightMg, error) = when (parsed) {
            WeightParseResult.Empty -> null to null
            is WeightParseResult.Valid -> parsed.weightMg to null
            is WeightParseResult.Invalid -> null to parsed.reason
        }
        updateSetRow(sessionExerciseId, setId) {
            it.copy(weightText = raw, weightMg = weightMg, weightError = error)
        }
    }

    fun onRepsTextChange(sessionExerciseId: String, setId: String, raw: String) {
        val parsed = SetInputValidator.parseReps(raw)
        val (reps, error) = when (parsed) {
            RepsParseResult.Empty -> null to null
            is RepsParseResult.Valid -> parsed.reps to null
            is RepsParseResult.Invalid -> null to parsed.reason
        }
        updateSetRow(sessionExerciseId, setId) {
            it.copy(repsText = raw, reps = reps, repsError = error)
        }
    }

    fun onDurationTextChange(sessionExerciseId: String, setId: String, raw: String) {
        val parsed = SetInputValidator.parseDurationSeconds(raw)
        val (seconds, error) = when (parsed) {
            DurationParseResult.Empty -> null to null
            is DurationParseResult.Valid -> parsed.durationSeconds to null
            is DurationParseResult.Invalid -> null to parsed.reason
        }
        updateSetRow(sessionExerciseId, setId) {
            it.copy(durationText = raw, durationSeconds = seconds, durationError = error)
        }
    }

    private fun updateSetRow(
        sessionExerciseId: String,
        setId: String,
        transform: (EditableSetRowUi) -> EditableSetRowUi,
    ) {
        _uiState.update { current ->
            val updated = current.exercises.map { ex ->
                if (ex.sessionExerciseId != sessionExerciseId) return@map ex
                ex.copy(
                    sets = ex.sets.map { set ->
                        if (set.id == setId) transform(set) else set
                    },
                )
            }
            current.copy(exercises = updated, hasUnsavedChanges = true)
        }
    }

    fun onRequestClose() {
        if (_uiState.value.hasUnsavedChanges) {
            _uiState.update { it.copy(showDiscardChangesDialog = true) }
        } else {
            viewModelScope.launch { _events.emit(EditWorkoutEvent.NavigateBack) }
        }
    }

    fun onConfirmDiscardChanges() {
        _uiState.update { it.copy(showDiscardChangesDialog = false) }
        viewModelScope.launch { _events.emit(EditWorkoutEvent.NavigateBack) }
    }

    fun onDismissDialogs() {
        _uiState.update {
            it.copy(
                showIncompleteSetsDialog = false,
                showNoValidSetsDialog = false,
                showDiscardChangesDialog = false,
            )
        }
    }

    fun onConsumeError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun onRequestSave() {
        val state = _uiState.value
        if (state.isSaving || state.isLoading || state.notFound) return

        // Re-validate date/time against current clock before saving (PRD §5.14).
        val dtResult = HistoryDateTimeValidator.validateAndBuild(
            date = state.date,
            startTime = state.startTime,
            endTime = state.endTime,
            endsNextDay = state.endsNextDay,
            zoneId = sessionZoneId,
            nowEpochMs = clockProvider.nowEpochMs(),
        )
        if (dtResult is DateTimeValidationResult.Invalid) {
            _uiState.update {
                it.copy(
                    dateTimeError = dtResult.message,
                    dateTimeErrorType = dtResult.errorType,
                )
            }
            return
        }

        // Check for unparseable text in any set cell.
        val hasParseError = state.exercises.any { ex ->
            ex.sets.any { it.weightError != null || it.repsError != null || it.durationError != null }
        }
        if (hasParseError) {
            _uiState.update {
                it.copy(errorMessage = "Fix invalid input values highlighted in your sets before saving.")
            }
            return
        }

        val commandExercises = buildCommandExercises(state)
        val evaluation = updateWorkoutSessionUseCase.evaluateSets(commandExercises)

        when {
            !evaluation.canSave -> {
                _uiState.update { it.copy(showNoValidSetsDialog = true) }
            }
            evaluation.ignoredRowCount > 0 -> {
                _uiState.update {
                    it.copy(
                        showIncompleteSetsDialog = true,
                        incompleteIgnoredCount = evaluation.ignoredRowCount,
                    )
                }
            }
            else -> commitSave()
        }
    }

    fun onConfirmSaveWithIgnoredSets() {
        _uiState.update { it.copy(showIncompleteSetsDialog = false) }
        commitSave()
    }

    private fun commitSave() {
        val state = _uiState.value
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }

        val command = HistoryEditCommand(
            sessionId = state.sessionId,
            date = state.date,
            startTime = state.startTime,
            endTime = state.endTime,
            endsNextDay = state.endsNextDay,
            note = state.note,
            exercises = buildCommandExercises(state),
        )

        viewModelScope.launch {
            when (val result = updateWorkoutSessionUseCase(command)) {
                is EngineResult.Success -> {
                    _uiState.update { it.copy(isSaving = false, hasUnsavedChanges = false) }
                    _events.emit(EditWorkoutEvent.SavedSuccessfully)
                }
                is EngineResult.Error -> {
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    private fun buildCommandExercises(state: EditWorkoutUiState): List<EditableHistoryExerciseInput> =
        state.exercises.map { ex ->
            EditableHistoryExerciseInput(
                sessionExerciseId = ex.sessionExerciseId,
                exerciseTypeSnapshot = ex.exerciseType,
                sets = ex.sets.map { set ->
                    EditableHistorySetInput(
                        id = set.id,
                        bodyweightMode = set.bodyweightMode,
                        weightMg = set.weightMg,
                        reps = set.reps,
                        durationSeconds = set.durationSeconds,
                        createdAtEpochMs = set.createdAtEpochMs,
                    )
                },
            )
        }
}
