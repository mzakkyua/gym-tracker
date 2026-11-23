package com.cycoel.gymtracker.feature.plans

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.validation.NameNormalizer
import com.cycoel.gymtracker.domain.masterdata.ExerciseFilter
import com.cycoel.gymtracker.domain.masterdata.ExerciseFilterCriteria
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.repository.CategoryRepository
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.WorkoutPlanRepository
import com.cycoel.gymtracker.feature.exercises.ExerciseEditorState
import com.cycoel.gymtracker.feature.exercises.ExerciseListItemUi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class PlanBuilderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val workoutPlanRepository: WorkoutPlanRepository,
    private val exerciseRepository: ExerciseRepository,
    private val categoryRepository: CategoryRepository,
) : ViewModel() {

    private val editingPlanId: String? = savedStateHandle.get<String>(ARG_PLAN_ID)
        ?.takeIf { it.isNotBlank() }

    private val draftFlow = MutableStateFlow(
        DraftState(
            isLoading = editingPlanId != null,
        ),
    )

    private val pickerFilterFlow = MutableStateFlow(
        ExerciseFilterCriteria(includeArchived = false),
    )

    val uiState: StateFlow<PlanBuilderUiState> = combine(
        draftFlow,
        pickerFilterFlow,
        exerciseRepository.observeByLifecycle(EntityLifecycle.ACTIVE),
        categoryRepository.observeAll(CategorySortMode.ALPHABETICAL),
    ) { draft, pickerFilter, activeExercises, categories ->
        val categoryMap = categories.associateBy { it.id }
        val filteredActive = ExerciseFilter.filter(
            exercises = activeExercises,
            criteria = pickerFilter.copy(includeArchived = false),
        ).map { exercise ->
            ExerciseListItemUi(
                exercise = exercise,
                categories = exercise.categoryIds.mapNotNull { categoryMap[it] },
            )
        }

        PlanBuilderUiState(
            editingPlanId = editingPlanId,
            isLoading = draft.isLoading,
            notFound = draft.notFound,
            planName = draft.planName,
            nameError = draft.nameError,
            selectedExercises = draft.selectedExercises,
            exercisesError = draft.exercisesError,
            isPickerOpen = draft.isPickerOpen,
            pickerFilter = pickerFilter,
            availableActiveExercises = filteredActive,
            totalActiveExerciseCount = activeExercises.size,
            categories = categories,
            inlineExerciseEditor = draft.inlineExerciseEditor,
            isSaving = draft.isSaving,
            savedSuccessfully = draft.savedSuccessfully,
            errorMessage = draft.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlanBuilderUiState(
            editingPlanId = editingPlanId,
            isLoading = editingPlanId != null,
        ),
    )

    init {
        if (editingPlanId != null) {
            loadExistingPlan(editingPlanId)
        }
    }

    private fun loadExistingPlan(planId: String) {
        viewModelScope.launch {
            try {
                val plan = workoutPlanRepository.getById(planId)
                if (plan == null || plan.lifecycle == EntityLifecycle.DELETED) {
                    draftFlow.update { it.copy(isLoading = false, notFound = true) }
                    return@launch
                }
                val items = plan.exercises.map { item ->
                    val master = item.exercise
                    PlanBuilderExerciseItem(
                        exerciseId = item.exerciseId,
                        name = master?.name ?: "Deleted Exercise",
                        type = master?.type ?: ExerciseType.WEIGHTED,
                        lifecycle = master?.lifecycle ?: EntityLifecycle.DELETED,
                    )
                }
                draftFlow.update {
                    it.copy(
                        isLoading = false,
                        planName = plan.name,
                        selectedExercises = items,
                    )
                }
            } catch (e: Exception) {
                draftFlow.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Failed to load workout plan.",
                    )
                }
            }
        }
    }

    fun onPlanNameChange(name: String) {
        draftFlow.update { it.copy(planName = name, nameError = null, errorMessage = null) }
    }

    fun onOpenPicker() {
        draftFlow.update { it.copy(isPickerOpen = true) }
    }

    fun onDismissPicker() {
        draftFlow.update { it.copy(isPickerOpen = false) }
    }

    fun onPickerQueryChange(query: String) {
        pickerFilterFlow.update { it.copy(query = query) }
    }

    fun onPickerToggleType(type: ExerciseType) {
        pickerFilterFlow.update { current ->
            val updated = if (type in current.selectedTypes) {
                current.selectedTypes - type
            } else {
                current.selectedTypes + type
            }
            current.copy(selectedTypes = updated)
        }
    }

    fun onPickerToggleCategory(categoryId: String) {
        pickerFilterFlow.update { current ->
            val updated = if (categoryId in current.selectedCategoryIds) {
                current.selectedCategoryIds - categoryId
            } else {
                current.selectedCategoryIds + categoryId
            }
            current.copy(selectedCategoryIds = updated)
        }
    }

    fun onPickerClearFilters() {
        pickerFilterFlow.value = ExerciseFilterCriteria(includeArchived = false)
    }

    fun onToggleExerciseSelection(exercise: Exercise) {
        if (exercise.lifecycle != EntityLifecycle.ACTIVE) return
        draftFlow.update { current ->
            val exists = current.selectedExercises.any { it.exerciseId == exercise.id }
            val updated = if (exists) {
                current.selectedExercises.filterNot { it.exerciseId == exercise.id }
            } else {
                current.selectedExercises + PlanBuilderExerciseItem(
                    exerciseId = exercise.id,
                    name = exercise.name,
                    type = exercise.type,
                    lifecycle = exercise.lifecycle,
                )
            }
            current.copy(selectedExercises = updated, exercisesError = null)
        }
    }

    fun onRemoveExercise(exerciseId: String) {
        draftFlow.update { current ->
            current.copy(
                selectedExercises = current.selectedExercises.filterNot { it.exerciseId == exerciseId },
            )
        }
    }

    fun onMoveExercise(fromIndex: Int, toIndex: Int) {
        draftFlow.update { current ->
            if (fromIndex == toIndex) return@update current
            if (fromIndex !in current.selectedExercises.indices || toIndex !in current.selectedExercises.indices) {
                return@update current
            }
            val mutable = current.selectedExercises.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            current.copy(selectedExercises = mutable)
        }
    }

    // ── Inline Create Exercise from Plan Builder (PRD §5.3) ───────────────────

    fun onOpenInlineExerciseEditor() {
        draftFlow.update { it.copy(inlineExerciseEditor = ExerciseEditorState()) }
    }

    fun onDismissInlineExerciseEditor() {
        draftFlow.update { it.copy(inlineExerciseEditor = null) }
    }

    fun onInlineExerciseNameChange(name: String) {
        draftFlow.update {
            it.copy(inlineExerciseEditor = it.inlineExerciseEditor?.copy(name = name, nameError = null))
        }
    }

    fun onInlineExerciseTypeChange(type: ExerciseType) {
        draftFlow.update {
            it.copy(inlineExerciseEditor = it.inlineExerciseEditor?.copy(type = type))
        }
    }

    fun onInlineExerciseToggleCategory(categoryId: String) {
        draftFlow.update { current ->
            val editor = current.inlineExerciseEditor ?: return@update current
            val updated = if (categoryId in editor.selectedCategoryIds) {
                editor.selectedCategoryIds - categoryId
            } else {
                editor.selectedCategoryIds + categoryId
            }
            current.copy(inlineExerciseEditor = editor.copy(selectedCategoryIds = updated))
        }
    }

    fun onOpenInlineCategoryDialog() {
        draftFlow.update { current ->
            current.copy(
                inlineExerciseEditor = current.inlineExerciseEditor?.copy(
                    inlineCategoryDialogOpen = true,
                    inlineCategoryName = "",
                    inlineCategoryError = null,
                ),
            )
        }
    }

    fun onDismissInlineCategoryDialog() {
        draftFlow.update { current ->
            current.copy(
                inlineExerciseEditor = current.inlineExerciseEditor?.copy(
                    inlineCategoryDialogOpen = false,
                    inlineCategoryName = "",
                    inlineCategoryError = null,
                ),
            )
        }
    }

    fun onInlineCategoryNameChange(name: String) {
        draftFlow.update { current ->
            current.copy(
                inlineExerciseEditor = current.inlineExerciseEditor?.copy(
                    inlineCategoryName = name,
                    inlineCategoryError = null,
                ),
            )
        }
    }

    fun onConfirmInlineCategory() {
        val editor = draftFlow.value.inlineExerciseEditor ?: return
        val sanitized = NameNormalizer.sanitizeDisplayName(editor.inlineCategoryName)
        if (sanitized.isEmpty()) {
            draftFlow.update {
                it.copy(
                    inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                        inlineCategoryError = "Category name cannot be empty.",
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            draftFlow.update {
                it.copy(
                    inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                        isCreatingInlineCategory = true,
                        inlineCategoryError = null,
                    ),
                )
            }
            try {
                val normalized = NameNormalizer.normalizeForUniqueness(sanitized)
                if (categoryRepository.isNameTaken(normalized)) {
                    draftFlow.update {
                        it.copy(
                            inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                                isCreatingInlineCategory = false,
                                inlineCategoryError = "A category with this name already exists.",
                            ),
                        )
                    }
                    return@launch
                }
                val created = categoryRepository.create(sanitized)
                draftFlow.update { current ->
                    val currentEditor = current.inlineExerciseEditor ?: return@update current
                    current.copy(
                        inlineExerciseEditor = currentEditor.copy(
                            selectedCategoryIds = currentEditor.selectedCategoryIds + created.id,
                            inlineCategoryDialogOpen = false,
                            inlineCategoryName = "",
                            inlineCategoryError = null,
                            isCreatingInlineCategory = false,
                        ),
                    )
                }
            } catch (e: Exception) {
                draftFlow.update {
                    it.copy(
                        inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                            isCreatingInlineCategory = false,
                            inlineCategoryError = e.message ?: "Failed to create category.",
                        ),
                    )
                }
            }
        }
    }

    fun onSaveInlineExercise() {
        val editor = draftFlow.value.inlineExerciseEditor ?: return
        val sanitized = NameNormalizer.sanitizeDisplayName(editor.name)
        if (sanitized.isEmpty()) {
            draftFlow.update {
                it.copy(
                    inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                        nameError = "Exercise name cannot be empty.",
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            draftFlow.update {
                it.copy(
                    inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                        isSaving = true,
                        nameError = null,
                    ),
                )
            }
            try {
                val normalized = NameNormalizer.normalizeForUniqueness(sanitized)
                if (exerciseRepository.isNameReserved(normalized)) {
                    draftFlow.update {
                        it.copy(
                            inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                                isSaving = false,
                                nameError = "This exercise name is already used or reserved.",
                            ),
                        )
                    }
                    return@launch
                }

                val created = exerciseRepository.create(
                    name = sanitized,
                    type = editor.type,
                    categoryIds = editor.selectedCategoryIds.toList(),
                )
                // PRD §5.3: newly created exercise is added to Personal Exercise List AND auto-selected for the Plan.
                draftFlow.update { current ->
                    val alreadyPresent = current.selectedExercises.any { it.exerciseId == created.id }
                    val updatedExercises = if (alreadyPresent) {
                        current.selectedExercises
                    } else {
                        current.selectedExercises + PlanBuilderExerciseItem(
                            exerciseId = created.id,
                            name = created.name,
                            type = created.type,
                            lifecycle = created.lifecycle,
                        )
                    }
                    current.copy(
                        selectedExercises = updatedExercises,
                        exercisesError = null,
                        inlineExerciseEditor = null,
                    )
                }
            } catch (e: Exception) {
                draftFlow.update {
                    it.copy(
                        inlineExerciseEditor = it.inlineExerciseEditor?.copy(
                            isSaving = false,
                            nameError = e.message ?: "Failed to create exercise.",
                        ),
                    )
                }
            }
        }
    }

    // ── Save Plan ─────────────────────────────────────────────────────────────

    fun onSavePlan() {
        val current = draftFlow.value
        val sanitizedName = NameNormalizer.sanitizeDisplayName(current.planName)
        val nameErr = if (sanitizedName.isEmpty()) "Plan name cannot be empty." else null
        val exercisesErr = if (current.selectedExercises.isEmpty()) {
            "A workout plan requires at least 1 exercise."
        } else {
            null
        }

        if (nameErr != null || exercisesErr != null) {
            draftFlow.update { it.copy(nameError = nameErr, exercisesError = exercisesErr) }
            return
        }

        val orderedIds = current.selectedExercises.map { it.exerciseId }
        viewModelScope.launch {
            draftFlow.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                if (editingPlanId == null) {
                    workoutPlanRepository.create(
                        name = sanitizedName,
                        orderedExerciseIds = orderedIds,
                    )
                } else {
                    workoutPlanRepository.update(
                        id = editingPlanId,
                        name = sanitizedName,
                        orderedExerciseIds = orderedIds,
                    )
                }
                draftFlow.update { it.copy(isSaving = false, savedSuccessfully = true) }
            } catch (e: Exception) {
                draftFlow.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "Failed to save workout plan.",
                    )
                }
            }
        }
    }

    fun onConsumeError() {
        draftFlow.update { it.copy(errorMessage = null) }
    }

    private data class DraftState(
        val isLoading: Boolean = false,
        val notFound: Boolean = false,
        val planName: String = "",
        val nameError: String? = null,
        val selectedExercises: List<PlanBuilderExerciseItem> = emptyList(),
        val exercisesError: String? = null,
        val isPickerOpen: Boolean = false,
        val inlineExerciseEditor: ExerciseEditorState? = null,
        val isSaving: Boolean = false,
        val savedSuccessfully: Boolean = false,
        val errorMessage: String? = null,
    )

    companion object {
        const val ARG_PLAN_ID = "planId"
    }
}
