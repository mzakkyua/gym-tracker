package com.cycoel.gymtracker.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.R
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors

/**
 * Rest Timer Settings screen matching PRD §5.6, §5.17 and Figma
 * `4 · Settings, Data Management & Onboarding.png` Screen 3.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestTimerSettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = uiState.preferences
    val extendedColors = LocalGymTrackerColors.current
    val context = LocalContext.current

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onRefreshPermissions()
    }

    // Refresh OS permission badges immediately when returning from Android System Settings
    LifecycleResumeEffect(Unit) {
        viewModel.onRefreshPermissions()
        onPauseOrDispose { }
    }

    val isCustomDuration = prefs.defaultRestDurationSeconds !in SettingsViewModel.PRESET_SECONDS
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
                        text = stringResource(R.string.settings_rest_timer_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card 1: Default Duration presets + Custom (Figma Screen 3)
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.rest_default_duration_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SettingsViewModel.PRESET_SECONDS.forEach { preset ->
                            GymTrackerFilterChip(
                                selected = prefs.defaultRestDurationSeconds == preset,
                                label = formatRestDurationShort(preset),
                                onClick = { viewModel.onSelectDefaultRestDuration(preset) },
                            )
                        }
                        GymTrackerFilterChip(
                            selected = isCustomDuration,
                            label = if (isCustomDuration) {
                                "${stringResource(R.string.rest_custom_chip)} (${formatRestDurationShort(prefs.defaultRestDurationSeconds)})"
                            } else {
                                stringResource(R.string.rest_custom_chip)
                            },
                            onClick = viewModel::onOpenCustomRestDialog,
                        )
                    }
                    if (uiState.hasRunningRestTimer) {
                        Text(
                            text = stringResource(R.string.rest_running_timer_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Card 2: Independent Audio, Visual, Vibration toggles (Figma Screen 3)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.rest_when_finished_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    RestAlertToggleRow(
                        label = stringResource(R.string.rest_toggle_audio),
                        checked = prefs.restTimerAudioEnabled,
                        onCheckedChange = viewModel::onToggleRestAudio,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    RestAlertToggleRow(
                        label = stringResource(R.string.rest_toggle_visual),
                        checked = prefs.restTimerVisualEnabled,
                        onCheckedChange = viewModel::onToggleRestVisual,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    RestAlertToggleRow(
                        label = stringResource(R.string.rest_toggle_vibration),
                        checked = prefs.restTimerVibrationEnabled,
                        onCheckedChange = viewModel::onToggleRestVibration,
                    )
                }
            }

            // Card 3: System Permissions (Figma Screen 3)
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.rest_permissions_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    PermissionStatusRow(
                        label = stringResource(R.string.rest_perm_notifications_title),
                        statusText = when {
                            !uiState.isApi33OrHigher -> stringResource(R.string.rest_perm_not_required)
                            uiState.hasNotificationPermission -> stringResource(R.string.rest_perm_granted)
                            else -> stringResource(R.string.rest_perm_denied)
                        },
                        isPositive = !uiState.isApi33OrHigher || uiState.hasNotificationPermission,
                    )

                    PermissionStatusRow(
                        label = stringResource(R.string.rest_perm_exact_alarm_title),
                        statusText = when {
                            !uiState.isApi31OrHigher -> stringResource(R.string.rest_perm_not_required)
                            uiState.canScheduleExactAlarms -> stringResource(R.string.rest_perm_granted)
                            else -> stringResource(R.string.rest_perm_denied)
                        },
                        isPositive = !uiState.isApi31OrHigher || uiState.canScheduleExactAlarms,
                    )

                    Text(
                        text = stringResource(R.string.rest_perm_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = {
                            when {
                                uiState.isApi33OrHigher && !uiState.hasNotificationPermission -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                uiState.isApi31OrHigher && !uiState.canScheduleExactAlarms -> {
                                    openExactAlarmSettings(context)
                                }
                                else -> {
                                    openAppNotificationSettings(context)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            text = when {
                                uiState.isApi33OrHigher && !uiState.hasNotificationPermission ->
                                    stringResource(R.string.rest_perm_request_notif_cta)
                                uiState.isApi31OrHigher && !uiState.canScheduleExactAlarms ->
                                    stringResource(R.string.rest_perm_open_exact_alarm_cta)
                                else ->
                                    stringResource(R.string.rest_perm_manage_cta)
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.rest_force_stop_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (uiState.showCustomRestDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissCustomRestDialog,
            title = {
                Text(
                    text = stringResource(R.string.rest_custom_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = uiState.customMinutesInput,
                            onValueChange = viewModel::onCustomMinutesChange,
                            label = { Text(stringResource(R.string.rest_custom_minutes_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = uiState.customSecondsInput,
                            onValueChange = viewModel::onCustomSecondsChange,
                            label = { Text(stringResource(R.string.rest_custom_seconds_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (uiState.customDurationError != null) {
                        Text(
                            text = stringResource(R.string.rest_custom_error_range),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmCustomRestDuration,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissCustomRestDialog) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun RestAlertToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    statusText: String,
    isPositive: Boolean,
) {
    val extendedColors = LocalGymTrackerColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        CompactChip(
            text = statusText,
            containerColor = if (isPositive) extendedColors.successContainer else extendedColors.prContainer,
            contentColor = if (isPositive) extendedColors.success else extendedColors.prGold,
        )
    }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openAppNotificationSettings(context) }
    } else {
        openAppNotificationSettings(context)
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }
}
