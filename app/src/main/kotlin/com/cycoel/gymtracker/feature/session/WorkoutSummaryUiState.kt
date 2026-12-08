package com.cycoel.gymtracker.feature.session

import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.pr.NewPersonalRecord

data class SummaryExerciseDetailUi(
    val id: String,
    val name: String,
    val type: ExerciseType,
    val status: SessionExerciseStatus,
    val setDescriptions: List<String>,
    val isExpanded: Boolean,
)

data class WorkoutSummaryUiState(
    val isLoading: Boolean = true,
    val hasDraftOrSaved: Boolean = false,
    val isSaved: Boolean = false,
    val isSaving: Boolean = false,
    val planName: String = "",
    val startedAtEpochMs: Long = 0L,
    val endedAtEpochMs: Long = 0L,
    val timezoneId: String = "UTC",
    val activeDurationSeconds: Long = 0L,
    val totalValidSets: Int = 0,
    val totalReps: Int = 0,
    val totalVolumeFormatted: String = "0 kg",
    val completedExerciseCount: Int = 0,
    val skippedExerciseCount: Int = 0,
    val ignoredRowCount: Int = 0,
    val autoCompletedValidCount: Int = 0,
    val checkedValidSetCount: Int = 0,
    val canSave: Boolean = false,
    val note: String = "",
    val weightUnit: WeightUnit = WeightUnit.KG,
    val newRecords: List<NewPersonalRecord> = emptyList(),
    val exerciseDetails: List<SummaryExerciseDetailUi> = emptyList(),
    val showUncompletedSetsDialog: Boolean = false,
    val showIncompleteSetsDialog: Boolean = false,
    val showConfirmSaveDialog: Boolean = false,
    val showNoValidSetsDialog: Boolean = false,
    val showDiscardDialog: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface WorkoutSummaryEvent {
    data object NavigateAfterDiscard : WorkoutSummaryEvent
}
