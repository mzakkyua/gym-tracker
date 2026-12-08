package com.cycoel.gymtracker.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.feature.exercises.ExerciseEditorState

fun ExerciseType.displayLabel(): String = when (this) {
    ExerciseType.WEIGHTED -> "Weighted"
    ExerciseType.BODYWEIGHT -> "Bodyweight"
    ExerciseType.DURATION -> "Duration"
}

@Composable
fun ExerciseType.localizedLabel(): String = when (this) {
    ExerciseType.WEIGHTED -> tr("Beban", "Weighted")
    ExerciseType.BODYWEIGHT -> "Bodyweight"
    ExerciseType.DURATION -> tr("Durasi", "Duration")
}

/**
 * FilterChip styled to match the Figma design references & TOKENS.md:
 * - Unselected: surface fill (#FFFFFF / #1A1D23) with 1dp outline border.
 * - Selected: primaryContainer fill (#E3EAFF / #233266) with 1dp primary border and primary text.
 */
@Composable
fun GymTrackerFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = MaterialTheme.shapes.small, // 8dp from TOKENS.md
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
            borderWidth = 1.dp,
            selectedBorderWidth = 1.dp,
        ),
    )
}

fun ExerciseType.icon(): ImageVector = when (this) {
    ExerciseType.WEIGHTED -> Icons.Default.FitnessCenter
    ExerciseType.BODYWEIGHT -> Icons.Default.AccessibilityNew
    ExerciseType.DURATION -> Icons.Default.Timer
}

@Composable
fun ExerciseTypeIconBadge(
    type: ExerciseType,
    modifier: Modifier = Modifier,
    sizeDp: Int = 40,
) {
    val extendedColors = LocalGymTrackerColors.current
    val (containerColor, tintColor) = when (type) {
        ExerciseType.WEIGHTED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        ExerciseType.BODYWEIGHT -> extendedColors.successContainer to extendedColors.success
        ExerciseType.DURATION -> extendedColors.prContainer to extendedColors.prGold
    }
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = type.icon(),
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier.size((sizeDp * 0.5f).dp),
        )
    }
}

object ExerciseNameModifiers {
    val QUICK_TAGS: List<String> = listOf(
        "Upper",
        "Middle",
        "Lower",
        "Incline",
        "Decline",
        "Flat",
        "Dumbbell",
        "Barbell",
        "Cable",
        "Machine",
        "Unilateral",
    )

    private val MUTUALLY_EXCLUSIVE_GROUPS: List<Set<String>> = listOf(
        setOf("Upper", "Middle", "Lower"),
        setOf("Incline", "Decline", "Flat"),
        setOf("Dumbbell", "Barbell", "Cable", "Machine"),
    )

    private val PAREN_SUFFIX_REGEX = Regex("""\s*\(([^()]+)\)\s*$""")

    fun activeTagsIn(name: String): Set<String> {
        val trimmed = name.trim()
        val match = PAREN_SUFFIX_REGEX.find(trimmed) ?: return emptySet()
        val parts = match.groupValues[1].split(",").map { it.trim() }
        return QUICK_TAGS.filter { tag ->
            parts.any { it.equals(tag, ignoreCase = true) }
        }.toSet()
    }

    /**
     * Toggles a quick variation modifier inside a trailing `(...)` group on the exercise name.
     * Replaces conflicting tags from the same group (e.g. Upper <-> Middle) so users can create
     * variations like `Pec Dec Fly (Middle)` / `Pec Dec Fly (Upper)` with one tap.
     */
    fun toggleTag(currentName: String, tag: String): String {
        val trimmed = currentName.trim()
        if (trimmed.isEmpty()) return "($tag)"

        val match = PAREN_SUFFIX_REGEX.find(trimmed)
        if (match == null) {
            return "$trimmed ($tag)"
        }

        val base = trimmed.substring(0, match.range.first).trimEnd()
        val existingParts = match.groupValues[1]
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()

        val alreadyIndex = existingParts.indexOfFirst { it.equals(tag, ignoreCase = true) }
        if (alreadyIndex >= 0) {
            existingParts.removeAt(alreadyIndex)
        } else {
            val group = MUTUALLY_EXCLUSIVE_GROUPS.firstOrNull { g ->
                g.any { it.equals(tag, ignoreCase = true) }
            }
            if (group != null) {
                existingParts.removeAll { part -> group.any { it.equals(part, ignoreCase = true) } }
            }
            existingParts.add(tag)
        }

        return when {
            existingParts.isEmpty() -> base
            base.isEmpty() -> "(${existingParts.joinToString(", ")})"
            else -> "$base (${existingParts.joinToString(", ")})"
        }
    }
}

@Composable
fun ExerciseTypeChip(
    type: ExerciseType,
    modifier: Modifier = Modifier,
) {
    // Matches docs/design/1 · Dashboard & Master Data.png (Screen 5):
    // All ExerciseType badges use primaryContainer fill + primary text.
    CompactChip(
        text = type.localizedLabel(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

@Composable
fun CategoryBadgeChip(
    name: String,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalGymTrackerColors.current
    CompactChip(
        text = name,
        containerColor = extendedColors.surfaceAlt,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
fun ArchivedBadgeChip(modifier: Modifier = Modifier) {
    val extendedColors = LocalGymTrackerColors.current
    CompactChip(
        text = tr("Arsip", "Archived"),
        containerColor = extendedColors.surfaceAlt,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
fun DeletedBadgeChip(modifier: Modifier = Modifier) {
    CompactChip(
        text = tr("Dihapus", "Deleted"),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.error,
        modifier = modifier,
    )
}

@Composable
fun CompactChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small, // 8dp from TOKENS.md
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium, // 16dp
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    shape = MaterialTheme.shapes.large, // 24dp
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = tr("Hapus Permanen", "Delete Permanently"),
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Batal", "Cancel"))
            }
        },
    )
}

@Composable
fun CategoryNameDialog(
    title: String,
    name: String,
    errorText: String?,
    isSaving: Boolean,
    confirmLabel: String,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = {
            val lang = LocalAppLanguage.current
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    label = { Text(tr("Nama Category", "Category Name")) },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(AppLocaleManager.localizeDomainError(it, lang)) } },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSaving,
                shape = MaterialTheme.shapes.large,
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text(tr("Batal", "Cancel"))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditorDialog(
    state: ExerciseEditorState,
    availableCategories: List<Category>,
    onNameChange: (String) -> Unit,
    onTypeChange: (ExerciseType) -> Unit,
    onToggleCategory: (String) -> Unit,
    onOpenInlineCategory: () -> Unit,
    onDismissInlineCategory: () -> Unit,
    onInlineCategoryNameChange: (String) -> Unit,
    onConfirmInlineCategory: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!state.isSaving) onDismiss() },
        title = {
            Text(
                text = if (state.isEditMode) {
                    tr("Edit Exercise", "Edit Exercise")
                } else {
                    tr("Buat Exercise", "Create Exercise")
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            val lang = LocalAppLanguage.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(tr("Nama Exercise", "Exercise Name")) },
                    singleLine = true,
                    isError = state.nameError != null,
                    supportingText = state.nameError?.let { { Text(AppLocaleManager.localizeDomainError(it, lang)) } },
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("Variasi cepat (opsional)", "Quick modifiers (optional)"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val activeModifiers = remember(state.name) {
                        ExerciseNameModifiers.activeTagsIn(state.name)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ExerciseNameModifiers.QUICK_TAGS.forEach { tag ->
                            GymTrackerFilterChip(
                                selected = tag in activeModifiers,
                                onClick = {
                                    onNameChange(ExerciseNameModifiers.toggleTag(state.name, tag))
                                },
                                enabled = !state.isSaving,
                                label = tag,
                            )
                        }
                    }
                }

                Text(
                    text = tr("Tipe Exercise", "Exercise Type"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ExerciseType.entries.forEach { type ->
                        GymTrackerFilterChip(
                            selected = state.type == type,
                            onClick = { onTypeChange(type) },
                            enabled = !state.isSaving,
                            label = type.localizedLabel(),
                        )
                    }
                }

                if (state.showTypeChangeNotice) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = tr(
                                "Perubahan tipe hanya berlaku untuk latihan berikutnya. Sesi histori tetap mempertahankan format aslinya.",
                                "Changing type applies to future workouts only. Historical sessions keep their recorded format.",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("Category (opsional)", "Categories (optional)"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = onOpenInlineCategory,
                        enabled = !state.isSaving,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("Buat Category", "Create Category"))
                    }
                }

                if (availableCategories.isEmpty()) {
                    Text(
                        text = tr(
                            "Belum ada category. Anda dapat membuat di atas atau membiarkannya tanpa category.",
                            "No categories yet. You can create one above or leave uncategorized.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        availableCategories.forEach { category ->
                            val checked = category.id in state.selectedCategoryIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !state.isSaving) {
                                        onToggleCategory(category.id)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { onToggleCategory(category.id) },
                                    enabled = !state.isSaving,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = !state.isSaving,
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    if (state.isEditMode) {
                        tr("Simpan Perubahan", "Save Changes")
                    } else {
                        tr("Buat", "Create")
                    },
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.isSaving,
            ) {
                Text(tr("Batal", "Cancel"))
            }
        },
    )

    if (state.inlineCategoryDialogOpen) {
        CategoryNameDialog(
            title = tr("Buat Category", "Create Category"),
            name = state.inlineCategoryName,
            errorText = state.inlineCategoryError,
            isSaving = state.isCreatingInlineCategory,
            confirmLabel = tr("Buat", "Create"),
            onNameChange = onInlineCategoryNameChange,
            onConfirm = onConfirmInlineCategory,
            onDismiss = onDismissInlineCategory,
        )
    }
}

/**
 * Lightweight drag-and-drop state controller for vertical reordering inside a LazyColumn.
 */
class VerticalDragReorderState(
    private val lazyListState: LazyListState,
    private val headerItemCount: Int,
    private val getItemCount: () -> Int,
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit,
) {
    var draggingIndex by mutableStateOf<Int?>(null)
        private set

    var draggingOffsetY by mutableFloatStateOf(0f)
        private set

    fun onDragStart(itemIndex: Int) {
        draggingIndex = itemIndex
        draggingOffsetY = 0f
    }

    fun onDragDelta(deltaY: Float) {
        val currentIdx = draggingIndex ?: return
        val itemCount = getItemCount()
        if (itemCount <= 1) return

        draggingOffsetY += deltaY

        val layoutIndex = currentIdx + headerItemCount
        val currentInfo = lazyListState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == layoutIndex } ?: return

        val draggedCenter = currentInfo.offset + (currentInfo.size / 2f) + draggingOffsetY

        if (draggingOffsetY > 0f && currentIdx < itemCount - 1) {
            val nextInfo = lazyListState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == layoutIndex + 1 }
            if (nextInfo != null && draggedCenter > nextInfo.offset + (nextInfo.size / 2f)) {
                onMove(currentIdx, currentIdx + 1)
                draggingIndex = currentIdx + 1
                draggingOffsetY -= nextInfo.size
            }
        } else if (draggingOffsetY < 0f && currentIdx > 0) {
            val prevInfo = lazyListState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == layoutIndex - 1 }
            if (prevInfo != null && draggedCenter < prevInfo.offset + (prevInfo.size / 2f)) {
                onMove(currentIdx, currentIdx - 1)
                draggingIndex = currentIdx - 1
                draggingOffsetY += prevInfo.size
            }
        }
    }

    fun onDragEnd() {
        draggingIndex = null
        draggingOffsetY = 0f
    }
}

@Composable
fun rememberVerticalDragReorderState(
    lazyListState: LazyListState,
    itemCount: Int,
    headerItemCount: Int = 0,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
): VerticalDragReorderState {
    val latestCount by rememberUpdatedState(itemCount)
    val latestOnMove by rememberUpdatedState(onMove)
    val haptic = LocalHapticFeedback.current
    return remember(lazyListState, headerItemCount, haptic) {
        VerticalDragReorderState(
            lazyListState = lazyListState,
            headerItemCount = headerItemCount,
            getItemCount = { latestCount },
            onMove = { from, to ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                latestOnMove(from, to)
            },
        )
    }
}

@Composable
fun DragReorderControls(
    index: Int,
    totalCount: Int,
    itemLabel: String,
    reorderState: VerticalDragReorderState,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestIndex by rememberUpdatedState(index)
    val latestTotal by rememberUpdatedState(totalCount)
    val latestOnMove by rememberUpdatedState(onMove)
    val haptic = LocalHapticFeedback.current

    val dragDesc = tr("Geser untuk mengurutkan $itemLabel", "Drag to reorder $itemLabel")
    val moveUpDesc = tr("Pindahkan $itemLabel ke atas", "Move $itemLabel up")
    val moveDownDesc = tr("Pindahkan $itemLabel ke bawah", "Move $itemLabel down")

    Box(
        modifier = modifier
            .size(44.dp)
            .semantics {
                contentDescription = dragDesc
                val actions = mutableListOf<CustomAccessibilityAction>()
                if (latestIndex > 0) {
                    actions += CustomAccessibilityAction(moveUpDesc) {
                        latestOnMove(latestIndex, latestIndex - 1)
                        true
                    }
                }
                if (latestIndex < latestTotal - 1) {
                    actions += CustomAccessibilityAction(moveDownDesc) {
                        latestOnMove(latestIndex, latestIndex + 1)
                        true
                    }
                }
                if (actions.isNotEmpty()) {
                    customActions = actions
                }
            }
            .pointerInput(reorderState, haptic) {
                detectDragGestures(
                    onDragStart = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        reorderState.onDragStart(latestIndex)
                    },
                    onDragEnd = { reorderState.onDragEnd() },
                    onDragCancel = { reorderState.onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        reorderState.onDragDelta(dragAmount.y)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.DragHandle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
