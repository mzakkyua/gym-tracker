package com.cycoel.gymtracker.feature.history.edit

import com.cycoel.gymtracker.domain.history.DateTimeValidationErrorType
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.WeightUnit
import java.time.LocalDate
import java.time.LocalTime

data class EditableSetRowUi(
    val id: String,
    val createdAtEpochMs: Long,
    val bodyweightMode: BodyweightMode?,
    val weightText: String,
    val repsText: String,
    val durationText: String,
    val weightMg: Long?,
    val reps: Int?,
    val durationSeconds: Int?,
    val weightError: String? = null,
    val repsError: String? = null,
    val durationError: String? = null,
)

data class EditableExerciseUi(
    val sessionExerciseId: String,
    val displayName: String,
    val exerciseType: ExerciseType,
    val sets: List<EditableSetRowUi>,
)

data class EditWorkoutUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val isSaving: Boolean = false,
    val sessionId: String = "",
    val planName: String = "",
    val weightUnit: WeightUnit = WeightUnit.KG,
    val date: LocalDate = LocalDate.now(),
    val startTime: LocalTime = LocalTime.NOON,
    val endTime: LocalTime = LocalTime.NOON,
    val endsNextDay: Boolean = false,
    val activeDurationFormatted: String = "00:00",
    val dateTimeError: String? = null,
    val dateTimeErrorType: DateTimeValidationErrorType? = null,
    val note: String = "",
    val exercises: List<EditableExerciseUi> = emptyList(),
    val hasUnsavedChanges: Boolean = false,
    val showIncompleteSetsDialog: Boolean = false,
    val incompleteIgnoredCount: Int = 0,
    val showNoValidSetsDialog: Boolean = false,
    val showDiscardChangesDialog: Boolean = false,
    val errorMessage: String? = null,
)
