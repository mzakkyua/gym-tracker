package com.cycoel.gymtracker.feature.session

import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutDraftState

data class ActiveSetUi(
    val id: String,
    val position: Int,
    val isCompleted: Boolean,
    val bodyweightMode: BodyweightMode?,
    val weightText: String,
    val repsText: String,
    val durationText: String,
    val validationError: String? = null,
)

data class ActiveExerciseUi(
    val id: String,
    val exerciseId: String?,
    val name: String,
    val type: ExerciseType,
    val previousPerformanceText: String?,
    val sets: List<ActiveSetUi>,
)

data class RestTimerUi(
    val status: RestTimerStatus = RestTimerStatus.IDLE,
    val configuredDurationSeconds: Int = 180,
    val remainingSeconds: Int = 180,
    val defaultRestDurationSeconds: Int = 180,
    val isSoundEnabled: Boolean = true,
    val isExactAlarmAvailable: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val showInexactFallbackNotice: Boolean = false,
)

data class ActiveWorkoutUiState(
    val isLoading: Boolean = true,
    val hasDraft: Boolean = false,
    val planName: String = "",
    val workoutState: WorkoutDraftState = WorkoutDraftState.ACTIVE,
    val activeDurationSeconds: Long = 0L,
    val note: String = "",
    val weightUnit: WeightUnit = WeightUnit.KG,
    val exercises: List<ActiveExerciseUi> = emptyList(),
    val restTimer: RestTimerUi = RestTimerUi(),
    val isRestTimerSheetOpen: Boolean = false,
    val isCustomTimerDialogOpen: Boolean = false,
    val pendingTimerRestartSeconds: Int? = null,
    val isDiscardDialogOpen: Boolean = false,
    val isPauseToLeaveDialogOpen: Boolean = false,
    val canUndoDeleteSet: Boolean = false,
    val userMessage: String? = null,
    val errorMessage: String? = null,
) {
    val isPaused: Boolean get() = workoutState == WorkoutDraftState.PAUSED
    val isActive: Boolean get() = hasDraft && workoutState == WorkoutDraftState.ACTIVE
}

sealed interface ActiveWorkoutEvent {
    data object NavigateToSummary : ActiveWorkoutEvent
    data object NavigateAfterDiscard : ActiveWorkoutEvent
    data object RequestNotificationPermission : ActiveWorkoutEvent
    data class FocusSet(val setId: String) : ActiveWorkoutEvent
}
