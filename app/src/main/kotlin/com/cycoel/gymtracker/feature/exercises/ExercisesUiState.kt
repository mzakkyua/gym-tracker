package com.cycoel.gymtracker.feature.exercises

import com.cycoel.gymtracker.domain.masterdata.ExerciseFilterCriteria
import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.ListViewMode

data class ExerciseListItemUi(
    val exercise: Exercise,
    val categories: List<Category>,
)

data class ExerciseEditorState(
    val editingExerciseId: String? = null,
    val originalType: ExerciseType? = null,
    val name: String = "",
    val type: ExerciseType = ExerciseType.WEIGHTED,
    val selectedCategoryIds: Set<String> = emptySet(),
    val nameError: String? = null,
    val isSaving: Boolean = false,
    val inlineCategoryDialogOpen: Boolean = false,
    val inlineCategoryName: String = "",
    val inlineCategoryError: String? = null,
    val isCreatingInlineCategory: Boolean = false,
) {
    val isEditMode: Boolean get() = editingExerciseId != null
    val showTypeChangeNotice: Boolean
        get() = isEditMode && originalType != null && originalType != type
}

data class ExercisesUiState(
    val isLoading: Boolean = true,
    val items: List<ExerciseListItemUi> = emptyList(),
    val totalExerciseCount: Int = 0,
    val categories: List<Category> = emptyList(),
    val filter: ExerciseFilterCriteria = ExerciseFilterCriteria(),
    val viewMode: ListViewMode = ListViewMode.LIST,
    val editor: ExerciseEditorState? = null,
    val pendingDeleteExercise: Exercise? = null,
    val errorMessage: String? = null,
    val userMessage: String? = null,
)
