package com.cycoel.gymtracker.feature.plans

import com.cycoel.gymtracker.domain.masterdata.ExerciseFilterCriteria
import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.feature.exercises.ExerciseEditorState
import com.cycoel.gymtracker.feature.exercises.ExerciseListItemUi

data class PlansUiState(
    val isLoading: Boolean = true,
    val activePlans: List<WorkoutPlan> = emptyList(),
    val archivedPlans: List<WorkoutPlan> = emptyList(),
    val lastUsedAtByPlanId: Map<String, Long> = emptyMap(),
    val pendingDeletePlan: WorkoutPlan? = null,
    val errorMessage: String? = null,
    val userMessage: String? = null,
) {
    val isEmpty: Boolean get() = activePlans.isEmpty() && archivedPlans.isEmpty()
}

data class PlanBuilderExerciseItem(
    val exerciseId: String,
    val name: String,
    val type: ExerciseType,
    val lifecycle: EntityLifecycle,
) {
    val isDeletedTombstone: Boolean get() = lifecycle == EntityLifecycle.DELETED
    val isArchived: Boolean get() = lifecycle == EntityLifecycle.ARCHIVED
}

data class PlanBuilderUiState(
    val editingPlanId: String? = null,
    val isLoading: Boolean = false,
    val notFound: Boolean = false,
    val planName: String = "",
    val nameError: String? = null,
    val selectedExercises: List<PlanBuilderExerciseItem> = emptyList(),
    val exercisesError: String? = null,
    val isPickerOpen: Boolean = false,
    val pickerFilter: ExerciseFilterCriteria = ExerciseFilterCriteria(includeArchived = false),
    val availableActiveExercises: List<ExerciseListItemUi> = emptyList(),
    val totalActiveExerciseCount: Int = 0,
    val categories: List<Category> = emptyList(),
    val inlineExerciseEditor: ExerciseEditorState? = null,
    val isSaving: Boolean = false,
    val savedSuccessfully: Boolean = false,
    val errorMessage: String? = null,
) {
    val isEditMode: Boolean get() = editingPlanId != null
    val selectedExerciseIds: Set<String> get() = selectedExercises.mapTo(HashSet()) { it.exerciseId }
}
