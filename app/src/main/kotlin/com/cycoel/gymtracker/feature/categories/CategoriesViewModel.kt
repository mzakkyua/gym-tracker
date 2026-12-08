package com.cycoel.gymtracker.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.DispatcherProvider
import com.cycoel.gymtracker.core.common.flowOnIfNotNull
import com.cycoel.gymtracker.core.validation.NameNormalizer
import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.repository.CategoryRepository
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CategoriesViewModel private constructor(
    private val categoryRepository: CategoryRepository,
    private val exerciseRepository: ExerciseRepository,
    private val preferencesRepository: PreferencesRepository,
    computeDispatcher: CoroutineDispatcher?,
) : ViewModel() {

    @Inject
    constructor(
        categoryRepository: CategoryRepository,
        exerciseRepository: ExerciseRepository,
        preferencesRepository: PreferencesRepository,
        dispatchers: DispatcherProvider,
    ) : this(
        categoryRepository = categoryRepository,
        exerciseRepository = exerciseRepository,
        preferencesRepository = preferencesRepository,
        computeDispatcher = dispatchers.default,
    )

    constructor(
        categoryRepository: CategoryRepository,
        exerciseRepository: ExerciseRepository,
        preferencesRepository: PreferencesRepository,
    ) : this(
        categoryRepository = categoryRepository,
        exerciseRepository = exerciseRepository,
        preferencesRepository = preferencesRepository,
        computeDispatcher = null,
    )

    private val editorFlow = MutableStateFlow<CategoryEditorState?>(null)
    private val pendingDeleteFlow = MutableStateFlow<Category?>(null)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val userMessageFlow = MutableStateFlow<String?>(null)
    private val optimisticOrderFlow = MutableStateFlow<List<String>?>(null)

    private val sortModeFlow = preferencesRepository.preferences
        .map { it.categorySortMode }
        .distinctUntilChanged()

    private val categoriesFlow = sortModeFlow.flatMapLatest { sortMode ->
        categoryRepository.observeAll(sortMode).map { categories -> sortMode to categories }
    }

    private val overlayFlow = combine(
        editorFlow,
        pendingDeleteFlow,
        errorMessageFlow,
        userMessageFlow,
    ) { editor, pendingDelete, errorMsg, userMsg ->
        CategoryOverlayState(editor, pendingDelete, errorMsg, userMsg)
    }

    val uiState: StateFlow<CategoriesUiState> = combine(
        categoriesFlow,
        exerciseRepository.observeActiveAndArchived(),
        optimisticOrderFlow,
        overlayFlow,
    ) { (sortMode, categories), exercises, optimisticOrder, overlay ->
        val countsByCategoryId = mutableMapOf<String, Int>()
        exercises.forEach { exercise ->
            exercise.categoryIds.forEach { categoryId ->
                countsByCategoryId[categoryId] = (countsByCategoryId[categoryId] ?: 0) + 1
            }
        }

        val orderedCategories = if (sortMode == CategorySortMode.CUSTOM && optimisticOrder != null) {
            val rank = optimisticOrder.withIndex().associate { (idx, id) -> id to idx }
            categories.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        } else {
            categories
        }

        val items = orderedCategories.map { category ->
            CategoryListItemUi(
                category = category,
                exerciseCount = countsByCategoryId[category.id] ?: 0,
            )
        }

        CategoriesUiState(
            isLoading = false,
            items = items,
            sortMode = sortMode,
            editor = overlay.editor,
            pendingDeleteCategory = overlay.pendingDelete,
            errorMessage = overlay.errorMessage,
            userMessage = overlay.userMessage,
        )
    }.catch { throwable ->
        emit(
            CategoriesUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "Failed to load categories.",
            ),
        )
    }.flowOnIfNotNull(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoriesUiState(isLoading = true),
    )

    fun onSortModeChange(sortMode: CategorySortMode) {
        optimisticOrderFlow.value = null
        viewModelScope.launch {
            preferencesRepository.setCategorySortMode(sortMode)
        }
    }

    fun onOpenCreateEditor() {
        editorFlow.value = CategoryEditorState()
    }

    fun onOpenRenameEditor(category: Category) {
        editorFlow.value = CategoryEditorState(
            editingCategoryId = category.id,
            name = category.name,
        )
    }

    fun onDismissEditor() {
        editorFlow.value = null
    }

    fun onEditorNameChange(name: String) {
        editorFlow.update { it?.copy(name = name, nameError = null) }
    }

    fun onSaveEditor() {
        val editor = editorFlow.value ?: return
        val sanitized = NameNormalizer.sanitizeDisplayName(editor.name)
        if (sanitized.isEmpty()) {
            editorFlow.update { it?.copy(nameError = "Category name cannot be empty.") }
            return
        }

        viewModelScope.launch {
            editorFlow.update { it?.copy(isSaving = true, nameError = null) }
            try {
                val normalized = NameNormalizer.normalizeForUniqueness(sanitized)
                if (categoryRepository.isNameTaken(normalized, excludeCategoryId = editor.editingCategoryId)) {
                    editorFlow.update {
                        it?.copy(
                            isSaving = false,
                            nameError = "A category with this name already exists.",
                        )
                    }
                    return@launch
                }

                if (editor.editingCategoryId == null) {
                    categoryRepository.create(sanitized)
                    userMessageFlow.value = "Category \"$sanitized\" created."
                } else {
                    categoryRepository.rename(editor.editingCategoryId, sanitized)
                    userMessageFlow.value = "Category renamed to \"$sanitized\"."
                }
                editorFlow.value = null
            } catch (e: Exception) {
                editorFlow.update {
                    it?.copy(
                        isSaving = false,
                        nameError = e.message ?: "Failed to save category.",
                    )
                }
            }
        }
    }

    fun onMoveCategory(fromIndex: Int, toIndex: Int) {
        val currentItems = uiState.value.items
        if (fromIndex == toIndex) return
        if (fromIndex !in currentItems.indices || toIndex !in currentItems.indices) return

        val reorderedIds = currentItems.map { it.category.id }.toMutableList().apply {
            val moved = removeAt(fromIndex)
            add(toIndex, moved)
        }
        // Apply optimistic order synchronously so touch drag-and-drop never bounces back
        // before Room's async write emits the updated order.
        optimisticOrderFlow.value = reorderedIds

        viewModelScope.launch {
            try {
                if (uiState.value.sortMode != CategorySortMode.CUSTOM) {
                    preferencesRepository.setCategorySortMode(CategorySortMode.CUSTOM)
                }
                categoryRepository.updateCustomOrder(reorderedIds)
            } catch (e: Exception) {
                optimisticOrderFlow.value = null
                errorMessageFlow.value = e.message ?: "Failed to update category order."
            }
        }
    }

    fun onRequestDeleteCategory(category: Category) {
        pendingDeleteFlow.value = category
    }

    fun onDismissDeleteCategory() {
        pendingDeleteFlow.value = null
    }

    fun onConfirmDeleteCategory() {
        val target = pendingDeleteFlow.value ?: return
        viewModelScope.launch {
            try {
                categoryRepository.delete(target.id)
                pendingDeleteFlow.value = null
                userMessageFlow.value = "Category \"${target.name}\" deleted."
            } catch (e: Exception) {
                pendingDeleteFlow.value = null
                errorMessageFlow.value = e.message ?: "Failed to delete category."
            }
        }
    }

    fun onConsumeMessages() {
        errorMessageFlow.value = null
        userMessageFlow.value = null
    }

    private data class CategoryOverlayState(
        val editor: CategoryEditorState?,
        val pendingDelete: Category?,
        val errorMessage: String?,
        val userMessage: String?,
    )
}
