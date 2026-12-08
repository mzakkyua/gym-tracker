package com.cycoel.gymtracker.feature.exercises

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.ArchivedBadgeChip
import com.cycoel.gymtracker.core.ui.components.CategoryBadgeChip
import com.cycoel.gymtracker.core.ui.components.ConfirmDeleteDialog
import com.cycoel.gymtracker.core.ui.components.EmptyStateCard
import com.cycoel.gymtracker.core.ui.components.ExerciseEditorDialog
import com.cycoel.gymtracker.core.ui.components.ExerciseTypeChip
import com.cycoel.gymtracker.core.ui.components.ExerciseTypeIconBadge
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.components.localizedLabel
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.ListViewMode

@Composable
fun ExercisesTabContent(
    uiState: ExercisesUiState,
    onQueryChange: (String) -> Unit,
    onToggleTypeFilter: (ExerciseType) -> Unit,
    onToggleCategoryFilter: (String) -> Unit,
    onToggleIncludeArchived: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenCreateEditor: () -> Unit,
    onOpenEditEditor: (Exercise) -> Unit,
    onDismissEditor: () -> Unit,
    onEditorNameChange: (String) -> Unit,
    onEditorTypeChange: (ExerciseType) -> Unit,
    onEditorToggleCategory: (String) -> Unit,
    onOpenInlineCategoryDialog: () -> Unit,
    onDismissInlineCategoryDialog: () -> Unit,
    onInlineCategoryNameChange: (String) -> Unit,
    onConfirmInlineCategory: () -> Unit,
    onSaveEditor: () -> Unit,
    onArchiveExercise: (Exercise) -> Unit,
    onRestoreExercise: (Exercise) -> Unit,
    onRequestDeleteExercise: (Exercise) -> Unit,
    onDismissDeleteExercise: () -> Unit,
    onConfirmDeleteExercise: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Search input — white/surface pill matching Figma Screen 5
        OutlinedTextField(
            value = uiState.filter.query,
            onValueChange = onQueryChange,
            placeholder = { Text(tr("Cari nama exercise...", "Search exercise name...")) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.filter.query.isNotEmpty()) {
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        // Type + Category + Archived filter chips (OR within group, AND across groups — PRD §5.1)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val allSelected = !uiState.filter.hasActiveFilters
            GymTrackerFilterChip(
                selected = allSelected,
                onClick = onClearFilters,
                label = tr("Semua", "All"),
            )
            ExerciseType.entries.forEach { type ->
                GymTrackerFilterChip(
                    selected = type in uiState.filter.selectedTypes,
                    onClick = { onToggleTypeFilter(type) },
                    label = type.localizedLabel(),
                )
            }
            uiState.categories.forEach { category ->
                GymTrackerFilterChip(
                    selected = category.id in uiState.filter.selectedCategoryIds,
                    onClick = { onToggleCategoryFilter(category.id) },
                    label = category.name,
                )
            }
            GymTrackerFilterChip(
                selected = uiState.filter.includeArchived,
                onClick = onToggleIncludeArchived,
                label = tr("Arsip", "Archived"),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            uiState.totalExerciseCount == 0 -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                ) {
                    EmptyStateCard(
                        icon = Icons.Default.FitnessCenter,
                        title = tr("Belum ada exercise", "No exercises yet"),
                        description = tr(
                            "Buat daftar exercise pribadi Anda. Gym Tracker tidak memakai library bawaan agar setiap exercise sesuai latihan Anda.",
                            "Create your personal exercise list. Gym Tracker does not include a built-in library so every exercise fits your training.",
                        ),
                        actionLabel = tr("Buat Exercise", "Create Exercise"),
                        onAction = onOpenCreateEditor,
                    )
                }
            }
            uiState.items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                ) {
                    EmptyStateCard(
                        icon = Icons.Default.Search,
                        title = tr("Tidak ada exercise yang cocok", "No matching exercises"),
                        description = tr(
                            "Coba ubah kata kunci pencarian atau filter yang dipilih.",
                            "Try adjusting your search or selected filters.",
                        ),
                        actionLabel = tr("Reset Filter", "Clear Filters"),
                        onAction = onClearFilters,
                    )
                }
            }
            uiState.viewMode == ListViewMode.LIST -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.items, key = { it.exercise.id }, contentType = { "exercise_list" }) { item ->
                        ExerciseItemCard(
                            item = item,
                            compact = false,
                            onEdit = { onOpenEditEditor(item.exercise) },
                            onArchive = { onArchiveExercise(item.exercise) },
                            onRestore = { onRestoreExercise(item.exercise) },
                            onDelete = { onRequestDeleteExercise(item.exercise) },
                        )
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.items, key = { it.exercise.id }, contentType = { "exercise_grid" }) { item ->
                        ExerciseItemCard(
                            item = item,
                            compact = true,
                            onEdit = { onOpenEditEditor(item.exercise) },
                            onArchive = { onArchiveExercise(item.exercise) },
                            onRestore = { onRestoreExercise(item.exercise) },
                            onDelete = { onRequestDeleteExercise(item.exercise) },
                        )
                    }
                }
            }
        }
    }

    val editorState = uiState.editor
    if (editorState != null) {
        ExerciseEditorDialog(
            state = editorState,
            availableCategories = uiState.categories,
            onNameChange = onEditorNameChange,
            onTypeChange = onEditorTypeChange,
            onToggleCategory = onEditorToggleCategory,
            onOpenInlineCategory = onOpenInlineCategoryDialog,
            onDismissInlineCategory = onDismissInlineCategoryDialog,
            onInlineCategoryNameChange = onInlineCategoryNameChange,
            onConfirmInlineCategory = onConfirmInlineCategory,
            onSave = onSaveEditor,
            onDismiss = onDismissEditor,
        )
    }

    val pendingDelete = uiState.pendingDeleteExercise
    if (pendingDelete != null) {
        ConfirmDeleteDialog(
            title = tr("Hapus \"${pendingDelete.name}\"?", "Delete \"${pendingDelete.name}\"?"),
            message = tr(
                "Ini menghapus exercise dari daftar aktif. Jika masih digunakan pada plan atau histori latihan, referensi historis tetap dipertahankan agar data Anda tetap utuh.",
                "This removes the exercise from active management. If it is still referenced by existing plans or workout history, a historical reference is preserved so your data stays intact.",
            ),
            onConfirm = onConfirmDeleteExercise,
            onDismiss = onDismissDeleteExercise,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseItemCard(
    item: ExerciseListItemUi,
    compact: Boolean,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val exercise = item.exercise
    val isArchived = exercise.lifecycle == EntityLifecycle.ARCHIVED
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
        shape = MaterialTheme.shapes.medium, // 16dp
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        if (compact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ExerciseTypeIconBadge(type = exercise.type, sizeDp = 34)
                    ExerciseOverflowMenuButton(
                        exerciseName = exercise.name,
                        isArchived = isArchived,
                        menuExpanded = menuExpanded,
                        onExpand = { menuExpanded = true },
                        onDismiss = { menuExpanded = false },
                        onEdit = onEdit,
                        onArchive = onArchive,
                        onRestore = onRestore,
                        onDelete = onDelete,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isArchived) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    ExerciseTypeChip(type = exercise.type)
                    if (isArchived) {
                        ArchivedBadgeChip()
                    }
                    item.categories.forEach { category ->
                        CategoryBadgeChip(name = category.name)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExerciseTypeIconBadge(type = exercise.type, sizeDp = 40)
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isArchived) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isArchived) {
                            ArchivedBadgeChip()
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ExerciseTypeChip(type = exercise.type)
                        item.categories.forEach { category ->
                            CategoryBadgeChip(name = category.name)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                ExerciseOverflowMenuButton(
                    exerciseName = exercise.name,
                    isArchived = isArchived,
                    menuExpanded = menuExpanded,
                    onExpand = { menuExpanded = true },
                    onDismiss = { menuExpanded = false },
                    onEdit = onEdit,
                    onArchive = onArchive,
                    onRestore = onRestore,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun ExerciseOverflowMenuButton(
    exerciseName: String,
    isArchived: Boolean,
    menuExpanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Box {
        IconButton(
            onClick = onExpand,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = tr("Opsi lainnya untuk $exerciseName", "More options for $exerciseName"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = onDismiss,
        ) {
            DropdownMenuItem(
                text = { Text(tr("Edit", "Edit")) },
                onClick = {
                    onDismiss()
                    onEdit()
                },
            )
            if (isArchived) {
                DropdownMenuItem(
                    text = { Text(tr("Pulihkan", "Restore")) },
                    onClick = {
                        onDismiss()
                        onRestore()
                    },
                )
            } else {
                DropdownMenuItem(
                    text = { Text(tr("Arsipkan", "Archive")) },
                    onClick = {
                        onDismiss()
                        onArchive()
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        text = tr("Hapus Permanen", "Delete Permanently"),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    onDismiss()
                    onDelete()
                },
            )
        }
    }
}
