package com.cycoel.gymtracker.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutPlanRepository
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.EngineResult
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.SetValidationResult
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppSessionUiState(
    val hasDraft: Boolean = false,
    val isWorkoutActive: Boolean = false,
    val isWorkoutPaused: Boolean = false,
    val draftPlanName: String = "",
    val draftCompletedExerciseCount: Int = 0,
    val draftTotalExerciseCount: Int = 0,
    val showLaunchRecoveryDialog: Boolean = false,
    val showDiscardConfirmDialog: Boolean = false,
    val conflictDraftPlanName: String? = null,
    val errorMessage: String? = null,
)

sealed interface AppSessionEvent {
    data object NavigateToActiveWorkout : AppSessionEvent
}

/**
 * Top-level coordinator observing [ActiveDraftRepository] to enforce PRD §4.1 & §5.7:
 * - Single active draft invariant (prevents starting a conflicting second session)
 * - App launch draft recovery prompt (Resume or Discard with permanent confirmation)
 * - Bottom navigation lock state (locked when ACTIVE, unlocked when PAUSED)
 * - Starting a new session snapshot from an active Workout Plan
 */
@HiltViewModel
class AppSessionCoordinatorViewModel @Inject constructor(
    private val activeDraftRepository: ActiveDraftRepository,
    private val workoutPlanRepository: WorkoutPlanRepository,
    private val preferencesRepository: PreferencesRepository,
    private val restTimerScheduler: RestTimerScheduler,
    private val idGenerator: IdGenerator,
    private val clockProvider: ClockProvider,
) : ViewModel() {

    private data class OverlayState(
        val showLaunchRecoveryDialog: Boolean = false,
        val showDiscardConfirmDialog: Boolean = false,
        val conflictDraftPlanName: String? = null,
        val errorMessage: String? = null,
    )

    private val overlayFlow = MutableStateFlow(OverlayState())
    private var launchRecoveryEvaluated = false

    private val _events = MutableSharedFlow<AppSessionEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<AppSessionEvent> = _events.asSharedFlow()

    val uiState: StateFlow<AppSessionUiState> = combine(
        activeDraftRepository.observeActiveDraft(),
        overlayFlow,
    ) { draft, overlay ->
        if (draft == null) {
            AppSessionUiState(
                hasDraft = false,
                isWorkoutActive = false,
                isWorkoutPaused = false,
                errorMessage = overlay.errorMessage,
            )
        } else {
            val completedExercises = draft.exercises.count { ex ->
                ex.sets.any { set ->
                    SetInputValidator.validate(set, ex.exerciseTypeSnapshot) is SetValidationResult.Valid
                }
            }
            AppSessionUiState(
                hasDraft = true,
                isWorkoutActive = draft.workoutState == WorkoutDraftState.ACTIVE,
                isWorkoutPaused = draft.workoutState == WorkoutDraftState.PAUSED,
                draftPlanName = draft.planNameSnapshot,
                draftCompletedExerciseCount = completedExercises,
                draftTotalExerciseCount = draft.exercises.size,
                showLaunchRecoveryDialog = overlay.showLaunchRecoveryDialog,
                showDiscardConfirmDialog = overlay.showDiscardConfirmDialog,
                conflictDraftPlanName = overlay.conflictDraftPlanName,
                errorMessage = overlay.errorMessage,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSessionUiState(),
    )

    init {
        viewModelScope.launch {
            val existingDraft = activeDraftRepository.getActiveDraft()
            if (!launchRecoveryEvaluated) {
                launchRecoveryEvaluated = true
                if (existingDraft != null) {
                    overlayFlow.update { it.copy(showLaunchRecoveryDialog = true) }
                }
            }
        }
    }

    fun onStartWorkoutFromPlan(planId: String) {
        viewModelScope.launch {
            val existingDraft = activeDraftRepository.getActiveDraft()
            if (existingDraft != null) {
                overlayFlow.update {
                    it.copy(
                        showLaunchRecoveryDialog = false,
                        conflictDraftPlanName = existingDraft.planNameSnapshot,
                    )
                }
                return@launch
            }

            val plan = workoutPlanRepository.getById(planId)
            if (plan == null) {
                overlayFlow.update { it.copy(errorMessage = "Workout plan not found.") }
                return@launch
            }

            val prefs = preferencesRepository.preferences.first()
            val result = WorkoutSessionEngine.startSessionFromPlan(
                plan = plan,
                defaultRestDurationSeconds = prefs.defaultRestDurationSeconds,
                nowEpochMs = clockProvider.nowEpochMs(),
                zoneId = clockProvider.currentZoneId(),
                idGenerator = idGenerator,
            )

            when (result) {
                is EngineResult.Error -> {
                    overlayFlow.update { it.copy(errorMessage = result.message) }
                }
                is EngineResult.Success -> {
                    launchRecoveryEvaluated = true
                    activeDraftRepository.saveDraft(result.value)
                    overlayFlow.update {
                        it.copy(
                            showLaunchRecoveryDialog = false,
                            conflictDraftPlanName = null,
                            errorMessage = null,
                        )
                    }
                    _events.emit(AppSessionEvent.NavigateToActiveWorkout)
                }
            }
        }
    }

    fun onResumeWorkout() {
        launchRecoveryEvaluated = true
        overlayFlow.update {
            it.copy(
                showLaunchRecoveryDialog = false,
                conflictDraftPlanName = null,
            )
        }
        viewModelScope.launch {
            _events.emit(AppSessionEvent.NavigateToActiveWorkout)
        }
    }

    fun onDismissConflictDialog() {
        overlayFlow.update { it.copy(conflictDraftPlanName = null) }
    }

    fun onRequestDiscardDraft() {
        overlayFlow.update {
            it.copy(
                showLaunchRecoveryDialog = false,
                conflictDraftPlanName = null,
                showDiscardConfirmDialog = true,
            )
        }
    }

    fun onKeepDraftFromDiscard() {
        overlayFlow.update { it.copy(showDiscardConfirmDialog = false) }
    }

    fun onConfirmDiscardDraft() {
        viewModelScope.launch {
            restTimerScheduler.cancel()
            activeDraftRepository.clearDraft()
            overlayFlow.update {
                it.copy(
                    showLaunchRecoveryDialog = false,
                    showDiscardConfirmDialog = false,
                    conflictDraftPlanName = null,
                )
            }
        }
    }

    fun onConsumeError() {
        overlayFlow.update { it.copy(errorMessage = null) }
    }
}
