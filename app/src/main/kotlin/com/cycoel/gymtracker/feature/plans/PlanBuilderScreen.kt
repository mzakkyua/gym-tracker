package com.cycoel.gymtracker.feature.plans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.ArchivedBadgeChip
import com.cycoel.gymtracker.core.ui.components.CategoryBadgeChip
import com.cycoel.gymtracker.core.ui.components.DeletedBadgeChip
import com.cycoel.gymtracker.core.ui.components.DragReorderControls
import com.cycoel.gymtracker.core.ui.components.ExerciseEditorDialog
import com.cycoel.gymtracker.core.ui.components.ExerciseTypeChip
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.components.localizedLabel
import com.cycoel.gymtracker.core.ui.components.rememberVerticalDragReorderState
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanBuilderScreen(
    onNavigateBack: () -> Unit,
    viewModel: PlanBuilderViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val appLanguage = LocalAppLanguage.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    LaunchedEffect(uiState.savedSuccessfully) {
        if (uiState.savedSuccessfully) {
            onNavigateBack()
        }
    }

    LaunchedEffect(uiState.errorMessage, appLanguage) {
        val error = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(error, appLanguage))
        viewModel.onConsumeError()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = if (uiState.isEditMode) {
                            tr("Edit Plan", "Edit Plan")
                        } else {
                            tr("Buat Plan", "Create Plan")
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Kembali", "Back"),
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = viewModel::onSavePlan,
                        enabled = !uiState.isSaving && !uiState.isLoading && !uiState.notFound,
                    ) {
                        Text(tr("Simpan", "Save"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = {
            if (!uiState.isLoading && !uiState.notFound) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shadowElevation = 4.dp,
                ) {
                    Button(
                        onClick = viewModel::onSavePlan,
                        enabled = !uiState.isSaving,
                        shape = MaterialTheme.shapes.large, // 24dp
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(50.dp),
                    ) {
                        Text(
                            text = if (uiState.isSaving) {
                                tr("Menyimpan...", "Saving...")
                            } else {
                                tr("Simpan Plan", "Save Plan")
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            uiState.notFound -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = tr("Workout plan tidak ditemukan.", "Workout plan not found."),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onNavigateBack, shape = MaterialTheme.shapes.large) {
                            Text(tr("Kembali", "Go Back"))
                        }
                    }
                }
            }
            else -> {
                val listState = rememberLazyListState()
                // Header items before exercise rows: Plan Name field (1) + Section Header (1) = 2
                val reorderState = rememberVerticalDragReorderState(
                    lazyListState = listState,
                    itemCount = uiState.selectedExercises.size,
                    headerItemCount = 2,
                    onMove = viewModel::onMoveExercise,
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(innerPadding)
                        .imePadding(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "plan_name_field", contentType = "plan_name_field") {
                        OutlinedTextField(
                            value = uiState.planName,
                            onValueChange = viewModel::onPlanNameChange,
                            label = { Text(tr("Nama Plan", "Plan Name")) },
                            placeholder = { Text(tr("mis. Push Day A", "e.g. Push Day A")) },
                            singleLine = true,
                            isError = uiState.nameError != null,
                            supportingText = uiState.nameError?.let {
                                { Text(AppLocaleManager.localizeDomainError(it, appLanguage)) }
                            },
                            enabled = !uiState.isSaving,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    item(key = "exercises_header", contentType = "exercises_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tr(
                                    "Daftar Exercise (${uiState.selectedExercises.size})",
                                    "Exercises (${uiState.selectedExercises.size})",
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (uiState.selectedExercises.size > 1) {
                                Text(
                                    text = tr("Geser untuk urutkan", "Drag to reorder"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        items = uiState.selectedExercises,
                        key = { _, item -> item.exerciseId },
                        contentType = { _, _ -> "plan_exercise_row" },
                    ) { index, item ->
                        val isDragging = reorderState.draggingIndex == index
                        PlanExerciseRow(
                            item = item,
                            index = index,
                            totalCount = uiState.selectedExercises.size,
                            isDragging = isDragging,
                            dragOffsetY = if (isDragging) reorderState.draggingOffsetY else 0f,
                            reorderState = reorderState,
                            onMove = viewModel::onMoveExercise,
                            onRemove = { viewModel.onRemoveExercise(item.exerciseId) },
                        )
                    }

                    item(key = "add_exercise_footer", contentType = "add_exercise_footer") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (uiState.exercisesError != null) {
                                Text(
                                    text = AppLocaleManager.localizeDomainError(uiState.exercisesError!!, appLanguage),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            OutlinedButton(
                                onClick = viewModel::onOpenPicker,
                                shape = MaterialTheme.shapes.large,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Tambah dari Daftar Exercise", "Add from Exercise List"))
                            }
                            Text(
                                text = tr(
                                    "Exercise yang sama tidak bisa muncul dua kali dalam satu plan. Plan membutuhkan minimal 1 exercise.",
                                    "The same exercise cannot appear twice in one plan. A plan requires at least 1 exercise.",
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isPickerOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::onDismissPicker,
            sheetState = sheetState,
        ) {
            ExercisePickerSheetContent(
                uiState = uiState,
                onQueryChange = viewModel::onPickerQueryChange,
                onToggleType = viewModel::onPickerToggleType,
                onToggleCategory = viewModel::onPickerToggleCategory,
                onClearFilters = viewModel::onPickerClearFilters,
                onToggleExercise = viewModel::onToggleExerciseSelection,
                onCreateNewExercise = viewModel::onOpenInlineExerciseEditor,
                onDone = viewModel::onDismissPicker,
            )
        }
    }

    val inlineExerciseEditor = uiState.inlineExerciseEditor
    if (inlineExerciseEditor != null) {
        ExerciseEditorDialog(
            state = inlineExerciseEditor,
            availableCategories = uiState.categories,
            onNameChange = viewModel::onInlineExerciseNameChange,
            onTypeChange = viewModel::onInlineExerciseTypeChange,
            onToggleCategory = viewModel::onInlineExerciseToggleCategory,
            onOpenInlineCategory = viewModel::onOpenInlineCategoryDialog,
            onDismissInlineCategory = viewModel::onDismissInlineCategoryDialog,
            onInlineCategoryNameChange = viewModel::onInlineCategoryNameChange,
            onConfirmInlineCategory = viewModel::onConfirmInlineCategory,
            onSave = viewModel::onSaveInlineExercise,
            onDismiss = viewModel::onDismissInlineExerciseEditor,
        )
    }
}

@Composable
private fun PlanExerciseRow(
    item: PlanBuilderExerciseItem,
    index: Int,
    totalCount: Int,
    isDragging: Boolean,
    dragOffsetY: Float,
    reorderState: com.cycoel.gymtracker.core.ui.components.VerticalDragReorderState,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemove: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    val containerColor = when {
        item.isDeletedTombstone -> extendedColors.surfaceAlt
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isDragging -> MaterialTheme.colorScheme.primary
        item.isDeletedTombstone -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer { translationY = dragOffsetY },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 6.dp else 0.dp),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DragReorderControls(
                index = index,
                totalCount = totalCount,
                itemLabel = item.name,
                reorderState = reorderState,
                onMove = onMove,
            )

            Spacer(modifier = Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (item.isDeletedTombstone) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (item.isDeletedTombstone) {
                        tr("Dihapus · tidak dapat diedit", "Deleted · cannot be edited")
                    } else {
                        item.type.localizedLabel()
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.isDeletedTombstone) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            if (item.isDeletedTombstone) {
                DeletedBadgeChip(modifier = Modifier.padding(end = 4.dp))
            } else if (item.isArchived) {
                ArchivedBadgeChip(modifier = Modifier.padding(end = 4.dp))
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = tr("Hapus ${item.name} dari plan", "Remove ${item.name} from plan"),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExercisePickerSheetContent(
    uiState: PlanBuilderUiState,
    onQueryChange: (String) -> Unit,
    onToggleType: (ExerciseType) -> Unit,
    onToggleCategory: (String) -> Unit,
    onClearFilters: () -> Unit,
    onToggleExercise: (Exercise) -> Unit,
    onCreateNewExercise: () -> Unit,
    onDone: () -> Unit,
) {
    val selectedIds = uiState.selectedExerciseIds

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 360.dp, max = 600.dp)
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tr("Pilih Exercise", "Select Exercises"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = onDone) {
                Text(tr("Selesai (${selectedIds.size})", "Done (${selectedIds.size})"))
            }
        }

        OutlinedTextField(
            value = uiState.pickerFilter.query,
            onValueChange = onQueryChange,
            placeholder = { Text(tr("Cari exercise aktif...", "Search active exercises...")) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.pickerFilter.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = tr("Hapus pencarian", "Clear search"))
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GymTrackerFilterChip(
                selected = !uiState.pickerFilter.hasActiveFilters,
                onClick = onClearFilters,
                label = tr("Semua", "All"),
            )
            ExerciseType.entries.forEach { type ->
                GymTrackerFilterChip(
                    selected = type in uiState.pickerFilter.selectedTypes,
                    onClick = { onToggleType(type) },
                    label = type.localizedLabel(),
                )
            }
            uiState.categories.forEach { category ->
                GymTrackerFilterChip(
                    selected = category.id in uiState.pickerFilter.selectedCategoryIds,
                    onClick = { onToggleCategory(category.id) },
                    label = category.name,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // PRD §5.3: Create new exercise directly from Plan Builder and auto-select it.
        OutlinedButton(
            onClick = onCreateNewExercise,
            shape = MaterialTheme.shapes.large,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(tr("Buat Exercise Baru", "Create New Exercise"))
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (uiState.availableActiveExercises.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (uiState.totalActiveExerciseCount == 0) {
                        tr(
                            "Belum ada exercise aktif. Buat satu di atas untuk langsung menambahkannya ke plan ini.",
                            "No active exercises yet. Create one above to add it directly to this plan.",
                        )
                    } else {
                        tr(
                            "Tidak ada exercise aktif yang cocok dengan filter Anda.",
                            "No active exercises match your filter.",
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(
                    items = uiState.availableActiveExercises,
                    key = { it.exercise.id },
                    contentType = { "picker_exercise_row" },
                ) { item ->
                    val isSelected = item.exercise.id in selectedIds
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleExercise(item.exercise) },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onToggleExercise(item.exercise) },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.exercise.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    ExerciseTypeChip(type = item.exercise.type)
                                    item.categories.forEach { category ->
                                        CategoryBadgeChip(name = category.name)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
