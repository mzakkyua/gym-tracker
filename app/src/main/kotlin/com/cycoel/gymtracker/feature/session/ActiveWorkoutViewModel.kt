package com.cycoel.gymtracker.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.model.ActiveDraftSet
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.timer.RestTimerExpirationCoordinator
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.DeletedSetSnapshot
import com.cycoel.gymtracker.domain.workout.DurationParseResult
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.RepsParseResult
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.StartTimerOutcome
import com.cycoel.gymtracker.domain.workout.WeightParseResult
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActiveWorkoutViewModel @Inject constructor(
    private val activeDraftRepository: ActiveDraftRepository,
    private val workoutSessionRepository: WorkoutSessionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val restTimerScheduler: RestTimerScheduler,
    private val restTimerExpirationCoordinator: RestTimerExpirationCoordinator,
    private val idGenerator: IdGenerator,
    private val clockProvider: ClockProvider,
) : ViewModel() {

    private data class RawSetInputs(
        val weightText: String = "",
        val repsText: String = "",
        val durationText: String = "",
        val weightError: String? = null,
        val repsError: String? = null,
        val durationError: String? = null,
    ) {
        val firstError: String? get() = weightError ?: repsError ?: durationError
    }

    private data class OverlayState(
        val isRestTimerSheetOpen: Boolean = false,
        val isCustomTimerDialogOpen: Boolean = false,
        val pendingTimerRestartSeconds: Int? = null,
        val isDiscardDialogOpen: Boolean = false,
        val isPauseToLeaveDialogOpen: Boolean = false,
        val showInexactFallbackNotice: Boolean = false,
        val isExactAlarmAvailable: Boolean = true,
        val hasNotificationPermission: Boolean = true,
        val userMessage: String? = null,
        val errorMessage: String? = null,
    )

    private val rawInputsFlow = MutableStateFlow<Map<String, RawSetInputs>>(emptyMap())
    private val previousPerfFlow = MutableStateFlow<Map<String, WorkoutSessionExercise>>(emptyMap())
    private val manualTickTrigger = MutableStateFlow(clockProvider.nowEpochMs())
    private val overlayFlow = MutableStateFlow(
        OverlayState(
            isExactAlarmAvailable = restTimerScheduler.canScheduleExactAlarms(),
            hasNotificationPermission = restTimerScheduler.hasNotificationPermission(),
        ),
    )
    private val lastDeletedSetFlow = MutableStateFlow<DeletedSetSnapshot?>(null)
    private val localNoteFlow = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<ActiveWorkoutEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ActiveWorkoutEvent> = _events.asSharedFlow()

    private var loadedDraftUuid: String? = null
    private var lastLoadedUnit: WeightUnit? = null
    private var notificationRequestedThisSession = false
    private var noteSaveJob: Job? = null
    private var inProcessDeadlineJob: Job? = null
    private var inProcessDeadlineTargetEpochMs: Long? = null

    private val draftFlow = activeDraftRepository.observeActiveDraft()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val prefsFlow = preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences(),
        )

    /**
     * Lifecycle-scoped UI ticker: runs ONLY while the screen is subscribed AND a workout draft
     * is ACTIVE. Stops immediately when paused, discarded, saved, or backgrounded.
     */
    private val tickerFlow: Flow<Long> = combine(draftFlow, manualTickTrigger) { draft, trigger ->
        draft?.takeIf { it.workoutState == WorkoutDraftState.ACTIVE } to trigger
    }.distinctUntilChanged { a, b ->
        a.first?.draftUuid == b.first?.draftUuid &&
            a.first?.workoutState == b.first?.workoutState &&
            a.first?.timerStatus == b.first?.timerStatus &&
            a.first?.timerDueAtEpochMs == b.first?.timerDueAtEpochMs &&
            a.second == b.second
    }.flatMapLatest { (activeDraft, _) ->
        flow {
            val initialNow = clockProvider.nowEpochMs()
            emit(initialNow)
            if (activeDraft == null) return@flow
            if (activeDraft.timerStatus == RestTimerStatus.RUNNING &&
                activeDraft.timerDueAtEpochMs != null &&
                initialNow >= activeDraft.timerDueAtEpochMs
            ) {
                completeExpiredTimerIfDue()
            }
            while (true) {
                delay(1_000L)
                val now = clockProvider.nowEpochMs()
                emit(now)
                if (activeDraft.timerStatus == RestTimerStatus.RUNNING &&
                    activeDraft.timerDueAtEpochMs != null &&
                    now >= activeDraft.timerDueAtEpochMs
                ) {
                    completeExpiredTimerIfDue()
                }
            }
        }
    }

    val uiState: StateFlow<ActiveWorkoutUiState> = combine(
        combine(draftFlow, prefsFlow, tickerFlow) { draft, prefs, now ->
            Triple(draft, prefs, now)
        },
        combine(rawInputsFlow, previousPerfFlow, overlayFlow, lastDeletedSetFlow, localNoteFlow) {
                rawInputs, prevPerf, overlay, lastDeleted, localNote ->
            UiExtras(rawInputs, prevPerf, overlay, lastDeleted, localNote)
        },
    ) { (draft, prefs, now), extras ->
        if (draft == null) {
            ActiveWorkoutUiState(
                isLoading = false,
                hasDraft = false,
                weightUnit = prefs.weightUnit,
                userMessage = extras.overlay.userMessage,
                errorMessage = extras.overlay.errorMessage,
            )
        } else {
            val activeDuration = WorkoutCalculations.computeActiveDurationSeconds(draft, now)
            val timerRemaining = WorkoutCalculations.computeRestTimerRemainingSeconds(draft, now)
            val exerciseUis = draft.exercises.sortedBy { it.position }.map { ex ->
                val prevText = ex.exerciseId?.let { exId ->
                    WorkoutCalculations.formatPreviousPerformance(extras.prevPerf[exId], prefs.weightUnit)
                }
                ActiveExerciseUi(
                    id = ex.id,
                    exerciseId = ex.exerciseId,
                    name = ex.exerciseNameSnapshot,
                    type = ex.exerciseTypeSnapshot,
                    previousPerformanceText = prevText,
                    sets = ex.sets.sortedBy { it.position }.map { set ->
                        val raw = extras.rawInputs[set.id] ?: buildInitialRawInputs(set, prefs.weightUnit)
                        ActiveSetUi(
                            id = set.id,
                            position = set.position,
                            isCompleted = set.isCompleted,
                            bodyweightMode = set.bodyweightMode,
                            weightText = raw.weightText,
                            repsText = raw.repsText,
                            durationText = raw.durationText,
                            validationError = raw.firstError,
                        )
                    },
                )
            }
            ActiveWorkoutUiState(
                isLoading = false,
                hasDraft = true,
                planName = draft.planNameSnapshot,
                workoutState = draft.workoutState,
                activeDurationSeconds = activeDuration,
                note = extras.localNote ?: draft.note,
                weightUnit = prefs.weightUnit,
                exercises = exerciseUis,
                restTimer = RestTimerUi(
                    status = draft.timerStatus,
                    configuredDurationSeconds = draft.timerDurationSeconds,
                    remainingSeconds = timerRemaining,
                    defaultRestDurationSeconds = prefs.defaultRestDurationSeconds,
                    isSoundEnabled = prefs.restTimerAudioEnabled,
                    isExactAlarmAvailable = extras.overlay.isExactAlarmAvailable,
                    hasNotificationPermission = extras.overlay.hasNotificationPermission,
                    showInexactFallbackNotice = extras.overlay.showInexactFallbackNotice,
                ),
                isRestTimerSheetOpen = extras.overlay.isRestTimerSheetOpen,
                isCustomTimerDialogOpen = extras.overlay.isCustomTimerDialogOpen,
                pendingTimerRestartSeconds = extras.overlay.pendingTimerRestartSeconds,
                isDiscardDialogOpen = extras.overlay.isDiscardDialogOpen,
                isPauseToLeaveDialogOpen = extras.overlay.isPauseToLeaveDialogOpen,
                canUndoDeleteSet = extras.lastDeleted != null,
                userMessage = extras.overlay.userMessage,
                errorMessage = extras.overlay.errorMessage,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActiveWorkoutUiState(isLoading = true),
    )

    init {
        observeDraftSideEffects()
    }

    private fun observeDraftSideEffects() {
        viewModelScope.launch {
            combine(
                activeDraftRepository.observeActiveDraft(),
                preferencesRepository.preferences,
            ) { draft, prefs -> draft to prefs.weightUnit }
                .distinctUntilChanged { a, b ->
                    a.first?.draftUuid == b.first?.draftUuid &&
                        a.first?.workoutState == b.first?.workoutState &&
                        a.first?.timerStatus == b.first?.timerStatus &&
                        a.first?.timerDueAtEpochMs == b.first?.timerDueAtEpochMs &&
                        a.first?.exercises?.sumOf { it.sets.size } == b.first?.exercises?.sumOf { it.sets.size } &&
                        a.second == b.second
                }
                .collect { (draft, unit) ->
                    if (draft == null) {
                        cancelInProcessDeadlineWatcher()
                        loadedDraftUuid = null
                        rawInputsFlow.value = emptyMap()
                        previousPerfFlow.value = emptyMap()
                        localNoteFlow.value = null
                        lastDeletedSetFlow.value = null
                        return@collect
                    }

                    val dueAt = draft.timerDueAtEpochMs
                    if (draft.workoutState == WorkoutDraftState.ACTIVE &&
                        draft.timerStatus == RestTimerStatus.RUNNING &&
                        dueAt != null
                    ) {
                        armInProcessDeadlineWatcher(dueAt)
                    } else {
                        cancelInProcessDeadlineWatcher()
                    }

                    val draftChanged = loadedDraftUuid != draft.draftUuid
                    val unitChanged = lastLoadedUnit != null && lastLoadedUnit != unit
                    loadedDraftUuid = draft.draftUuid
                    lastLoadedUnit = unit

                    if (draftChanged) {
                        localNoteFlow.value = draft.note
                        loadPreviousPerformance(draft)
                    }

                    // Populate missing set raw input buffers or reformat on unit switch.
                    rawInputsFlow.update { current ->
                        val next = if (draftChanged || unitChanged) {
                            LinkedHashMap<String, RawSetInputs>()
                        } else {
                            LinkedHashMap(current)
                        }
                        val validSetIds = mutableSetOf<String>()
                        draft.exercises.forEach { ex ->
                            ex.sets.forEach { set ->
                                validSetIds += set.id
                                if (set.id !in next || unitChanged) {
                                    next[set.id] = buildInitialRawInputs(set, unit)
                                }
                            }
                        }
                        next.keys.retainAll(validSetIds)
                        next
                    }
                }
        }
    }

    private suspend fun loadPreviousPerformance(draft: ActiveWorkoutDraft) {
        val exerciseIds = draft.exercises.mapNotNull { it.exerciseId }.distinct()
        if (exerciseIds.isEmpty()) {
            previousPerfFlow.value = emptyMap()
            return
        }
        previousPerfFlow.value = workoutSessionRepository.getPreviousPerformanceByExerciseIds(exerciseIds)
    }

    fun onRefreshPermissions() {
        val wasExactAvailable = overlayFlow.value.isExactAlarmAvailable
        val wasInexactFallback = overlayFlow.value.showInexactFallbackNotice
        val exactAvailable = restTimerScheduler.canScheduleExactAlarms()
        val hasNotif = restTimerScheduler.hasNotificationPermission()
        overlayFlow.update {
            it.copy(
                isExactAlarmAvailable = exactAvailable,
                hasNotificationPermission = hasNotif,
                showInexactFallbackNotice = if (exactAvailable) false else it.showInexactFallbackNotice,
            )
        }
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val dueAt = draft.timerDueAtEpochMs
            if (draft.workoutState != WorkoutDraftState.ACTIVE ||
                draft.timerStatus != RestTimerStatus.RUNNING ||
                dueAt == null
            ) {
                cancelInProcessDeadlineWatcher()
                return@launch
            }

            val now = clockProvider.nowEpochMs()
            if (now >= dueAt) {
                completeExpiredTimerIfDue()
                return@launch
            }

            if (exactAvailable && (!wasExactAvailable || wasInexactFallback)) {
                restTimerScheduler.schedule(dueAt)
            }
            armInProcessDeadlineWatcher(dueAt)
            if (hasNotif) {
                val language = preferencesRepository.preferences.first().language
                restTimerScheduler.showOngoingNotification(
                    dueAtEpochMs = dueAt,
                    planName = draft.planNameSnapshot,
                    language = language,
                )
            }
        }
    }

    fun onToggleRestTimerSound(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRestTimerAudioEnabled(enabled)
        }
    }

    // ── Set Operations ────────────────────────────────────────────────────────

    fun onAddSet(draftExerciseId: String) {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            when (val res = WorkoutSessionEngine.addSet(draft, draftExerciseId, now, idGenerator)) {
                is EngineResult.Error -> setError(res.message)
                is EngineResult.Success -> {
                    val updatedDraft = res.value
                    val addedSet = updatedDraft.exercises
                        .firstOrNull { it.id == draftExerciseId }
                        ?.sets
                        ?.lastOrNull()
                    if (addedSet != null) {
                        val unit = prefsFlow.value.weightUnit
                        rawInputsFlow.update { map ->
                            map + (addedSet.id to buildInitialRawInputs(addedSet, unit))
                        }
                    }
                    activeDraftRepository.saveDraft(updatedDraft)
                    if (addedSet != null) {
                        _events.emit(ActiveWorkoutEvent.FocusSet(addedSet.id))
                    }
                }
            }
        }
    }

    fun onWeightInputChange(draftExerciseId: String, setId: String, raw: String) {
        val unit = prefsFlow.value.weightUnit
        val parsed = SetInputValidator.parseWeightToMg(raw, unit)
        val (weightMg, error) = when (parsed) {
            WeightParseResult.Empty -> null to null
            is WeightParseResult.Valid -> parsed.weightMg to null
            is WeightParseResult.Invalid -> null to parsed.reason
        }
        rawInputsFlow.update { map ->
            val prev = map[setId] ?: RawSetInputs()
            map + (setId to prev.copy(weightText = raw, weightError = error))
        }
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val res = WorkoutSessionEngine.updateSet(
                draft = draft,
                draftExerciseId = draftExerciseId,
                setId = setId,
                weightMg = weightMg,
                updateWeightMg = true,
                nowEpochMs = clockProvider.nowEpochMs(),
            )
            if (res is EngineResult.Success) {
                activeDraftRepository.saveDraft(res.value)
            }
        }
    }

    fun onRepsInputChange(draftExerciseId: String, setId: String, raw: String) {
        val parsed = SetInputValidator.parseReps(raw)
        val (reps, error) = when (parsed) {
            RepsParseResult.Empty -> null to null
            is RepsParseResult.Valid -> parsed.reps to null
            is RepsParseResult.Invalid -> null to parsed.reason
        }
        rawInputsFlow.update { map ->
            val prev = map[setId] ?: RawSetInputs()
            map + (setId to prev.copy(repsText = raw, repsError = error))
        }
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val res = WorkoutSessionEngine.updateSet(
                draft = draft,
                draftExerciseId = draftExerciseId,
                setId = setId,
                reps = reps,
                updateReps = true,
                nowEpochMs = clockProvider.nowEpochMs(),
            )
            if (res is EngineResult.Success) {
                activeDraftRepository.saveDraft(res.value)
            }
        }
    }

    fun onDurationInputChange(draftExerciseId: String, setId: String, raw: String) {
        val parsed = SetInputValidator.parseDurationSeconds(raw)
        val (durationSec, error) = when (parsed) {
            DurationParseResult.Empty -> null to null
            is DurationParseResult.Valid -> parsed.durationSeconds to null
            is DurationParseResult.Invalid -> null to parsed.reason
        }
        rawInputsFlow.update { map ->
            val prev = map[setId] ?: RawSetInputs()
            map + (setId to prev.copy(durationText = raw, durationError = error))
        }
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val res = WorkoutSessionEngine.updateSet(
                draft = draft,
                draftExerciseId = draftExerciseId,
                setId = setId,
                durationSeconds = durationSec,
                updateDurationSeconds = true,
                nowEpochMs = clockProvider.nowEpochMs(),
            )
            if (res is EngineResult.Success) {
                activeDraftRepository.saveDraft(res.value)
            }
        }
    }

    fun onBodyweightModeChange(draftExerciseId: String, setId: String, mode: BodyweightMode) {
        if (mode == BodyweightMode.REPS_ONLY) {
            rawInputsFlow.update { map ->
                val prev = map[setId] ?: RawSetInputs()
                map + (setId to prev.copy(weightText = "", weightError = null))
            }
        }
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val res = WorkoutSessionEngine.updateSet(
                draft = draft,
                draftExerciseId = draftExerciseId,
                setId = setId,
                bodyweightMode = mode,
                updateBodyweightMode = true,
                nowEpochMs = clockProvider.nowEpochMs(),
            )
            when (res) {
                is EngineResult.Error -> setError(res.message)
                is EngineResult.Success -> activeDraftRepository.saveDraft(res.value)
            }
        }
    }

    fun onToggleCompleteSet(draftExerciseId: String, setId: String) {
        val rawErr = rawInputsFlow.value[setId]?.firstError
        if (rawErr != null) {
            setError(rawErr)
            return
        }
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val prefs = preferencesRepository.preferences.first()
            val now = clockProvider.nowEpochMs()
            when (
                val res = WorkoutSessionEngine.toggleCompleteSet(
                    draft = draft,
                    draftExerciseId = draftExerciseId,
                    setId = setId,
                    defaultRestDurationSeconds = prefs.defaultRestDurationSeconds,
                    nowEpochMs = now,
                    autoStartRestTimer = prefs.autoStartRestTimer,
                )
            ) {
                is EngineResult.Error -> setError(res.message)
                is EngineResult.Success -> {
                    val (updatedDraft, didStartTimer) = res.value
                    activeDraftRepository.saveDraft(updatedDraft)
                    manualTickTrigger.value = now
                    if (didStartTimer) {
                        scheduleAlarmAndCheckPermissions(updatedDraft.timerDueAtEpochMs, updatedDraft.planNameSnapshot)
                    }
                }
            }
        }
    }

    fun onDeleteSet(draftExerciseId: String, setId: String) {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            when (val res = WorkoutSessionEngine.deleteSet(draft, draftExerciseId, setId, now)) {
                is EngineResult.Error -> setError(res.message)
                is EngineResult.Success -> {
                    activeDraftRepository.saveDraft(res.value.updatedDraft)
                    lastDeletedSetFlow.value = res.value.deleted
                    overlayFlow.update { it.copy(userMessage = "Set removed.") }
                }
            }
        }
    }

    fun onUndoDeleteSet() {
        val snapshot = lastDeletedSetFlow.value ?: return
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            when (val res = WorkoutSessionEngine.restoreDeletedSet(draft, snapshot, now)) {
                is EngineResult.Error -> setError(res.message)
                is EngineResult.Success -> {
                    val unit = prefsFlow.value.weightUnit
                    rawInputsFlow.update { map ->
                        map + (snapshot.set.id to buildInitialRawInputs(snapshot.set, unit))
                    }
                    activeDraftRepository.saveDraft(res.value)
                    lastDeletedSetFlow.value = null
                }
            }
        }
    }

    fun onClearUndoDeleteSet() {
        lastDeletedSetFlow.value = null
    }

    fun onNoteChange(rawNote: String) {
        val clipped = rawNote.take(WorkoutSessionEngine.MAX_NOTE_LENGTH)
        localNoteFlow.value = clipped
        noteSaveJob?.cancel()
        noteSaveJob = viewModelScope.launch {
            delay(250L)
            persistNoteNow(clipped)
        }
    }

    private suspend fun persistNoteNow(note: String) {
        val draft = activeDraftRepository.getActiveDraft() ?: return
        if (draft.note == note || draft.workoutState != WorkoutDraftState.ACTIVE) return
        val res = WorkoutSessionEngine.updateNote(draft, note, clockProvider.nowEpochMs())
        if (res is EngineResult.Success) {
            activeDraftRepository.saveDraft(res.value)
        }
    }

    // ── Workout Pause / Resume / Discard / Finish ────────────────────────────

    fun onPauseWorkout() {
        viewModelScope.launch {
            flushPendingNote()
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val paused = WorkoutSessionEngine.pauseWorkout(draft, now)
            activeDraftRepository.saveDraft(paused)
            cancelInProcessDeadlineWatcher()
            restTimerScheduler.cancel()
            manualTickTrigger.value = now
            overlayFlow.update {
                it.copy(
                    isPauseToLeaveDialogOpen = false,
                    isRestTimerSheetOpen = false,
                )
            }
        }
    }

    fun onResumeWorkout() {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val resumed = WorkoutSessionEngine.resumeWorkout(draft, now)
            activeDraftRepository.saveDraft(resumed)
            manualTickTrigger.value = now
            if (resumed.timerStatus == RestTimerStatus.RUNNING) {
                scheduleAlarmAndCheckPermissions(resumed.timerDueAtEpochMs, resumed.planNameSnapshot)
            }
        }
    }

    fun onRequestPauseToLeave() {
        overlayFlow.update { it.copy(isPauseToLeaveDialogOpen = true) }
    }

    fun onDismissPauseToLeave() {
        overlayFlow.update { it.copy(isPauseToLeaveDialogOpen = false) }
    }

    fun onRequestDiscard() {
        overlayFlow.update { it.copy(isDiscardDialogOpen = true) }
    }

    fun onDismissDiscard() {
        overlayFlow.update { it.copy(isDiscardDialogOpen = false) }
    }

    fun onConfirmDiscard() {
        viewModelScope.launch {
            noteSaveJob?.cancel()
            cancelInProcessDeadlineWatcher()
            restTimerScheduler.cancel()
            activeDraftRepository.clearDraft()
            overlayFlow.update { it.copy(isDiscardDialogOpen = false) }
            _events.emit(ActiveWorkoutEvent.NavigateAfterDiscard)
        }
    }

    fun onRequestFinish() {
        viewModelScope.launch {
            flushPendingNote()
            _events.emit(ActiveWorkoutEvent.NavigateToSummary)
        }
    }

    // ── Rest Timer Actions ───────────────────────────────────────────────────

    fun onOpenRestTimerSheet() {
        onRefreshPermissions()
        overlayFlow.update { it.copy(isRestTimerSheetOpen = true) }
    }

    fun onDismissRestTimerSheet() {
        overlayFlow.update {
            it.copy(
                isRestTimerSheetOpen = false,
                isCustomTimerDialogOpen = false,
            )
        }
    }

    fun onOpenCustomTimerDialog() {
        overlayFlow.update { it.copy(isCustomTimerDialogOpen = true) }
    }

    fun onDismissCustomTimerDialog() {
        overlayFlow.update { it.copy(isCustomTimerDialogOpen = false) }
    }

    fun onSelectRestPreset(seconds: Int) {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val updated = WorkoutSessionEngine.selectRestTimerDuration(
                draft = draft,
                durationSeconds = seconds,
                applyImmediately = false,
                nowEpochMs = now,
            )
            activeDraftRepository.saveDraft(updated)
            manualTickTrigger.value = now
            overlayFlow.update { it.copy(isCustomTimerDialogOpen = false) }
        }
    }

    fun onStartRestTimerManual(durationSeconds: Int? = null) {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val targetDuration = durationSeconds ?: draft.timerDurationSeconds
            when (
                val outcome = WorkoutSessionEngine.startRestTimer(
                    draft = draft,
                    durationSeconds = targetDuration,
                    nowEpochMs = now,
                    forceRestart = false,
                )
            ) {
                is StartTimerOutcome.Started -> {
                    activeDraftRepository.saveDraft(outcome.updatedDraft)
                    manualTickTrigger.value = now
                    scheduleAlarmAndCheckPermissions(outcome.updatedDraft.timerDueAtEpochMs, outcome.updatedDraft.planNameSnapshot)
                }
                is StartTimerOutcome.AlreadyRunning -> {
                    overlayFlow.update {
                        it.copy(pendingTimerRestartSeconds = outcome.requestedDurationSeconds)
                    }
                }
                is StartTimerOutcome.Rejected -> setError(outcome.reason)
            }
        }
    }

    fun onConfirmRestartRestTimer() {
        val requested = overlayFlow.value.pendingTimerRestartSeconds ?: return
        overlayFlow.update { it.copy(pendingTimerRestartSeconds = null) }
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            when (
                val outcome = WorkoutSessionEngine.startRestTimer(
                    draft = draft,
                    durationSeconds = requested,
                    nowEpochMs = now,
                    forceRestart = true,
                )
            ) {
                is StartTimerOutcome.Started -> {
                    activeDraftRepository.saveDraft(outcome.updatedDraft)
                    manualTickTrigger.value = now
                    scheduleAlarmAndCheckPermissions(outcome.updatedDraft.timerDueAtEpochMs, outcome.updatedDraft.planNameSnapshot)
                }
                is StartTimerOutcome.Rejected -> setError(outcome.reason)
                is StartTimerOutcome.AlreadyRunning -> Unit
            }
        }
    }

    fun onContinueCurrentRestTimer() {
        overlayFlow.update { it.copy(pendingTimerRestartSeconds = null) }
    }

    fun onPauseRestTimer() {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val updated = WorkoutSessionEngine.pauseRestTimer(draft, now)
            activeDraftRepository.saveDraft(updated)
            cancelInProcessDeadlineWatcher()
            restTimerScheduler.cancel()
            manualTickTrigger.value = now
        }
    }

    fun onResumeRestTimer() {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val updated = WorkoutSessionEngine.resumeRestTimer(draft, now)
            activeDraftRepository.saveDraft(updated)
            manualTickTrigger.value = now
            if (updated.timerStatus == RestTimerStatus.RUNNING) {
                scheduleAlarmAndCheckPermissions(updated.timerDueAtEpochMs, updated.planNameSnapshot)
            }
        }
    }

    fun onSkipRestTimer() {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val updated = WorkoutSessionEngine.skipRestTimer(draft, now)
            activeDraftRepository.saveDraft(updated)
            cancelInProcessDeadlineWatcher()
            restTimerScheduler.cancel()
            manualTickTrigger.value = now
        }
    }

    fun onResetRestTimer() {
        viewModelScope.launch {
            val draft = activeDraftRepository.getActiveDraft() ?: return@launch
            val now = clockProvider.nowEpochMs()
            val updated = WorkoutSessionEngine.resetRestTimer(draft, now)
            activeDraftRepository.saveDraft(updated)
            manualTickTrigger.value = now
            if (updated.timerStatus == RestTimerStatus.RUNNING) {
                scheduleAlarmAndCheckPermissions(updated.timerDueAtEpochMs, updated.planNameSnapshot)
            }
        }
    }

    /**
     * Updates default rest duration in DataStore without modifying a currently running timer (PRD §5.6).
     */
    fun onApplyDefaultRestDuration(seconds: Int) {
        viewModelScope.launch {
            val safe = seconds.coerceIn(
                WorkoutSessionEngine.MIN_REST_DURATION_SECONDS,
                WorkoutSessionEngine.MAX_REST_DURATION_SECONDS,
            )
            preferencesRepository.setDefaultRestDurationSeconds(safe)
            overlayFlow.update {
                it.copy(userMessage = "Default rest timer set to ${formatPresetLabel(safe)}.")
            }
        }
    }

    fun onConsumeMessages() {
        overlayFlow.update { it.copy(userMessage = null, errorMessage = null) }
    }

    private suspend fun flushPendingNote() {
        noteSaveJob?.cancel()
        val note = localNoteFlow.value
        if (note != null) {
            persistNoteNow(note)
        }
    }

    private suspend fun scheduleAlarmAndCheckPermissions(dueAtEpochMs: Long?, planName: String) {
        if (dueAtEpochMs == null) return
        val mode = restTimerScheduler.schedule(dueAtEpochMs)
        val hasNotif = restTimerScheduler.hasNotificationPermission()
        val exactAvailable = restTimerScheduler.canScheduleExactAlarms()
        armInProcessDeadlineWatcher(dueAtEpochMs)
        if (hasNotif) {
            val language = preferencesRepository.preferences.first().language
            restTimerScheduler.showOngoingNotification(
                dueAtEpochMs = dueAtEpochMs,
                planName = planName,
                language = language,
            )
        }
        overlayFlow.update {
            it.copy(
                isExactAlarmAvailable = exactAvailable,
                hasNotificationPermission = hasNotif,
                showInexactFallbackNotice = mode == RestTimerScheduleMode.INEXACT_FALLBACK,
            )
        }
        if (!hasNotif && !notificationRequestedThisSession) {
            notificationRequestedThisSession = true
            _events.emit(ActiveWorkoutEvent.RequestNotificationPermission)
        }
    }

    /**
     * Lightweight single-shot coroutine suspension (no 1s polling loop, no foreground service)
     * that triggers idempotent timer completion at [dueAtEpochMs] while the app process remains
     * alive in foreground or background, complementing AlarmManager delivery.
     */
    private fun armInProcessDeadlineWatcher(dueAtEpochMs: Long) {
        if (inProcessDeadlineJob?.isActive == true && inProcessDeadlineTargetEpochMs == dueAtEpochMs) {
            return
        }
        inProcessDeadlineJob?.cancel()
        inProcessDeadlineTargetEpochMs = dueAtEpochMs
        val remainingMs = (dueAtEpochMs - clockProvider.nowEpochMs()).coerceAtLeast(0L)
        inProcessDeadlineJob = viewModelScope.launch {
            if (remainingMs > 0L) {
                delay(remainingMs)
            }
            completeExpiredTimerIfDue()
        }
    }

    private fun cancelInProcessDeadlineWatcher() {
        inProcessDeadlineJob?.cancel()
        inProcessDeadlineJob = null
        inProcessDeadlineTargetEpochMs = null
    }

    private suspend fun completeExpiredTimerIfDue() {
        val completed = restTimerExpirationCoordinator.completeIfDue()
        if (completed) {
            cancelInProcessDeadlineWatcher()
            manualTickTrigger.value = clockProvider.nowEpochMs()
            overlayFlow.update { it.copy(userMessage = "Rest timer finished!") }
        }
    }

    private fun setError(message: String) {
        overlayFlow.update { it.copy(errorMessage = message) }
    }

    private fun buildInitialRawInputs(set: ActiveDraftSet, unit: WeightUnit): RawSetInputs =
        RawSetInputs(
            weightText = set.weightMg?.let { SetInputValidator.formatWeightValue(it, unit) }.orEmpty(),
            repsText = set.reps?.toString().orEmpty(),
            durationText = set.durationSeconds?.let { SetInputValidator.formatDurationMmSs(it) }.orEmpty(),
        )

    private data class UiExtras(
        val rawInputs: Map<String, RawSetInputs>,
        val prevPerf: Map<String, WorkoutSessionExercise>,
        val overlay: OverlayState,
        val lastDeleted: DeletedSetSnapshot?,
        val localNote: String?,
    )

    companion object {
        fun formatPresetLabel(seconds: Int): String = when {
            seconds < 120 -> "${seconds}s"
            seconds % 60 == 0 -> "${seconds / 60}m"
            else -> SetInputValidator.formatDurationMmSs(seconds)
        }
    }
}
