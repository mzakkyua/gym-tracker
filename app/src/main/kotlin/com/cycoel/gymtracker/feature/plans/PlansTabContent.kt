package com.cycoel.gymtracker.feature.plans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cycoel.gymtracker.core.i18n.LocalAppLocale
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.ArchivedBadgeChip
import com.cycoel.gymtracker.core.ui.components.ConfirmDeleteDialog
import com.cycoel.gymtracker.core.ui.components.DeletedBadgeChip
import com.cycoel.gymtracker.core.ui.components.EmptyStateCard
import com.cycoel.gymtracker.core.ui.components.localizedLabel
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.core.ui.theme.tabularNumerals
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun PlansTabContent(
    uiState: PlansUiState,
    activeDraftPlanName: String?,
    onCreatePlan: () -> Unit,
    onEditPlan: (String) -> Unit,
    onStartPlan: (String) -> Unit,
    onResumeWorkout: () -> Unit,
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
                    title = tr("Belum ada workout plan", "No workout plans yet"),
                    description = tr(
                        "Buat workout plan pertama dari daftar exercise pribadi Anda. Plan menentukan susunan exercise untuk sesi latihan.",
                        "Build your first workout plan from your personal exercise list. Plans define the exercises and order for your gym sessions.",
                    ),
                    actionLabel = tr("Buat Plan", "Create Plan"),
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
                if (activeDraftPlanName != null) {
                    item(key = "active_draft_resume_banner", contentType = "resume_banner") {
                        val extendedColors = LocalGymTrackerColors.current
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = extendedColors.prContainer),
                            border = BorderStroke(1.dp, extendedColors.prGold),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Pause,
                                    contentDescription = null,
                                    tint = extendedColors.prGold,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("Latihan dijeda", "Workout paused"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = activeDraftPlanName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Button(
                                    onClick = onResumeWorkout,
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(tr("Lanjutkan", "Resume"))
                                }
                            }
                        }
                    }
                }

                items(uiState.activePlans, key = { it.id }, contentType = { "active_plan" }) { plan ->
                    WorkoutPlanCard(
                        plan = plan,
                        lastUsedAtEpochMs = uiState.lastUsedAtByPlanId[plan.id],
                        onStart = { onStartPlan(plan.id) },
                        onEdit = { onEditPlan(plan.id) },
                        onArchive = { onArchivePlan(plan) },
                        onRestore = { onRestorePlan(plan) },
                        onDelete = { onRequestDeletePlan(plan) },
                    )
                }

                if (uiState.archivedPlans.isNotEmpty()) {
                    item(key = "archived_header", contentType = "archived_header") {
                        Text(
                            text = tr("Plan Arsip (${uiState.archivedPlans.size})", "Archived Plans (${uiState.archivedPlans.size})"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(uiState.archivedPlans, key = { it.id }, contentType = { "archived_plan" }) { plan ->
                        WorkoutPlanCard(
                            plan = plan,
                            lastUsedAtEpochMs = uiState.lastUsedAtByPlanId[plan.id],
                            onStart = { onStartPlan(plan.id) },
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
            title = tr("Hapus \"${pendingDelete.name}\"?", "Delete \"${pendingDelete.name}\"?"),
            message = tr(
                "Ini menghapus workout plan secara permanen. Seluruh histori latihan tersimpan dari plan ini tetap aman.",
                "This permanently deletes the workout plan. All saved workout history from this plan will remain intact.",
            ),
            onConfirm = onConfirmDeletePlan,
            onDismiss = onDismissDeletePlan,
        )
    }
}

@Composable
private fun WorkoutPlanCard(
    plan: WorkoutPlan,
    lastUsedAtEpochMs: Long?,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val isArchived = plan.lifecycle == EntityLifecycle.ARCHIVED
    val extendedColors = LocalGymTrackerColors.current
    val appLocale = LocalAppLocale.current
    var menuExpanded by remember { mutableStateOf(false) }

    val deletedCount = plan.exercises.count { it.exercise?.lifecycle == EntityLifecycle.DELETED }
    val previewLimit = 3
    val previewItems = plan.exercises.take(previewLimit)
    val overflowCount = (plan.exercises.size - previewLimit).coerceAtLeast(0)

    val lastUsedText = remember(lastUsedAtEpochMs, appLocale) {
        lastUsedAtEpochMs?.let { epochMs ->
            val fmt = DateTimeFormatter.ofPattern("d MMM", appLocale)
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(fmt)
        }
    }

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
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isArchived) extendedColors.surfaceAlt else MaterialTheme.colorScheme.primaryContainer,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ListAlt,
                        contentDescription = null,
                        tint = if (isArchived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = plan.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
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
                    val exerciseCountText = tr(
                        "${plan.exercises.size} exercise",
                        if (plan.exercises.size == 1) "1 exercise" else "${plan.exercises.size} exercises",
                    )
                    val subtitleText = if (lastUsedText != null) {
                        tr("$exerciseCountText · Terakhir $lastUsedText", "$exerciseCountText · Last $lastUsedText")
                    } else {
                        exerciseCountText
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium.tabularNumerals(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = tr("Opsi lainnya untuk ${plan.name}", "More options for ${plan.name}"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(tr("Edit Plan", "Edit Plan")) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        if (isArchived) {
                            DropdownMenuItem(
                                text = { Text(tr("Pulihkan Plan", "Restore Plan")) },
                                onClick = {
                                    menuExpanded = false
                                    onRestore()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(tr("Arsipkan Plan", "Archive Plan")) },
                                onClick = {
                                    menuExpanded = false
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
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            if (previewItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = extendedColors.surfaceAlt,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        previewItems.forEachIndexed { idx, item ->
                            val ex = item.exercise
                            val label = ex?.name ?: tr("Exercise Dihapus", "Deleted Exercise")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.tabularNumerals(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(18.dp),
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (ex == null || ex.lifecycle == EntityLifecycle.DELETED) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (ex != null) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = ex.type.localizedLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (overflowCount > 0 || deletedCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (overflowCount > 0) {
                                    Text(
                                        text = tr("+$overflowCount exercise lainnya", "+$overflowCount more exercises"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }
                                if (deletedCount > 0) {
                                    DeletedBadgeChip()
                                }
                            }
                        }
                    }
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
                        .height(44.dp),
                ) {
                    Text(tr("Pulihkan Plan", "Restore Plan"), fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onStart,
                    shape = MaterialTheme.shapes.large, // 24dp
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("Mulai Latihan", "Start Workout"),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
