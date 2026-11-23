package com.cycoel.gymtracker.feature.plans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.cycoel.gymtracker.core.ui.components.ArchivedBadgeChip
import com.cycoel.gymtracker.core.ui.components.CategoryBadgeChip
import com.cycoel.gymtracker.core.ui.components.ConfirmDeleteDialog
import com.cycoel.gymtracker.core.ui.components.DeletedBadgeChip
import com.cycoel.gymtracker.core.ui.components.EmptyStateCard
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.WorkoutPlan

@Composable
fun PlansTabContent(
    uiState: PlansUiState,
    onCreatePlan: () -> Unit,
    onEditPlan: (String) -> Unit,
    onArchivePlan: (WorkoutPlan) -> Unit,
    onRestorePlan: (WorkoutPlan) -> Unit,
    onRequestDeletePlan: (WorkoutPlan) -> Unit,
    onDismissDeletePlan: () -> Unit,
    onConfirmDeletePlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        uiState.isLoading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        uiState.isEmpty -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            ) {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ListAlt,
                    title = "No workout plans yet",
                    description = "Build your first workout plan from your personal exercise list. Plans define the exercises and order for your gym sessions.",
                    actionLabel = "Create Plan",
                    onAction = onCreatePlan,
                )
            }
        }
        else -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.activePlans, key = { it.id }) { plan ->
                    WorkoutPlanCard(
                        plan = plan,
                        onEdit = { onEditPlan(plan.id) },
                        onArchive = { onArchivePlan(plan) },
                        onRestore = { onRestorePlan(plan) },
                        onDelete = { onRequestDeletePlan(plan) },
                    )
                }

                if (uiState.archivedPlans.isNotEmpty()) {
                    item(key = "archived_header") {
                        Text(
                            text = "Archived Plans (${uiState.archivedPlans.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(uiState.archivedPlans, key = { it.id }) { plan ->
                        WorkoutPlanCard(
                            plan = plan,
                            onEdit = { onEditPlan(plan.id) },
                            onArchive = { onArchivePlan(plan) },
                            onRestore = { onRestorePlan(plan) },
                            onDelete = { onRequestDeletePlan(plan) },
                        )
                    }
                }
            }
        }
    }

    val pendingDelete = uiState.pendingDeletePlan
    if (pendingDelete != null) {
        ConfirmDeleteDialog(
            title = "Delete \"${pendingDelete.name}\"?",
            message = "This permanently deletes the workout plan. All saved workout history from this plan will remain intact.",
            onConfirm = onConfirmDeletePlan,
            onDismiss = onDismissDeletePlan,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutPlanCard(
    plan: WorkoutPlan,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val isArchived = plan.lifecycle == EntityLifecycle.ARCHIVED
    var menuExpanded by remember { mutableStateOf(false) }

    val deletedCount = plan.exercises.count { it.exercise?.lifecycle == EntityLifecycle.DELETED }
    val previewLimit = 3
    val previewItems = plan.exercises.take(previewLimit)
    val overflowCount = (plan.exercises.size - previewLimit).coerceAtLeast(0)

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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = plan.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isArchived) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isArchived) {
                    ArchivedBadgeChip(modifier = Modifier.padding(end = 4.dp))
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More options for ${plan.name}",
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit Plan") },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        if (isArchived) {
                            DropdownMenuItem(
                                text = { Text("Restore Plan") },
                                onClick = {
                                    menuExpanded = false
                                    onRestore()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Archive Plan") },
                                onClick = {
                                    menuExpanded = false
                                    onArchive()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Delete Permanently",
                                    color = MaterialTheme.colorScheme.error,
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

            val exerciseCountText = if (plan.exercises.size == 1) {
                "1 exercise"
            } else {
                "${plan.exercises.size} exercises"
            }
            Text(
                text = exerciseCountText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(end = 8.dp),
            ) {
                previewItems.forEach { item ->
                    val label = item.exercise?.name ?: "Deleted Exercise"
                    CategoryBadgeChip(name = label)
                }
                if (overflowCount > 0) {
                    CategoryBadgeChip(name = "+$overflowCount")
                }
                if (deletedCount > 0) {
                    DeletedBadgeChip()
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isArchived) {
                OutlinedButton(
                    onClick = onRestore,
                    shape = MaterialTheme.shapes.large, // 24dp
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                ) {
                    Text("Restore Plan")
                }
            } else {
                OutlinedButton(
                    onClick = onEdit,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Edit Plan")
                }
            }
        }
    }
}
