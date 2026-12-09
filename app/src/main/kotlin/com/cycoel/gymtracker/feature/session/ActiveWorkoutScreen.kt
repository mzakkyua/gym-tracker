package com.cycoel.gymtracker.feature.session

import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.tr

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.ui.components.ExerciseTypeChip
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.core.ui.theme.tabularNumerals
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.workout.DurationParseResult
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(
    onNavigateToSummary: () -> Unit,
    onNavigateAfterDiscard: () -> Unit,
    viewModel: ActiveWorkoutViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appLanguage = LocalAppLanguage.current
    var pendingFocusSetId by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onRefreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                ActiveWorkoutEvent.NavigateToSummary -> onNavigateToSummary()
                ActiveWorkoutEvent.NavigateAfterDiscard -> onNavigateAfterDiscard()
                ActiveWorkoutEvent.RequestNotificationPermission -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                is ActiveWorkoutEvent.FocusSet -> {
                    pendingFocusSetId = event.setId
                }
            }
        }
    }

    LaunchedEffect(uiState.userMessage, uiState.errorMessage, uiState.canUndoDeleteSet, appLanguage) {
        val message = uiState.errorMessage ?: uiState.userMessage ?: return@LaunchedEffect
        val actionLabel = if (uiState.errorMessage == null && uiState.canUndoDeleteSet) {
            AppLocaleManager.pick(appLanguage, "Urungkan", "Undo")
        } else {
            null
        }
        val result = snackbarHostState.showSnackbar(
            message = AppLocaleManager.localizeDomainError(message, appLanguage),
            actionLabel = actionLabel,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && uiState.canUndoDeleteSet) {
            viewModel.onUndoDeleteSet()
        } else if (actionLabel != null) {
            viewModel.onClearUndoDeleteSet()
        }
        viewModel.onConsumeMessages()
    }

    // PRD §4.1: Active workout locks navigation; back press asks to pause before leaving.
    BackHandler(enabled = uiState.isActive) {
        viewModel.onRequestPauseToLeave()
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (uiState.hasDraft) {
                TopAppBar(
                    scrollBehavior = scrollBehavior,
                    title = {
                        Text(
                            text = uiState.planName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (uiState.isActive) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.padding(end = 4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = SetInputValidator.formatElapsedDuration(uiState.activeDurationSeconds),
                                        style = MaterialTheme.typography.labelLarge.tabularNumerals(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            IconButton(onClick = viewModel::onPauseWorkout) {
                                Icon(
                                    imageVector = Icons.Default.Pause,
                                    contentDescription = tr("Jeda Latihan", "Pause Workout"),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            TextButton(onClick = viewModel::onRequestFinish) {
                                Text(
                                    text = tr("Selesai", "Finish"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            IconButton(onClick = viewModel::onRequestDiscard) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = tr("Buang Latihan", "Discard Workout"),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            }
        },
        bottomBar = {
            if (uiState.isActive) {
                RestTimerPinnedBar(
                    timer = uiState.restTimer,
                    onOpenSheet = viewModel::onOpenRestTimerSheet,
                    onStart = { viewModel.onStartRestTimerManual() },
                    onPause = viewModel::onPauseRestTimer,
                    onResume = viewModel::onResumeRestTimer,
                    onSkip = viewModel::onSkipRestTimer,
                    onReset = viewModel::onResetRestTimer,
                )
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
            !uiState.hasDraft -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = tr("Tidak ada latihan aktif", "No active workout"),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onNavigateAfterDiscard,
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Text(tr("Kembali ke Plan", "Back to Plans"))
                        }
                    }
                }
            }
            uiState.isPaused -> {
                PausedWorkoutContent(
                    uiState = uiState,
                    onResumeWorkout = viewModel::onResumeWorkout,
                    onRequestDiscard = viewModel::onRequestDiscard,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(innerPadding),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!uiState.restTimer.isExactAlarmAvailable) {
                        item(key = "exact_alarm_banner", contentType = "exact_alarm_banner") {
                            ExactAlarmPermissionBanner(
                                onOpenSettings = { openExactAlarmSettings(context) },
                            )
                        }
                    }

                    items(
                        items = uiState.exercises,
                        key = { it.id },
                        contentType = { "active_exercise_card" },
                    ) { exercise ->
                        ActiveExerciseCard(
                            exercise = exercise,
                            weightUnit = uiState.weightUnit,
                            pendingFocusSetId = pendingFocusSetId,
                            onFocusConsumed = { consumedId ->
                                if (pendingFocusSetId == consumedId) {
                                    pendingFocusSetId = null
                                }
                            },
                            onAddSet = { viewModel.onAddSet(exercise.id) },
                            onWeightChange = { setId, raw ->
                                viewModel.onWeightInputChange(exercise.id, setId, raw)
                            },
                            onRepsChange = { setId, raw ->
                                viewModel.onRepsInputChange(exercise.id, setId, raw)
                            },
                            onDurationChange = { setId, raw ->
                                viewModel.onDurationInputChange(exercise.id, setId, raw)
                            },
                            onBodyweightModeChange = { setId, mode ->
                                viewModel.onBodyweightModeChange(exercise.id, setId, mode)
                            },
                            onToggleComplete = { setId ->
                                viewModel.onToggleCompleteSet(exercise.id, setId)
                            },
                            onDeleteSet = { setId ->
                                viewModel.onDeleteSet(exercise.id, setId)
                            },
                        )
                    }

                    item(key = "workout_note_card", contentType = "workout_note_card") {
                        WorkoutNoteCard(
                            note = uiState.note,
                            onNoteChange = viewModel::onNoteChange,
                        )
                    }

                    item(key = "discard_footer", contentType = "discard_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(onClick = viewModel::onRequestDiscard) {
                                Text(
                                    text = tr("Buang Latihan", "Discard Workout"),
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.isRestTimerSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::onDismissRestTimerSheet,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            RestTimerSheetContent(
                timer = uiState.restTimer,
                onSelectPreset = viewModel::onSelectRestPreset,
                onOpenCustomDialog = viewModel::onOpenCustomTimerDialog,
                onStart = { viewModel.onStartRestTimerManual() },
                onPause = viewModel::onPauseRestTimer,
                onResume = viewModel::onResumeRestTimer,
                onSkip = viewModel::onSkipRestTimer,
                onReset = viewModel::onResetRestTimer,
                onApplyDefault = { viewModel.onApplyDefaultRestDuration(uiState.restTimer.configuredDurationSeconds) },
                onToggleSound = viewModel::onToggleRestTimerSound,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
            )
        }
    }

    if (uiState.isCustomTimerDialogOpen) {
        CustomRestDurationDialog(
            initialSeconds = uiState.restTimer.configuredDurationSeconds,
            onConfirm = viewModel::onSelectRestPreset,
            onDismiss = viewModel::onDismissCustomTimerDialog,
        )
    }

    if (uiState.pendingTimerRestartSeconds != null) {
        AlertDialog(
            onDismissRequest = viewModel::onContinueCurrentRestTimer,
            title = {
                Text(
                    text = tr("Rest timer sedang berjalan", "Rest timer already running"),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = tr(
                        "Apakah Anda ingin memulai ulang rest timer atau melanjutkan hitungan mundur saat ini?",
                        "Do you want to restart the rest timer or continue the current countdown?",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmRestartRestTimer,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Mulai Ulang", "Restart Timer"))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = viewModel::onContinueCurrentRestTimer,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Lanjutkan Timer", "Continue Current Timer"))
                }
            },
        )
    }

    if (uiState.isDiscardDialogOpen) {
        DiscardWorkoutDialog(
            onKeepWorkout = viewModel::onDismissDiscard,
            onDiscardPermanently = viewModel::onConfirmDiscard,
        )
    }

    if (uiState.isPauseToLeaveDialogOpen) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissPauseToLeave,
            title = {
                Text(
                    text = tr("Latihan sedang berlangsung", "Workout in progress"),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = tr(
                        "Jeda latihan untuk membuka navigasi. Durasi Aktif dan Rest Timer akan ikut dijeda hingga Anda melanjutkannya.",
                        "Pause your workout to unlock navigation. Active Duration and the Rest Timer will pause until you resume.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onPauseWorkout,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Jeda Latihan", "Pause Workout"))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissPauseToLeave) {
                    Text(tr("Tetap di Latihan", "Stay in Workout"))
                }
            },
        )
    }
}

@Composable
private fun ActiveExerciseCard(
    exercise: ActiveExerciseUi,
    weightUnit: WeightUnit,
    pendingFocusSetId: String?,
    onFocusConsumed: (String) -> Unit,
    onAddSet: () -> Unit,
    onWeightChange: (setId: String, raw: String) -> Unit,
    onRepsChange: (setId: String, raw: String) -> Unit,
    onDurationChange: (setId: String, raw: String) -> Unit,
    onBodyweightModeChange: (setId: String, mode: BodyweightMode) -> Unit,
    onToggleComplete: (setId: String) -> Unit,
    onDeleteSet: (setId: String) -> Unit,
) {
    val unitHeader = SetInputValidator.unitLabel(weightUnit).uppercase()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium, // 16dp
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
                    text = exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                ExerciseTypeChip(type = exercise.type)
            }

            if (exercise.previousPerformanceText != null) {
                val localizedPrev = if (exercise.previousPerformanceText.startsWith("Previous:")) {
                    tr("Sebelumnya:", "Previous:") + exercise.previousPerformanceText.removePrefix("Previous:")
                } else {
                    exercise.previousPerformanceText
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = localizedPrev,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (exercise.sets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                if (exercise.type != ExerciseType.BODYWEIGHT) {
                    SetHeaderRow(type = exercise.type, unitHeader = unitHeader)
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    exercise.sets.forEach { set ->
                        ActiveSetRow(
                            exerciseName = exercise.name,
                            type = exercise.type,
                            set = set,
                            unitHeader = unitHeader,
                            shouldRequestFocus = pendingFocusSetId == set.id,
                            onFocusConsumed = { onFocusConsumed(set.id) },
                            onWeightChange = { onWeightChange(set.id, it) },
                            onRepsChange = { onRepsChange(set.id, it) },
                            onDurationChange = { onDurationChange(set.id, it) },
                            onBodyweightModeChange = { onBodyweightModeChange(set.id, it) },
                            onToggleComplete = { onToggleComplete(set.id) },
                            onDeleteSet = { onDeleteSet(set.id) },
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = tr(
                        "Belum ada set. Tambah set atau biarkan kosong untuk melewati exercise ini.",
                        "No sets yet. Add a set or leave empty to skip this exercise.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onAddSet,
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
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = tr("Tambah Set", "Add Set"),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SetHeaderRow(
    type: ExerciseType,
    unitHeader: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "#",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(20.dp),
        )
        when (type) {
            ExerciseType.WEIGHTED -> {
                Text(
                    text = unitHeader,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "REPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
            ExerciseType.BODYWEIGHT -> {
                Text(
                    text = "MODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.25f),
                )
                Text(
                    text = tr("BEBAN / REPS", "LOAD / REPS"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.35f),
                )
            }
            ExerciseType.DURATION -> {
                Text(
                    text = "MM:SS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.1f),
                )
                Text(
                    text = tr("+ $unitHeader (OPS)", "+ $unitHeader (OPT)"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(0.9f),
                )
            }
        }
        Spacer(modifier = Modifier.width(82.dp))
    }
}

@Composable
private fun ActiveSetRow(
    exerciseName: String,
    type: ExerciseType,
    set: ActiveSetUi,
    unitHeader: String,
    shouldRequestFocus: Boolean,
    onFocusConsumed: () -> Unit,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onDurationChange: (String) -> Unit,
    onBodyweightModeChange: (BodyweightMode) -> Unit,
    onToggleComplete: () -> Unit,
    onDeleteSet: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    val appLanguage = LocalAppLanguage.current
    val haptic = LocalHapticFeedback.current
    val setNumber = set.position + 1
    val rowHighlightColor by animateColorAsState(
        targetValue = if (set.isCompleted) {
            extendedColors.successContainer.copy(alpha = 0.28f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(200),
        label = "set_row_bg",
    )

    val completeBg by animateColorAsState(
        targetValue = if (set.isCompleted) {
            extendedColors.successContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(180),
        label = "complete_bg",
    )
    val completeBorder by animateColorAsState(
        targetValue = if (set.isCompleted) {
            extendedColors.success
        } else {
            MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(180),
        label = "complete_border",
    )
    val completeTint by animateColorAsState(
        targetValue = if (set.isCompleted) {
            extendedColors.success
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "complete_tint",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (set.isCompleted) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "complete_scale",
    )
    val completeDesc = if (set.isCompleted) {
        tr("Set $setNumber selesai untuk $exerciseName", "Completed set $setNumber for $exerciseName")
    } else {
        tr("Tandai set $setNumber selesai untuk $exerciseName", "Complete set $setNumber for $exerciseName")
    }

    val actionButtons: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = checkScale
                    scaleY = checkScale
                }
                .clip(CircleShape)
                .background(completeBg)
                .border(
                    width = if (set.isCompleted) 1.5.dp else 1.dp,
                    color = completeBorder,
                    shape = CircleShape,
                )
                .semantics {
                    contentDescription = completeDesc
                }
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleComplete()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = completeTint,
                modifier = Modifier.size(18.dp),
            )
        }

        IconButton(
            onClick = onDeleteSet,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = tr("Hapus set $setNumber untuk $exerciseName", "Delete set $setNumber for $exerciseName"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }

    if (type == ExerciseType.BODYWEIGHT) {
        val mode = set.bodyweightMode ?: BodyweightMode.REPS_ONLY
        val containerBorder = if (set.isCompleted) {
            extendedColors.success.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (set.isCompleted) rowHighlightColor else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, containerBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Row 1: Set number + full-width Mode Selector + Complete & Delete buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "#$setNumber",
                        style = MaterialTheme.typography.labelLarge.tabularNumerals(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (set.isCompleted) extendedColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(24.dp),
                    )
                    BodyweightModeSelector(
                        mode = mode,
                        contentDesc = tr("Mode bodyweight untuk $exerciseName set $setNumber", "Bodyweight mode for $exerciseName set $setNumber"),
                        onSelectMode = onBodyweightModeChange,
                        modifier = Modifier.weight(1f),
                    )
                    actionButtons()
                }

                // Row 2: Spacious inputs with clear inline labels
                if (mode == BodyweightMode.REPS_ONLY) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "REPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        CompactSetInputField(
                            value = set.repsText,
                            onValueChange = onRepsChange,
                            placeholder = tr("Jumlah reps", "Reps"),
                            contentDesc = tr("Reps untuk $exerciseName set $setNumber", "Reps for $exerciseName set $setNumber"),
                            keyboardType = KeyboardType.Number,
                            isError = set.validationError != null,
                            requestFocus = shouldRequestFocus,
                            onFocusConsumed = onFocusConsumed,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    val weightLabel = if (mode == BodyweightMode.ADDED_WEIGHT) {
                        tr("TAMBAHAN (+$unitHeader)", "ADDED (+$unitHeader)")
                    } else {
                        tr("BANTUAN (-$unitHeader)", "ASSISTED (-$unitHeader)")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = weightLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            CompactSetInputField(
                                value = set.weightText,
                                onValueChange = onWeightChange,
                                placeholder = "0",
                                contentDesc = tr("Beban untuk $exerciseName set $setNumber", "Weight for $exerciseName set $setNumber"),
                                keyboardType = KeyboardType.Decimal,
                                isError = set.validationError != null,
                                requestFocus = shouldRequestFocus,
                                onFocusConsumed = onFocusConsumed,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "REPS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            CompactSetInputField(
                                value = set.repsText,
                                onValueChange = onRepsChange,
                                placeholder = "0",
                                contentDesc = tr("Reps untuk $exerciseName set $setNumber", "Reps for $exerciseName set $setNumber"),
                                keyboardType = KeyboardType.Number,
                                isError = set.validationError != null,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (set.validationError != null) {
                    Text(
                        text = AppLocaleManager.localizeDomainError(set.validationError, appLanguage),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowHighlightColor)
            .padding(vertical = 2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = setNumber.toString(),
                style = MaterialTheme.typography.labelLarge.tabularNumerals(),
                fontWeight = FontWeight.SemiBold,
                color = if (set.isCompleted) extendedColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp),
            )

            when (type) {
                ExerciseType.WEIGHTED -> {
                    CompactSetInputField(
                        value = set.weightText,
                        onValueChange = onWeightChange,
                        placeholder = "—",
                        contentDesc = tr("Beban untuk $exerciseName set $setNumber", "Weight for $exerciseName set $setNumber"),
                        keyboardType = KeyboardType.Decimal,
                        isError = set.validationError != null,
                        requestFocus = shouldRequestFocus,
                        onFocusConsumed = onFocusConsumed,
                        modifier = Modifier.weight(1f),
                    )
                    CompactSetInputField(
                        value = set.repsText,
                        onValueChange = onRepsChange,
                        placeholder = "—",
                        contentDesc = tr("Reps untuk $exerciseName set $setNumber", "Reps for $exerciseName set $setNumber"),
                        keyboardType = KeyboardType.Number,
                        isError = set.validationError != null,
                        modifier = Modifier.weight(1f),
                    )
                }
                ExerciseType.DURATION -> {
                    CompactSetInputField(
                        value = set.durationText,
                        onValueChange = onDurationChange,
                        placeholder = "01:00",
                        contentDesc = tr("Durasi untuk $exerciseName set $setNumber", "Duration for $exerciseName set $setNumber"),
                        keyboardType = KeyboardType.Ascii,
                        isError = set.validationError != null,
                        requestFocus = shouldRequestFocus,
                        onFocusConsumed = onFocusConsumed,
                        modifier = Modifier.weight(1.1f),
                    )
                    CompactSetInputField(
                        value = set.weightText,
                        onValueChange = onWeightChange,
                        placeholder = "—",
                        contentDesc = tr("Beban tambahan untuk $exerciseName set $setNumber", "Additional weight for $exerciseName set $setNumber"),
                        keyboardType = KeyboardType.Decimal,
                        isError = set.validationError != null,
                        modifier = Modifier.weight(0.9f),
                    )
                }
                ExerciseType.BODYWEIGHT -> Unit
            }

            actionButtons()
        }

        if (set.validationError != null) {
            Text(
                text = AppLocaleManager.localizeDomainError(set.validationError, appLanguage),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 26.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun CompactSetInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    contentDesc: String,
    keyboardType: KeyboardType,
    isError: Boolean,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = false,
    onFocusConsumed: () -> Unit = {},
) {
    val extendedColors = LocalGymTrackerColors.current
    val focusRequester = remember { FocusRequester() }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }

    if (textFieldValue.text != value) {
        textFieldValue = TextFieldValue(text = value, selection = TextRange(value.length))
    }

    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            textFieldValue = TextFieldValue(
                text = value,
                selection = TextRange(0, value.length),
            )
            runCatching { focusRequester.requestFocus() }
            onFocusConsumed()
        }
    }

    Surface(
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(10.dp),
        color = extendedColors.surfaceAlt,
        border = if (isError) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = textFieldValue,
                onValueChange = { next ->
                    textFieldValue = next
                    if (next.text != value) {
                        onValueChange(next.text)
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = contentDesc },
            )
        }
    }
}

@Composable
private fun BodyweightModeSelector(
    mode: BodyweightMode,
    contentDesc: String,
    onSelectMode: (BodyweightMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = when (mode) {
        BodyweightMode.REPS_ONLY -> tr("Reps Saja", "Reps Only")
        BodyweightMode.ADDED_WEIGHT -> tr("Tambahan (+)", "Added (+)")
        BodyweightMode.ASSISTED_WEIGHT -> tr("Bantuan (-)", "Assisted (-)")
    }

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .semantics { contentDescription = contentDesc }
                .clickable { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(tr("Reps Saja", "Reps Only")) },
                onClick = {
                    expanded = false
                    onSelectMode(BodyweightMode.REPS_ONLY)
                },
            )
            DropdownMenuItem(
                text = { Text(tr("Beban Tambahan (+)", "Added Weight (+)")) },
                onClick = {
                    expanded = false
                    onSelectMode(BodyweightMode.ADDED_WEIGHT)
                },
            )
            DropdownMenuItem(
                text = { Text(tr("Beban Bantuan (-)", "Assisted Weight (-)")) },
                onClick = {
                    expanded = false
                    onSelectMode(BodyweightMode.ASSISTED_WEIGHT)
                },
            )
        }
    }
}

@Composable
private fun WorkoutNoteCard(
    note: String,
    onNoteChange: (String) -> Unit,
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Catatan Latihan", "Workout Note"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${note.length}/${WorkoutSessionEngine.MAX_NOTE_LENGTH}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                placeholder = { Text(tr("Tambahkan catatan sesi (opsional)...", "Add optional session notes...")) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Bottom pinned Rest Timer bar matching Figma `2 · Workout Session.png` Screen 1.
 */
@Composable
private fun RestTimerPinnedBar(
    timer: RestTimerUi,
    onOpenSheet: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onReset: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
        val isRunningOrPaused = timer.status == RestTimerStatus.RUNNING || timer.status == RestTimerStatus.PAUSED
        val targetProgress = if (isRunningOrPaused && timer.configuredDurationSeconds > 0) {
            (timer.remainingSeconds.toFloat() / timer.configuredDurationSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val animatedProgress by animateFloatAsState(
            targetValue = targetProgress,
            animationSpec = tween(300),
            label = "rest_bar_progress",
        )
        val primaryColor = MaterialTheme.colorScheme.primary
        val trackColor = primaryColor.copy(alpha = 0.16f)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clickable(onClick = onOpenSheet),
            shape = MaterialTheme.shapes.medium, // 16dp
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, primaryColor),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isRunningOrPaused) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .drawBehind {
                                drawRect(color = trackColor)
                                drawRect(
                                    color = primaryColor,
                                    size = Size(size.width * animatedProgress, size.height),
                                )
                            },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (timer.status) {
                                RestTimerStatus.RUNNING -> "Rest Timer"
                                RestTimerStatus.PAUSED -> tr("Rest Timer (Dijeda)", "Rest Timer (Paused)")
                                RestTimerStatus.FINISHED -> tr("Istirahat Selesai", "Rest Finished")
                                RestTimerStatus.IDLE -> "Rest Timer"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                        )
                        Text(
                            text = SetInputValidator.formatDurationMmSs(
                                if (isRunningOrPaused) timer.remainingSeconds else timer.configuredDurationSeconds,
                            ),
                            style = MaterialTheme.typography.titleLarge.tabularNumerals(),
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                        )
                    }

                    if (isRunningOrPaused) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (timer.status == RestTimerStatus.RUNNING) onPause() else onResume()
                            },
                        ) {
                            Icon(
                                imageVector = if (timer.status == RestTimerStatus.RUNNING) {
                                    Icons.Default.Pause
                                } else {
                                    Icons.Default.PlayArrow
                                },
                                contentDescription = if (timer.status == RestTimerStatus.RUNNING) {
                                    tr("Jeda Rest Timer", "Pause Rest Timer")
                                } else {
                                    tr("Lanjutkan Rest Timer", "Resume Rest Timer")
                                },
                                tint = primaryColor,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkip()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = tr("Lewati Rest Timer", "Skip Rest Timer"),
                                tint = primaryColor,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onReset()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = tr("Reset Rest Timer", "Reset Rest Timer"),
                                tint = primaryColor,
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStart()
                            },
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text(tr("Mulai", "Start"))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Rest Timer Bottom Sheet matching Figma `2 · Workout Session.png` Screen 2.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestTimerSheetContent(
    timer: RestTimerUi,
    onSelectPreset: (Int) -> Unit,
    onOpenCustomDialog: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onReset: () -> Unit,
    onApplyDefault: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
) {
    val isPresetCustom = timer.configuredDurationSeconds !in WorkoutSessionEngine.REST_TIMER_PRESETS_SECONDS
    val isRunning = timer.status == RestTimerStatus.RUNNING
    val isPaused = timer.status == RestTimerStatus.PAUSED
    val displaySeconds = if (isRunning || isPaused) timer.remainingSeconds else timer.configuredDurationSeconds

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Rest Timer",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(14.dp))
        val ringProgress by animateFloatAsState(
            targetValue = if ((isRunning || isPaused) && timer.configuredDurationSeconds > 0) {
                (timer.remainingSeconds.toFloat() / timer.configuredDurationSeconds.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            },
            animationSpec = tween(300),
            label = "rest_sheet_ring",
        )
        val ringColor = MaterialTheme.colorScheme.primary
        val ringTrackColor = MaterialTheme.colorScheme.primaryContainer
        Box(
            modifier = Modifier
                .size(164.dp)
                .drawWithCache {
                    val strokeWidth = 8.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    val topLeft = Offset(inset, inset)
                    val trackStroke = Stroke(width = strokeWidth)
                    val progressStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    onDrawBehind {
                        drawArc(
                            color = ringTrackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = trackStroke,
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * ringProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = progressStroke,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = SetInputValidator.formatDurationMmSs(displaySeconds),
                style = MaterialTheme.typography.displayLarge.tabularNumerals(),
                fontWeight = FontWeight.Bold,
                color = ringColor,
            )
        }
        Spacer(modifier = Modifier.height(18.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            WorkoutSessionEngine.REST_TIMER_PRESETS_SECONDS.forEach { preset ->
                GymTrackerFilterChip(
                    selected = timer.configuredDurationSeconds == preset,
                    label = ActiveWorkoutViewModel.formatPresetLabel(preset),
                    onClick = { onSelectPreset(preset) },
                )
            }
            GymTrackerFilterChip(
                selected = isPresetCustom,
                label = if (isPresetCustom) {
                    tr(
                        "Custom (${SetInputValidator.formatDurationMmSs(timer.configuredDurationSeconds)})",
                        "Custom (${SetInputValidator.formatDurationMmSs(timer.configuredDurationSeconds)})",
                    )
                } else {
                    "Custom"
                },
                onClick = onOpenCustomDialog,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    when {
                        isRunning -> onPause()
                        isPaused -> onResume()
                        else -> onStart()
                    }
                },
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    when {
                        isRunning -> tr("Jeda", "Pause")
                        isPaused -> tr("Lanjut", "Resume")
                        else -> tr("Mulai", "Start")
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onSkip,
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f),
            ) {
                Text(tr("Lewati", "Skip"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onReset,
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f),
            ) {
                Text("Reset", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = onApplyDefault,
            shape = MaterialTheme.shapes.large,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
        ) {
            val presetLbl = ActiveWorkoutViewModel.formatPresetLabel(timer.configuredDurationSeconds)
            Text(
                text = tr("Jadikan $presetLbl sebagai default", "Apply $presetLbl as default"),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (timer.isSoundEnabled) {
                        Icons.AutoMirrored.Filled.VolumeUp
                    } else {
                        Icons.AutoMirrored.Filled.VolumeOff
                    },
                    contentDescription = null,
                    tint = if (timer.isSoundEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Suara Notifikasi", "Notification Sound"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (timer.isSoundEnabled) {
                            tr("Bunyi saat istirahat selesai", "Plays sound when rest ends")
                        } else {
                            tr("Hening (tanpa suara)", "Silent (no sound)")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = timer.isSoundEnabled,
                    onCheckedChange = onToggleSound,
                )
            }
        }

        if (!timer.isExactAlarmAvailable || !timer.hasNotificationPermission) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    if (!timer.isExactAlarmAvailable) {
                        Text(
                            text = tr(
                                "Alarm tepat waktu belum diizinkan; notifikasi istirahat di background memakai perkiraan waktu.",
                                "Exact alarms are disabled; background rest alerts use an approximate fallback.",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onOpenExactAlarmSettings) {
                            Text(tr("Izinkan Alarm Tepat Waktu", "Allow Exact Alarms"))
                        }
                    }
                    if (!timer.hasNotificationPermission) {
                        Text(
                            text = tr(
                                "Izin notifikasi diperlukan agar alarm istirahat muncul saat aplikasi di background.",
                                "Notification permission is needed to alert you when the app is in the background.",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onRequestNotificationPermission) {
                            Text(tr("Aktifkan Notifikasi", "Enable Notifications"))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = tr(
                "Audio, visual, dan getar dapat diatur terpisah di Settings > Rest Timer.",
                "Audio, visual, and vibration are configured independently in Settings > Rest Timer.",
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CustomRestDurationDialog(
    initialSeconds: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var raw by rememberSaveable(initialSeconds) { mutableStateOf(SetInputValidator.formatDurationMmSs(initialSeconds)) }
    var error by rememberSaveable(initialSeconds) { mutableStateOf<String?>(null) }
    val appLanguage = LocalAppLanguage.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Durasi Istirahat Kustom", "Custom Rest Duration"), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                OutlinedTextField(
                    value = raw,
                    onValueChange = {
                        raw = it
                        error = null
                    },
                    label = { Text(tr("Durasi (mm:ss atau detik)", "Duration (mm:ss or seconds)")) },
                    placeholder = { Text("02:30") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (val parsed = SetInputValidator.parseDurationSeconds(raw)) {
                        DurationParseResult.Empty -> error = AppLocaleManager.pick(
                            appLanguage,
                            "Masukkan durasi.",
                            "Enter a duration.",
                        )
                        is DurationParseResult.Invalid -> error = AppLocaleManager.localizeDomainError(
                            parsed.reason,
                            appLanguage,
                        )
                        is DurationParseResult.Valid -> {
                            if (parsed.durationSeconds < WorkoutSessionEngine.MIN_REST_DURATION_SECONDS ||
                                parsed.durationSeconds > WorkoutSessionEngine.MAX_REST_DURATION_SECONDS
                            ) {
                                error = AppLocaleManager.pick(
                                    appLanguage,
                                    "Masukkan antara 5 detik hingga 60 menit.",
                                    "Enter between 5 seconds and 60 minutes.",
                                )
                            } else {
                                onConfirm(parsed.durationSeconds)
                            }
                        }
                    }
                },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(tr("Atur Durasi", "Set Duration"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Batal", "Cancel"))
            }
        },
    )
}

/**
 * Paused Workout view matching Figma `2 · Workout Session.png` Screen 3.
 * Read-only while paused; Bottom Navigation is unlocked by GymTrackerApp.
 */
@Composable
private fun PausedWorkoutContent(
    uiState: ActiveWorkoutUiState,
    onResumeWorkout: () -> Unit,
    onRequestDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalGymTrackerColors.current
    val unitLabel = SetInputValidator.unitLabel(uiState.weightUnit)
    val notFilledLabel = tr("belum diisi", "not filled")

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "paused_banner", contentType = "paused_banner") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = extendedColors.prContainer),
                border = BorderStroke(1.dp, extendedColors.prGold),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = null,
                            tint = extendedColors.prGold,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("Latihan dijeda", "Workout paused"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val elapsedText = SetInputValidator.formatElapsedDuration(uiState.activeDurationSeconds)
                    Text(
                        text = tr(
                            "Durasi Aktif $elapsedText dan Rest Timer sedang dijeda. Data bersifat hanya-baca sampai Anda melanjutkan.",
                            "Active Duration $elapsedText and Rest Timer are paused. Data is read-only until Resume.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onResumeWorkout,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            text = tr("Lanjutkan Latihan", "Resume Workout"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        items(
            items = uiState.exercises,
            key = { it.id },
            contentType = { "paused_exercise_card" },
        ) { exercise ->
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
                        text = exercise.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    exercise.sets.forEach { set ->
                        val summary = formatReadOnlySetPreview(exercise.type, set, unitLabel, notFilledLabel)
                        Text(
                            text = "✓ Set ${set.position + 1} · $summary",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }

        item(key = "paused_footer") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = tr(
                        "Navigasi dibuka saat latihan dijeda. Menutup aplikasi? Draft tersimpan otomatis dan bisa dilanjutkan atau dibuang.",
                        "Navigation is unlocked while paused. Closing the app? Draft is autosaved and can be Resumed or Discarded.",
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onRequestDiscard) {
                    Text(
                        text = tr("Buang Latihan", "Discard Workout"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

private fun formatReadOnlySetPreview(
    type: ExerciseType,
    set: ActiveSetUi,
    unitLabel: String,
    notFilledLabel: String,
): String = when (type) {
    ExerciseType.WEIGHTED -> {
        if (set.weightText.isBlank() && set.repsText.isBlank()) {
            notFilledLabel
        } else {
            "${set.weightText.ifBlank { "—" }} $unitLabel × ${set.repsText.ifBlank { "—" }}"
        }
    }
    ExerciseType.BODYWEIGHT -> {
        when (set.bodyweightMode ?: BodyweightMode.REPS_ONLY) {
            BodyweightMode.REPS_ONLY -> if (set.repsText.isBlank()) notFilledLabel else "${set.repsText} reps"
            BodyweightMode.ADDED_WEIGHT -> {
                if (set.weightText.isBlank() && set.repsText.isBlank()) {
                    notFilledLabel
                } else {
                    "+${set.weightText.ifBlank { "—" }} $unitLabel × ${set.repsText.ifBlank { "—" }}"
                }
            }
            BodyweightMode.ASSISTED_WEIGHT -> {
                if (set.weightText.isBlank() && set.repsText.isBlank()) {
                    notFilledLabel
                } else {
                    "-${set.weightText.ifBlank { "—" }} $unitLabel × ${set.repsText.ifBlank { "—" }}"
                }
            }
        }
    }
    ExerciseType.DURATION -> {
        if (set.durationText.isBlank()) {
            notFilledLabel
        } else {
            val extra = set.weightText.takeIf { it.isNotBlank() }?.let { " (+$it $unitLabel)" }.orEmpty()
            "${set.durationText}$extra"
        }
    }
}

/**
 * Reusable Discard Confirmation Dialog matching Figma `2 · Workout Session.png` Screen 6
 * (PRD §5.7: Keep Workout / Discard Permanently).
 */
@Composable
fun DiscardWorkoutDialog(
    onKeepWorkout: () -> Unit,
    onDiscardPermanently: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepWorkout,
        title = {
            Text(
                text = tr("Buang latihan ini?", "Discard this workout?"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = tr(
                        "Draft akan dihapus permanen dan tidak akan masuk ke History, statistik, maupun PR.",
                        "Draft is permanently deleted and will not be included in History, statistics, or PRs.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onKeepWorkout,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                ) {
                    Text(tr("Pertahankan Latihan", "Keep Workout"), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onDiscardPermanently,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                ) {
                    Text(tr("Buang Permanen", "Discard Permanently"), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun ExactAlarmPermissionBanner(
    onOpenSettings: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = extendedColors.prContainer),
        border = BorderStroke(1.dp, extendedColors.prGold.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = null,
                tint = extendedColors.prGold,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("Alarm tepat waktu belum aktif", "Exact alarms not enabled"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tr(
                        "Aktifkan agar notifikasi istirahat berbunyi tepat waktu saat di luar aplikasi.",
                        "Enable so rest alerts ring on time while you are outside the app.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onOpenSettings,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = tr("Izinkan", "Allow"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
    }
}
