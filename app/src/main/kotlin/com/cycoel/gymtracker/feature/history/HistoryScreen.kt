package com.cycoel.gymtracker.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.components.ConfirmDeleteDialog
import com.cycoel.gymtracker.core.ui.components.EmptyStateCard
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.domain.history.HistoryFilterOption
import com.cycoel.gymtracker.domain.history.HistorySortOrder
import com.cycoel.gymtracker.domain.history.PendingUndoDeletion
import com.cycoel.gymtracker.domain.model.ListViewMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Workout History screen matching Figma `3 · History, Calendar & Analytics.png` Screen 1 (PRD §5.9).
 *
 * Features:
 * - Card View (default) & List View toggle persisted via DataStore.
 * - Plan name + cross-session Exercise search.
 * - Combinable Date Range, Plan, and Exercise filters + 4 Sort modes.
 * - Delete confirmation + 5-second Undo bar.
 * - Calendar shortcut in TopAppBar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onOpenSessionDetail: (String) -> Unit = {},
    onEditSession: (String) -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val appLanguage = LocalAppLanguage.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = onOpenCalendar) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = tr("Buka Kalender", "Open Calendar"),
                        )
                    }
                    IconButton(onClick = viewModel::onOpenSortDialog) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = tr("Opsi urutan dan filter", "Sort and filter options"),
                        )
                    }
                    IconButton(onClick = viewModel::onToggleViewMode) {
                        Icon(
                            imageVector = if (uiState.viewMode == ListViewMode.CARD) {
                                Icons.AutoMirrored.Filled.ViewList
                            } else {
                                Icons.Default.GridView
                            },
                            contentDescription = if (uiState.viewMode == ListViewMode.CARD) {
                                tr("Ubah ke tampilan daftar", "Switch to List View")
                            } else {
                                tr("Ubah ke tampilan kartu", "Switch to Card View")
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Search Bar (Plan name + cross-session Exercise search)
                OutlinedTextField(
                    value = uiState.criteria.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    placeholder = { Text(tr("Cari plan atau exercise...", "Search plan or exercise...")) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (uiState.criteria.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = tr("Hapus pencarian", "Clear search"),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )

                // Combinable Filter & Sort Chips (Figma Screen 1: Date | Plan | Exercise | Newest First)
                val dateLabel = formatCompactDateRange(
                    uiState.criteria.startDate,
                    uiState.criteria.endDate,
                    appLanguage,
                ) ?: tr("Tanggal", "Date")

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "filter_date", contentType = "filter_chip") {
                        GymTrackerFilterChip(
                            selected = uiState.criteria.hasActiveDateFilter,
                            label = dateLabel,
                            onClick = viewModel::onOpenDateFilter,
                        )
                    }
                    item(key = "filter_plan", contentType = "filter_chip") {
                        GymTrackerFilterChip(
                            selected = uiState.criteria.selectedPlanKey != null,
                            label = uiState.selectedPlanLabel ?: "Plan",
                            onClick = viewModel::onOpenPlanFilter,
                        )
                    }
                    item(key = "filter_exercise", contentType = "filter_chip") {
                        GymTrackerFilterChip(
                            selected = uiState.criteria.selectedExerciseKey != null,
                            label = uiState.selectedExerciseLabel ?: "Exercise",
                            onClick = viewModel::onOpenExerciseFilter,
                        )
                    }
                    item(key = "sort_chip", contentType = "filter_chip") {
                        val sortLabel = when (uiState.criteria.sortOrder) {
                            HistorySortOrder.NEWEST_FIRST -> tr("Terbaru", "Newest First")
                            HistorySortOrder.OLDEST_FIRST -> tr("Terlama", "Oldest First")
                            HistorySortOrder.DURATION -> tr("Durasi Terlama", "Longest Duration")
                            HistorySortOrder.TOTAL_VOLUME -> tr("Volume Tertinggi", "Highest Volume")
                        }
                        GymTrackerFilterChip(
                            selected = true,
                            label = sortLabel,
                            onClick = viewModel::onOpenSortDialog,
                        )
                    }
                    if (uiState.criteria.hasActiveFilters) {
                        item(key = "clear_filters", contentType = "clear_action") {
                            TextButton(onClick = viewModel::onClearAllFilters) {
                                Text(tr("Reset", "Clear"))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.totalSavedSessionCount == 0 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 24.dp),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            EmptyStateCard(
                                icon = Icons.Default.History,
                                title = tr("Belum ada histori latihan", "No workout history yet"),
                                description = tr(
                                    "Selesaikan dan simpan sesi latihan dari tab Workout untuk melihatnya di sini.",
                                    "Complete and save a workout session from the Workout tab to see it recorded here.",
                                ),
                            )
                        }
                    }

                    uiState.sessions.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 24.dp),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            EmptyStateCard(
                                icon = Icons.Default.SearchOff,
                                title = tr("Tidak ada latihan yang cocok", "No matching workouts"),
                                description = tr(
                                    "Coba ubah kata kunci pencarian atau filter yang aktif.",
                                    "Try adjusting your search query or active filters.",
                                ),
                                actionLabel = tr("Reset Filter", "Clear Filters"),
                                onAction = viewModel::onClearAllFilters,
                            )
                        }
                    }

                    else -> {
                        val bottomInsetPadding = if (uiState.pendingUndo != null) 80.dp else 16.dp
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = bottomInsetPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy(
                                if (uiState.viewMode == ListViewMode.CARD) 10.dp else 6.dp,
                            ),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(
                                items = uiState.sessions,
                                key = { it.sessionId },
                                contentType = { uiState.viewMode },
                            ) { item ->
                                if (uiState.viewMode == ListViewMode.CARD) {
                                    HistorySessionCard(
                                        item = item,
                                        onClick = { onOpenSessionDetail(item.sessionId) },
                                        onEdit = { onEditSession(item.sessionId) },
                                        onDelete = { viewModel.onRequestDelete(item) },
                                    )
                                } else {
                                    HistorySessionListRow(
                                        item = item,
                                        onClick = { onOpenSessionDetail(item.sessionId) },
                                        onEdit = { onEditSession(item.sessionId) },
                                        onDelete = { viewModel.onRequestDelete(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5-second Undo Banner matching Figma Screen 1 (`Workout deleted | Undo (5s)`)
            val undo = uiState.pendingUndo
            AnimatedVisibility(
                visible = undo != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                if (undo != null) {
                    UndoDeleteBanner(
                        undo = undo,
                        onUndo = viewModel::onUndoDelete,
                    )
                }
            }
        }
    }

    // Delete Confirmation Dialog (PRD §5.9)
    val deleteTarget = uiState.deleteConfirmTarget
    if (deleteTarget != null) {
        ConfirmDeleteDialog(
            title = tr("Hapus latihan?", "Delete workout?"),
            message = tr(
                "Hapus \"${deleteTarget.planName}\" (${deleteTarget.formattedDate})? Master plan, exercise, dan category tidak ikut terhapus. Statistik dan Personal Records akan dihitung ulang.",
                "Delete \"${deleteTarget.planName}\" (${deleteTarget.formattedDate})? Master plans, exercises, and categories will not be deleted. Statistics and Personal Records will recalculate.",
            ),
            confirmLabel = tr("Hapus", "Delete"),
            onConfirm = viewModel::onConfirmDelete,
            onDismiss = viewModel::onDismissDialogs,
        )
    }

    if (uiState.showDateFilterDialog) {
        DateRangeFilterDialog(
            currentStart = uiState.criteria.startDate,
            currentEnd = uiState.criteria.endDate,
            onApply = viewModel::onApplyDateRange,
            onDismiss = viewModel::onDismissDialogs,
        )
    }

    if (uiState.showPlanFilterDialog) {
        SingleOptionFilterDialog(
            title = tr("Filter berdasarkan Plan", "Filter by Plan"),
            allLabel = tr("Semua Plan", "All Plans"),
            options = uiState.availablePlans,
            selectedKey = uiState.criteria.selectedPlanKey,
            searchable = false,
            onSelect = viewModel::onSelectPlanFilter,
            onDismiss = viewModel::onDismissDialogs,
        )
    }

    if (uiState.showExerciseFilterDialog) {
        SingleOptionFilterDialog(
            title = tr("Filter berdasarkan Exercise", "Filter by Exercise"),
            allLabel = tr("Semua Exercise", "All Exercises"),
            options = uiState.availableExercises,
            selectedKey = uiState.criteria.selectedExerciseKey,
            searchable = true,
            onSelect = viewModel::onSelectExerciseFilter,
            onDismiss = viewModel::onDismissDialogs,
        )
    }

    if (uiState.showSortDialog) {
        HistorySortDialog(
            selected = uiState.criteria.sortOrder,
            onSelect = viewModel::onSelectSortOrder,
            onDismiss = viewModel::onDismissDialogs,
        )
    }
}

@Composable
fun UndoDeleteBanner(
    undo: PendingUndoDeletion,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = tr("Latihan dihapus", "Workout deleted"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onUndo) {
                Text(
                    text = tr("Urungkan (${undo.remainingSeconds}d)", "Undo (${undo.remainingSeconds}s)"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.inversePrimary,
                )
            }
        }
    }
}

@Composable
private fun HistorySessionCard(
    item: HistorySessionItemUi,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium, // 16dp
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.planName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.formattedDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (item.prCount > 0) {
                    CompactChip(
                        text = "${item.prCount} PR",
                        containerColor = extendedColors.prContainer,
                        contentColor = extendedColors.prGold,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = tr("Opsi lainnya untuk ${item.planName}", "More actions for ${item.planName}"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(tr("Edit Latihan", "Edit Workout")) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Hapus", "Delete"), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.formattedDuration,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${item.exerciseCount} ex",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = item.formattedVolume,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun HistorySessionListRow(
    item: HistorySessionItemUi,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small, // 8dp compact list row
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.planName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${item.formattedDate} · ${item.formattedDuration} · ${item.formattedVolume}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item.prCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                CompactChip(
                    text = "${item.prCount} PR",
                    containerColor = extendedColors.prContainer,
                    contentColor = extendedColors.prGold,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = tr("Opsi lainnya untuk ${item.planName}", "More actions for ${item.planName}"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(tr("Edit Latihan", "Edit Workout")) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Hapus", "Delete"), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeFilterDialog(
    currentStart: LocalDate?,
    currentEnd: LocalDate?,
    onApply: (LocalDate?, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialStartMs = currentStart?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val initialEndMs = currentEnd?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartMs,
        initialSelectedEndDateMillis = initialEndMs,
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = {
                    val start = pickerState.selectedStartDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    val end = pickerState.selectedEndDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    } ?: start
                    onApply(start, end)
                },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(tr("Terapkan", "Apply"))
            }
        },
        dismissButton = {
            Row {
                if (currentStart != null || currentEnd != null) {
                    TextButton(onClick = { onApply(null, null) }) {
                        Text(tr("Reset", "Clear"))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(tr("Batal", "Cancel"))
                }
            }
        },
    ) {
        DateRangePicker(
            state = pickerState,
            title = {
                Text(
                    text = tr("Pilih tanggal atau rentang", "Select date or range"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            modifier = Modifier.height(460.dp),
        )
    }
}

@Composable
private fun SingleOptionFilterDialog(
    title: String,
    allLabel: String,
    options: List<HistoryFilterOption>,
    selectedKey: String?,
    searchable: Boolean,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filteredOptions = remember(options, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) options else options.filter { it.label.lowercase().contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (searchable) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(tr("Cari exercise di seluruh sesi...", "Search exercises across sessions...")) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    item(key = "all_option", contentType = "filter_option") {
                        FilterOptionRow(
                            label = allLabel,
                            selected = selectedKey == null,
                            onClick = { onSelect(null) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                    if (filteredOptions.isEmpty()) {
                        item(key = "empty_options", contentType = "empty_options") {
                            Text(
                                text = tr("Tidak ada item yang cocok di histori.", "No matching items in history."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    } else {
                        items(
                            items = filteredOptions,
                            key = { it.key },
                            contentType = { "filter_option" },
                        ) { option ->
                            FilterOptionRow(
                                label = option.label,
                                selected = option.key == selectedKey,
                                onClick = { onSelect(option.key) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
            ) {
                Text(tr("Tutup", "Close"))
            }
        },
    )
}

@Composable
private fun FilterOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = tr("Dipilih", "Selected"),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun HistorySortDialog(
    selected: HistorySortOrder,
    onSelect: (HistorySortOrder) -> Unit,
    onDismiss: () -> Unit,
) {
    val appLanguage = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = tr("Urutkan History", "Sort History"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                HistorySortOrder.entries.forEach { order ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(order) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = order == selected,
                            onClick = { onSelect(order) },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = order.displayLabel(appLanguage),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
            ) {
                Text(tr("Tutup", "Close"))
            }
        },
    )
}
