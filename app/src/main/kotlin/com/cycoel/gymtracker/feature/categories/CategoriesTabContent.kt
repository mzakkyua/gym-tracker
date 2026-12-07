package com.cycoel.gymtracker.feature.categories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.CategoryNameDialog
import com.cycoel.gymtracker.core.ui.components.ConfirmDeleteDialog
import com.cycoel.gymtracker.core.ui.components.DragReorderControls
import com.cycoel.gymtracker.core.ui.components.EmptyStateCard
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.components.rememberVerticalDragReorderState
import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.CategorySortMode

/**
 * Category Management tab — List View only (PRD §5.2).
 * Supports Alphabetical sorting and Custom Ordering (functional drag-and-drop + step buttons).
 */
@Composable
fun CategoriesTabContent(
    uiState: CategoriesUiState,
    onSortModeChange: (CategorySortMode) -> Unit,
    onOpenCreateEditor: () -> Unit,
    onOpenRenameEditor: (Category) -> Unit,
    onDismissEditor: () -> Unit,
    onEditorNameChange: (String) -> Unit,
    onSaveEditor: () -> Unit,
    onMoveCategory: (fromIndex: Int, toIndex: Int) -> Unit,
    onRequestDeleteCategory: (Category) -> Unit,
    onDismissDeleteCategory: () -> Unit,
    onConfirmDeleteCategory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Sort selector row (PRD §5.2: Alphabetical or Custom Ordering)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GymTrackerFilterChip(
                selected = uiState.sortMode == CategorySortMode.ALPHABETICAL,
                onClick = { onSortModeChange(CategorySortMode.ALPHABETICAL) },
                label = "A–Z",
            )
            GymTrackerFilterChip(
                selected = uiState.sortMode == CategorySortMode.CUSTOM,
                onClick = { onSortModeChange(CategorySortMode.CUSTOM) },
                label = tr("Urutan Kustom", "Custom Order"),
            )
            if (uiState.sortMode == CategorySortMode.CUSTOM && uiState.items.size > 1) {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = tr("Geser untuk urutkan", "Drag to reorder"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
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
                        icon = Icons.Default.Category,
                        title = tr("Belum ada category", "No categories yet"),
                        description = tr(
                            "Buat category kustom (mis. Push, Legs, Core) untuk mengelompokkan dan memfilter exercise Anda.",
                            "Create custom categories (e.g. Push, Legs, Core) to organize and filter your exercises.",
                        ),
                        actionLabel = tr("Buat Category", "Create Category"),
                        onAction = onOpenCreateEditor,
                    )
                }
            }
            else -> {
                val listState = rememberLazyListState()
                val reorderState = rememberVerticalDragReorderState(
                    lazyListState = listState,
                    itemCount = uiState.items.size,
                    onMove = onMoveCategory,
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = uiState.items,
                        key = { _, item -> item.category.id },
                        contentType = { _, _ -> "category_row" },
                    ) { index, item ->
                        val isDragging = reorderState.draggingIndex == index
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) reorderState.draggingOffsetY else 0f
                                },
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                            elevation = CardDefaults.cardElevation(
                                defaultElevation = if (isDragging) 6.dp else 0.dp,
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isDragging) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (uiState.sortMode == CategorySortMode.CUSTOM) {
                                    DragReorderControls(
                                        index = index,
                                        totalCount = uiState.items.size,
                                        itemLabel = item.category.name,
                                        reorderState = reorderState,
                                        onMove = onMoveCategory,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.category.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = tr(
                                            "${item.exerciseCount} exercise",
                                            if (item.exerciseCount == 1) "1 exercise" else "${item.exerciseCount} exercises",
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                IconButton(
                                    onClick = { onOpenRenameEditor(item.category) },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = tr("Ubah nama ${item.category.name}", "Rename ${item.category.name}"),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }

                                IconButton(
                                    onClick = { onRequestDeleteCategory(item.category) },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = tr("Hapus ${item.category.name}", "Delete ${item.category.name}"),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val editor = uiState.editor
    if (editor != null) {
        CategoryNameDialog(
            title = if (editor.isEditMode) {
                tr("Ubah Nama Category", "Rename Category")
            } else {
                tr("Buat Category", "Create Category")
            },
            name = editor.name,
            errorText = editor.nameError,
            isSaving = editor.isSaving,
            confirmLabel = if (editor.isEditMode) {
                tr("Simpan", "Save")
            } else {
                tr("Buat", "Create")
            },
            onNameChange = onEditorNameChange,
            onConfirm = onSaveEditor,
            onDismiss = onDismissEditor,
        )
    }

    val pendingDelete = uiState.pendingDeleteCategory
    if (pendingDelete != null) {
        ConfirmDeleteDialog(
            title = tr("Hapus \"${pendingDelete.name}\"?", "Delete \"${pendingDelete.name}\"?"),
            message = tr(
                "Menghapus category ini akan melepaskannya dari seluruh exercise terkait. Exercise dan histori latihan Anda tidak ikut terhapus.",
                "Deleting this category removes it from all assigned exercises. Your exercises and workout history will not be deleted.",
            ),
            confirmLabel = tr("Hapus Category", "Delete Category"),
            onConfirm = onConfirmDeleteCategory,
            onDismiss = onDismissDeleteCategory,
        )
    }
}
