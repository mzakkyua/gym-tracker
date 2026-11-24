package com.cycoel.gymtracker.feature.history.detail

import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus

data class WorkoutDetailSetUi(
    val setId: String,
    val setNumber: Int,
    val summaryText: String,
    val prBadges: List<String>,
)

data class WorkoutDetailExerciseUi(
    val id: String,
    val displayName: String,
    val exerciseType: ExerciseType,
    val status: SessionExerciseStatus,
    val exercisePrBadges: List<String>,
    val sets: List<WorkoutDetailSetUi>,
)

data class WorkoutDetailUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val sessionId: String = "",
    val planName: String = "",
    val formattedDate: String = "",
    val formattedTimeAndDuration: String = "",
    val totalSets: Int = 0,
    val totalReps: Int = 0,
    val formattedVolume: String = "0 kg",
    val note: String = "",
    val exercises: List<WorkoutDetailExerciseUi> = emptyList(),
    val showDeleteConfirmDialog: Boolean = false,
)
