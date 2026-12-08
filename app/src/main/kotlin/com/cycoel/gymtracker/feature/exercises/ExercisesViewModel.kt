package com.cycoel.gymtracker.feature.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.DispatcherProvider
import com.cycoel.gymtracker.core.common.flowOnIfNotNull
import com.cycoel.gymtracker.core.validation.NameNormalizer
import com.cycoel.gymtracker.domain.masterdata.ExerciseFilter
import com.cycoel.gymtracker.domain.masterdata.ExerciseFilterCriteria
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.repository.CategoryRepository
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ExercisesViewModel private constructor(
    private val exerciseRepository: ExerciseRepository,
    private val categoryRepository: CategoryRepository,
    private val preferencesRepository: PreferencesRepository,
    computeDispatcher: CoroutineDispatcher?,
) : ViewModel() {

    @Inject
    constructor(
        exerciseRepository: ExerciseRepository,
        categoryRepository: CategoryRepository,
        preferencesRepository: PreferencesRepository,
        dispatchers: DispatcherProvider,
    ) : this(
        exerciseRepository = exerciseRepository,
        categoryRepository = categoryRepository,
        preferencesRepository = preferencesRepository,
        computeDispatcher = dispatchers.default,
    )

    constructor(
        exerciseRepository: ExerciseRepository,
        categoryRepository: CategoryRepository,
        preferencesRepository: PreferencesRepository,
    ) : this(
        exerciseRepository = exerciseRepository,
        categoryRepository = categoryRepository,
        preferencesRepository = preferencesRepository,
        computeDispatcher = null,
    )

    private val filterFlow = MutableStateFlow(ExerciseFilterCriteria())
    private val editorFlow = MutableStateFlow<ExerciseEditorState?>(null)
    private val pendingDeleteFlow = MutableStateFlow<Exercise?>(null)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    private val dataFlow = combine(
        exerciseRepository.observeActiveAndArchived(),
        categoryRepository.observeAll(CategorySortMode.ALPHABETICAL),
        preferencesRepository.preferences,
    ) { exercises, categories, prefs ->
        Triple(exercises, categories, prefs.exerciseListViewMode)
    }

    private val dialogStateFlow = combine(
        editorFlow,
        pendingDeleteFlow,
        errorMessageFlow,
        userMessageFlow,
    ) { editor, pendingDelete, errorMsg, userMsg ->
        DialogOverlayState(editor, pendingDelete, errorMsg, userMsg)
    }

    val uiState: StateFlow<ExercisesUiState> = combine(
        dataFlow,
        filterFlow,
        dialogStateFlow,
    ) { (exercises, categories, viewMode), filter, overlay ->
        val categoryMap = categories.associateBy { it.id }
        val filtered = ExerciseFilter.filter(exercises, filter)
            // Show active exercises first, then archived exercises, alphabetically within each group.
            .sortedWith(
                compareBy<Exercise> { it.lifecycle == EntityLifecycle.ARCHIVED }
                    .thenBy { it.normalizedName },
            )
            .map { exercise ->
                ExerciseListItemUi(
                    exercise = exercise,
                    categories = exercise.categoryIds.mapNotNull { categoryMap[it] },
                )
            }

        ExercisesUiState(
            isLoading = false,
            items = filtered,
            totalExerciseCount = exercises.size,
            categories = categories,
            filter = filter,
            viewMode = viewMode,
            editor = overlay.editor,
            pendingDeleteExercise = overlay.pendingDelete,
            errorMessage = overlay.errorMessage,
            userMessage = overlay.userMessage,
        )
    }.catch { throwable ->
        emit(
            ExercisesUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "Failed to load exercises.",
            ),
        )
    }.flowOnIfNotNull(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExercisesUiState(isLoading = true),
    )

    fun onQueryChange(query: String) {
        filterFlow.update { it.copy(query = query) }
    }

    fun onToggleTypeFilter(type: ExerciseType) {
        filterFlow.update { current ->
            val updated = if (type in current.selectedTypes) {
                current.selectedTypes - type
            } else {
                current.selectedTypes + type
            }
            current.copy(selectedTypes = updated)
        }
    }

    fun onToggleCategoryFilter(categoryId: String) {
        filterFlow.update { current ->
            val updated = if (categoryId in current.selectedCategoryIds) {
                current.selectedCategoryIds - categoryId
            } else {
                current.selectedCategoryIds + categoryId
            }
            current.copy(selectedCategoryIds = updated)
        }
    }

    fun onToggleIncludeArchived() {
        filterFlow.update { it.copy(includeArchived = !it.includeArchived) }
    }

    fun onClearFilters() {
        filterFlow.update {
            it.copy(
                query = "",
                selectedTypes = emptySet(),
                selectedCategoryIds = emptySet(),
            )
        }
    }

    fun onToggleViewMode() {
        val next = when (uiState.value.viewMode) {
            ListViewMode.LIST -> ListViewMode.CARD
            ListViewMode.CARD -> ListViewMode.LIST
        }
        viewModelScope.launch {
            preferencesRepository.setExerciseListViewMode(next)
        }
    }

    fun onOpenCreateEditor() {
        editorFlow.value = ExerciseEditorState()
    }

    fun onOpenEditEditor(exercise: Exercise) {
        if (exercise.lifecycle == EntityLifecycle.DELETED) return
        editorFlow.value = ExerciseEditorState(
            editingExerciseId = exercise.id,
            originalType = exercise.type,
            name = exercise.name,
            type = exercise.type,
            selectedCategoryIds = exercise.categoryIds.toSet(),
        )
    }

    fun onDismissEditor() {
        editorFlow.value = null
    }

    fun onEditorNameChange(name: String) {
        editorFlow.update { it?.copy(name = name, nameError = null) }
    }

    fun onEditorTypeChange(type: ExerciseType) {
        editorFlow.update { it?.copy(type = type) }
    }

    fun onEditorToggleCategory(categoryId: String) {
        editorFlow.update { current ->
            if (current == null) return@update null
            val updated = if (categoryId in current.selectedCategoryIds) {
                current.selectedCategoryIds - categoryId
            } else {
                current.selectedCategoryIds + categoryId
            }
            current.copy(selectedCategoryIds = updated)
        }
    }

    fun onOpenInlineCategoryDialog() {
        editorFlow.update {
            it?.copy(
                inlineCategoryDialogOpen = true,
                inlineCategoryName = "",
                inlineCategoryError = null,
            )
        }
    }

    fun onDismissInlineCategoryDialog() {
        editorFlow.update {
            it?.copy(
                inlineCategoryDialogOpen = false,
                inlineCategoryName = "",
                inlineCategoryError = null,
            )
        }
    }

    fun onInlineCategoryNameChange(name: String) {
        editorFlow.update { it?.copy(inlineCategoryName = name, inlineCategoryError = null) }
    }

    fun onConfirmInlineCategory() {
        val editor = editorFlow.value ?: return
        val sanitized = NameNormalizer.sanitizeDisplayName(editor.inlineCategoryName)
        if (sanitized.isEmpty()) {
            editorFlow.update { it?.copy(inlineCategoryError = "Category name cannot be empty.") }
            return
        }

        viewModelScope.launch {
            editorFlow.update { it?.copy(isCreatingInlineCategory = true, inlineCategoryError = null) }
            try {
                val normalized = NameNormalizer.normalizeForUniqueness(sanitized)
                if (categoryRepository.isNameTaken(normalized)) {
                    editorFlow.update {
                        it?.copy(
                            isCreatingInlineCategory = false,
                            inlineCategoryError = "A category with this name already exists.",
                        )
                    }
                    return@launch
                }
                val created = categoryRepository.create(sanitized)
                // PRD §5.2: newly created category from Exercise form is automatically selected.
                editorFlow.update { current ->
                    current?.copy(
                        selectedCategoryIds = current.selectedCategoryIds + created.id,
                        inlineCategoryDialogOpen = false,
                        inlineCategoryName = "",
                        inlineCategoryError = null,
                        isCreatingInlineCategory = false,
                    )
                }
            } catch (e: Exception) {
                editorFlow.update {
                    it?.copy(
                        isCreatingInlineCategory = false,
                        inlineCategoryError = e.message ?: "Failed to create category.",
                    )
                }
            }
        }
    }

    fun onSaveEditor() {
        val editor = editorFlow.value ?: return
        val sanitized = NameNormalizer.sanitizeDisplayName(editor.name)
        if (sanitized.isEmpty()) {
            editorFlow.update { it?.copy(nameError = "Exercise name cannot be empty.") }
            return
        }

        viewModelScope.launch {
            editorFlow.update { it?.copy(isSaving = true, nameError = null) }
            try {
                val normalized = NameNormalizer.normalizeForUniqueness(sanitized)
                if (exerciseRepository.isNameReserved(normalized, excludeExerciseId = editor.editingExerciseId)) {
                    editorFlow.update {
                        it?.copy(
                            isSaving = false,
                            nameError = "This exercise name is already used or reserved.",
                        )
                    }
                    return@launch
                }

                if (editor.editingExerciseId == null) {
                    exerciseRepository.create(
                        name = sanitized,
                        type = editor.type,
                        categoryIds = editor.selectedCategoryIds.toList(),
                    )
                    userMessageFlow.value = "Exercise \"$sanitized\" created."
                } else {
                    exerciseRepository.update(
                        id = editor.editingExerciseId,
                        name = sanitized,
                        type = editor.type,
                        categoryIds = editor.selectedCategoryIds.toList(),
                    )
                    userMessageFlow.value = "Exercise \"$sanitized\" updated."
                }
                editorFlow.value = null
            } catch (e: Exception) {
                editorFlow.update {
                    it?.copy(
                        isSaving = false,
                        nameError = e.message ?: "Failed to save exercise.",
                    )
                }
            }
        }
    }

    fun onArchiveExercise(exercise: Exercise) {
        viewModelScope.launch {
            try {
                exerciseRepository.archive(exercise.id)
                userMessageFlow.value = "\"${exercise.name}\" archived."
            } catch (e: Exception) {
                errorMessageFlow.value = e.message ?: "Failed to archive exercise."
            }
        }
    }

    fun onRestoreExercise(exercise: Exercise) {
        viewModelScope.launch {
            try {
                exerciseRepository.restore(exercise.id)
                userMessageFlow.value = "\"${exercise.name}\" restored."
            } catch (e: Exception) {
                errorMessageFlow.value = e.message ?: "Failed to restore exercise."
            }
        }
    }

    fun onRequestDeleteExercise(exercise: Exercise) {
        pendingDeleteFlow.value = exercise
    }

    fun onDismissDeleteExercise() {
        pendingDeleteFlow.value = null
    }

    fun onConfirmDeleteExercise() {
        val target = pendingDeleteFlow.value ?: return
        viewModelScope.launch {
            try {
                exerciseRepository.deletePermanently(target.id)
                pendingDeleteFlow.value = null
                userMessageFlow.value = "\"${target.name}\" deleted permanently."
            } catch (e: Exception) {
                pendingDeleteFlow.value = null
                errorMessageFlow.value = e.message ?: "Failed to delete exercise."
            }
        }
    }

    fun onConsumeMessages() {
        errorMessageFlow.value = null
        userMessageFlow.value = null
    }

    private data class DialogOverlayState(
        val editor: ExerciseEditorState?,
        val pendingDelete: Exercise?,
        val errorMessage: String?,
        val userMessage: String?,
    )
}
