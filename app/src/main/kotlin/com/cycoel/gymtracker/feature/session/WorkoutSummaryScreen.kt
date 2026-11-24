package com.cycoel.gymtracker.feature.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.pr.NewPersonalRecord
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Workout Summary screen matching Figma `2 · Workout Session.png` Screens 4 & 5 (PRD §5.4, §5.8).
 * Supports pre-save review (with Back to Edit + explicit Save confirmation / incomplete-set warning)
 * and stays on Summary post-save with Go to Dashboard and View Workout History actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSummaryScreen(
    onBackToEdit: () -> Unit,
    onGoToDashboard: () -> Unit,
    onViewHistory: () -> Unit,
    onNavigateAfterDiscard: () -> Unit,
    viewModel: WorkoutSummaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val extendedColors = LocalGymTrackerColors.current

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                WorkoutSummaryEvent.NavigateAfterDiscard -> onNavigateAfterDiscard()
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.onConsumeError()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = tr("Ringkasan Latihan", "Workout Summary"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = if (uiState.isSaved) onGoToDashboard else onBackToEdit,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (uiState.isSaved) {
                                tr("Ke Dashboard", "Go to Dashboard")
                            } else {
                                tr("Kembali Edit", "Back to Edit")
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            if (uiState.hasDraftOrSaved) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (uiState.isSaved) {
                                OutlinedButton(
                                    onClick = onGoToDashboard,
                                    shape = MaterialTheme.shapes.large,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Text(tr("Ke Dashboard", "Go to Dashboard"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    onClick = onViewHistory,
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(48.dp),
                                ) {
                                    Text(tr("Lihat History", "View Workout History"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onBackToEdit,
                                    enabled = !uiState.isSaving,
                                    shape = MaterialTheme.shapes.large,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Text(tr("Kembali Edit", "Back to Edit"), fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = viewModel::onRequestSave,
                                    enabled = !uiState.isSaving,
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .height(48.dp),
                                ) {
                                    Text(
                                        text = if (uiState.isSaving) "Saving..." else "Save Workout",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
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
            !uiState.hasDraftOrSaved -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No workout summary available",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onGoToDashboard, shape = MaterialTheme.shapes.large) {
                            Text("Go to Dashboard")
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (uiState.isSaved) {
                        item(key = "saved_confirmation_banner") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = extendedColors.successContainer),
                                border = BorderStroke(1.dp, extendedColors.success),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = extendedColors.success,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Workout saved to History!",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = extendedColors.success,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "plan_header_card") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = uiState.planName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = formatSessionDateRange(
                                        startedAtEpochMs = uiState.startedAtEpochMs,
                                        endedAtEpochMs = uiState.endedAtEpochMs,
                                        timezoneId = uiState.timezoneId,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item(key = "overview_stats_grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SummaryStatCard(
                                    label = "Duration",
                                    value = SetInputValidator.formatElapsedDuration(uiState.activeDurationSeconds),
                                    modifier = Modifier.weight(1f),
                                )
                                SummaryStatCard(
                                    label = "Total Sets",
                                    value = uiState.totalValidSets.toString(),
                                    modifier = Modifier.weight(1f),
                                )
                                SummaryStatCard(
                                    label = "Total Reps",
                                    value = uiState.totalReps.toString(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SummaryStatCard(
                                    label = "Volume",
                                    value = uiState.totalVolumeFormatted,
                                    modifier = Modifier.weight(1f),
                                )
                                SummaryStatCard(
                                    label = "Completed",
                                    value = uiState.completedExerciseCount.toString(),
                                    modifier = Modifier.weight(1f),
                                )
                                SummaryStatCard(
                                    label = "Skipped",
                                    value = uiState.skippedExerciseCount.toString(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    if (uiState.newRecords.isNotEmpty()) {
                        item(key = "pr_card") {
                            NewPersonalRecordsCard(
                                records = uiState.newRecords,
                                unit = uiState.weightUnit,
                            )
                        }
                    }

                    if (uiState.note.isNotBlank()) {
                        item(key = "note_preview") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        text = "Workout Note",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = uiState.note,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }

                    items(uiState.exerciseDetails, key = { it.id }) { detail ->
                        ExpandableSummaryExerciseCard(
                            detail = detail,
                            onToggle = { viewModel.onToggleExerciseExpanded(detail.id) },
                        )
                    }
                }
            }
        }
    }

    // Figma Screen 5: Incomplete sets warning dialog
    if (uiState.showIncompleteSetsDialog) {
        val count = uiState.ignoredRowCount
        val plural = if (count == 1) "set" else "sets"
        AlertDialog(
            onDismissRequest = viewModel::onDismissDialogs,
            title = {
                Text(
                    text = "Incomplete sets found",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "$count empty or incomplete $plural will be ignored. Valid uncompleted sets are automatically completed when saved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmSave,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        viewModel.onDismissDialogs()
                        onBackToEdit()
                    },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Back to Edit")
                }
            },
        )
    }

    // Explicit Save Confirmation (PRD §5.4) when all rows are valid
    if (uiState.showConfirmSaveDialog) {
        val autoNote = if (uiState.autoCompletedValidCount > 0) {
            " ${uiState.autoCompletedValidCount} valid uncompleted set(s) will be marked completed automatically."
        } else {
            ""
        }
        AlertDialog(
            onDismissRequest = viewModel::onDismissDialogs,
            title = {
                Text(
                    text = "Save workout?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Save this workout to your permanent History and update Personal Records.$autoNote",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmSave,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        viewModel.onDismissDialogs()
                        onBackToEdit()
                    },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Back to Edit")
                }
            },
        )
    }

    // Reject saving session with 0 valid sets (PRD §5.4)
    if (uiState.showNoValidSetsDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDialogs,
            title = {
                Text(
                    text = "No valid sets recorded",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "A workout must have at least one valid set before it can be saved. Return to edit your sets or discard this draft.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.onDismissDialogs()
                        onBackToEdit()
                    },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Back to Edit")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onRequestDiscard) {
                    Text("Discard Workout", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }

    if (uiState.showDiscardDialog) {
        DiscardWorkoutDialog(
            onKeepWorkout = viewModel::onDismissDialogs,
            onDiscardPermanently = viewModel::onConfirmDiscard,
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NewPersonalRecordsCard(
    records: List<NewPersonalRecord>,
    unit: WeightUnit,
) {
    val extendedColors = LocalGymTrackerColors.current
    val groupedLines = records.groupBy { it.exerciseName }.map { (exName, list) ->
        val items = list.joinToString(" · ") { "${it.label()} ${it.formatValue(unit)}" }
        "$exName · $items"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = extendedColors.prContainer),
        border = BorderStroke(1.dp, extendedColors.prGold),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = extendedColors.prGold,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (records.size == 1) {
                        "1 new Personal Record"
                    } else {
                        "${records.size} new Personal Records"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            groupedLines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpandableSummaryExerciseCard(
    detail: SummaryExerciseDetailUi,
    onToggle: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    val isCompleted = detail.status == SessionExerciseStatus.COMPLETED

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = detail.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                CompactChip(
                    text = if (isCompleted) "Completed" else "Skipped",
                    containerColor = if (isCompleted) extendedColors.successContainer else extendedColors.surfaceAlt,
                    contentColor = if (isCompleted) extendedColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (detail.isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (detail.isExpanded) "Collapse ${detail.name}" else "Expand ${detail.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (detail.isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                if (detail.setDescriptions.isEmpty()) {
                    Text(
                        text = "No valid sets recorded.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        detail.setDescriptions.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSessionDateRange(
    startedAtEpochMs: Long,
    endedAtEpochMs: Long,
    timezoneId: String,
): String {
    if (startedAtEpochMs <= 0L) return ""
    val zone = runCatching { ZoneId.of(timezoneId) }.getOrDefault(ZoneId.systemDefault())
    val startZdt = Instant.ofEpochMilli(startedAtEpochMs).atZone(zone)
    val endZdt = Instant.ofEpochMilli(endedAtEpochMs).atZone(zone)
    val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    return "${startZdt.format(dateFmt)} · ${startZdt.format(timeFmt)} – ${endZdt.format(timeFmt)}"
}
