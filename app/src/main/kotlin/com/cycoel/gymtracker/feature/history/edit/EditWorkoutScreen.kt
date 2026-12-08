package com.cycoel.gymtracker.feature.history.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.LocalAppLocale
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.components.EmptyStateCard
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.domain.history.DateTimeValidationErrorType
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Limited History Editing screen matching Figma `3 · History, Calendar & Analytics.png` Screen 3
 * (PRD §5.9, §5.14).
 *
 * Allowed: edit Date, Start Time, End Time (with midnight-crossing toggle), Note, existing set values,
 * bodyweight modes per set, and add/delete sets on existing exercises.
 * Prohibited: adding, removing, or replacing exercises, or changing Plan/Exercise identity.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditWorkoutScreen(
    onNavigateBack: () -> Unit,
    viewModel: EditWorkoutViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val appLanguage = LocalAppLanguage.current
    val appLocale = LocalAppLocale.current

    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showStartTimePicker by rememberSaveable { mutableStateOf(false) }
    var showEndTimePicker by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    BackHandler(enabled = !uiState.isSaving) {
        viewModel.onRequestClose()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                EditWorkoutEvent.SavedSuccessfully,
                EditWorkoutEvent.NavigateBack,
                -> onNavigateBack()
            }
        }
    }

    LaunchedEffect(uiState.errorMessage, appLanguage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(msg, appLanguage))
        viewModel.onConsumeError()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = tr("Edit Latihan", "Edit Workout"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = viewModel::onRequestClose,
                        enabled = !uiState.isSaving,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = tr("Tutup", "Close"),
                        )
                    }
                },
                actions = {
                    if (!uiState.isLoading && !uiState.notFound) {
                        TextButton(
                            onClick = viewModel::onRequestSave,
                            enabled = !uiState.isSaving,
                        ) {
                            Text(
                                text = if (uiState.isSaving) {
                                    tr("Menyimpan...", "Saving...")
                                } else {
                                    tr("Simpan", "Save Changes")
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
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
                        .padding(16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    EmptyStateCard(
                        icon = Icons.Default.History,
                        title = tr("Latihan tidak ditemukan", "Workout not found"),
                        description = tr(
                            "Sesi latihan ini tidak dapat dimuat untuk diedit.",
                            "This workout session could not be loaded for editing.",
                        ),
                        actionLabel = tr("Kembali", "Go Back"),
                        onAction = onNavigateBack,
                    )
                }
            }

            else -> {
                val dateFmt = remember(appLocale) { DateTimeFormatter.ofPattern("d MMM yyyy", appLocale) }
                val timeFmt = remember(appLocale) { DateTimeFormatter.ofPattern("HH:mm", appLocale) }
                val isDateFieldError = uiState.dateTimeErrorType == DateTimeValidationErrorType.FUTURE_DATE ||
                    uiState.dateTimeErrorType == DateTimeValidationErrorType.FUTURE_TIME

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(innerPadding)
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Date, Start Time, End Time picker boxes matching Figma Screen 3
                    item(key = "date_time_section", contentType = "date_time_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PickerFieldBox(
                                    label = tr("Tanggal", "Date"),
                                    value = uiState.date.format(dateFmt),
                                    isError = isDateFieldError,
                                    onClick = { showDatePicker = true },
                                    modifier = Modifier.weight(1.3f),
                                )
                                PickerFieldBox(
                                    label = tr("Mulai", "Start"),
                                    value = uiState.startTime.format(timeFmt),
                                    isError = false,
                                    onClick = { showStartTimePicker = true },
                                    modifier = Modifier.weight(1f),
                                )
                                val nextDayTag = if (uiState.endsNextDay) tr(" +1h", " +1d") else ""
                                PickerFieldBox(
                                    label = tr("Selesai", "End"),
                                    value = uiState.endTime.format(timeFmt) + nextDayTag,
                                    isError = uiState.dateTimeError != null,
                                    onClick = { showEndTimePicker = true },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GymTrackerFilterChip(
                                    selected = uiState.endsNextDay,
                                    label = tr("Berakhir besok (+1h)", "Ends next day (+1d)"),
                                    onClick = { viewModel.onToggleEndsNextDay(!uiState.endsNextDay) },
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = tr(
                                        "Aktif: ${uiState.activeDurationFormatted}",
                                        "Active: ${uiState.activeDurationFormatted}",
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (uiState.dateTimeError != null) {
                                Text(
                                    text = AppLocaleManager.localizeDomainError(uiState.dateTimeError!!, appLanguage),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    // Workout Note (0/1000)
                    item(key = "note_section", contentType = "note_section") {
                        OutlinedTextField(
                            value = uiState.note,
                            onValueChange = viewModel::onNoteChange,
                            label = {
                                Text(
                                    tr(
                                        "Catatan Latihan (${uiState.note.length}/${WorkoutSessionEngine.MAX_NOTE_LENGTH})",
                                        "Workout Note (${uiState.note.length}/${WorkoutSessionEngine.MAX_NOTE_LENGTH})",
                                    ),
                                )
                            },
                            placeholder = { Text(tr("Tambahkan catatan sesi...", "Add session notes...")) },
                            minLines = 2,
                            maxLines = 4,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Locked Exercise Cards
                    items(
                        items = uiState.exercises,
                        key = { it.sessionExerciseId },
                        contentType = { "editable_exercise_card" },
                    ) { exercise ->
                        EditableExerciseCard(
                            exercise = exercise,
                            weightUnit = uiState.weightUnit,
                            onWeightChange = { setId, raw ->
                                viewModel.onWeightTextChange(exercise.sessionExerciseId, setId, raw)
                            },
                            onRepsChange = { setId, raw ->
                                viewModel.onRepsTextChange(exercise.sessionExerciseId, setId, raw)
                            },
                            onDurationChange = { setId, raw ->
                                viewModel.onDurationTextChange(exercise.sessionExerciseId, setId, raw)
                            },
                            onBodyweightModeChange = { setId, mode ->
                                viewModel.onBodyweightModeChange(exercise.sessionExerciseId, setId, mode)
                            },
                            onDeleteSet = { setId ->
                                viewModel.onDeleteSet(exercise.sessionExerciseId, setId)
                            },
                            onAddSet = { viewModel.onAddSet(exercise.sessionExerciseId) },
                        )
                    }

                    // Locked structure disclaimer matching Figma Screen 3 footer
                    item(key = "locked_structure_footer", contentType = "locked_structure_footer") {
                        Text(
                            text = tr(
                                "Exercise tidak dapat ditambah, dihapus, atau diganti. Set baru yang kosong atau belum lengkap akan diabaikan setelah konfirmasi. Durasi Aktif tersimpan terpisah dan tidak berubah oleh edit tanggal/waktu.",
                                "Exercises cannot be added, removed, or replaced. Newly added empty or incomplete sets are ignored after confirmation. Active Duration is stored separately and unchanged by date/time edits.",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMs = uiState.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { ms ->
                            val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            viewModel.onDateSelected(picked)
                        }
                        showDatePicker = false
                    },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(tr("Batal", "Cancel"))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showStartTimePicker) {
        TimePickerDialog(
            title = tr("Waktu Mulai", "Start Time"),
            initialTime = uiState.startTime,
            onConfirm = { h, m ->
                viewModel.onStartTimeSelected(h, m)
                showStartTimePicker = false
            },
            onDismiss = { showStartTimePicker = false },
        )
    }

    if (showEndTimePicker) {
        TimePickerDialog(
            title = tr("Waktu Selesai", "End Time"),
            initialTime = uiState.endTime,
            onConfirm = { h, m ->
                viewModel.onEndTimeSelected(h, m)
                showEndTimePicker = false
            },
            onDismiss = { showEndTimePicker = false },
        )
    }

    if (uiState.showIncompleteSetsDialog) {
        val count = uiState.incompleteIgnoredCount
        val plural = if (count == 1) "set" else "sets"
        AlertDialog(
            onDismissRequest = viewModel::onDismissDialogs,
            title = {
                Text(
                    text = tr("Set belum lengkap ditemukan", "Incomplete sets found"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = tr(
                        "$count set kosong atau belum lengkap akan diabaikan saat menyimpan perubahan. Set valid akan disimpan sebagai Selesai dan Personal Records akan dihitung ulang.",
                        "$count empty or incomplete $plural will be ignored when saving changes. Valid sets will be saved as Completed and Personal Records will recalculate.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmSaveWithIgnoredSets,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Simpan Perubahan", "Save Changes"))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = viewModel::onDismissDialogs,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Kembali Edit", "Back to Edit"))
                }
            },
        )
    }

    if (uiState.showNoValidSetsDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDialogs,
            title = {
                Text(
                    text = tr("Belum ada set valid", "No valid sets recorded"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = tr(
                        "Latihan harus memiliki minimal satu set valid. Tambahkan atau lengkapi set valid sebelum menyimpan perubahan.",
                        "A workout must contain at least one valid set. Add or complete a valid set before saving changes.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onDismissDialogs,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("OK")
                }
            },
        )
    }

    if (uiState.showDiscardChangesDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDialogs,
            title = {
                Text(
                    text = tr("Buang perubahan?", "Discard changes?"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = tr(
                        "Anda memiliki perubahan yang belum disimpan pada sesi latihan ini. Buang perubahan dan kembali?",
                        "You have unsaved edits to this workout session. Discard them and go back?",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmDiscardChanges,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Buang", "Discard"))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = viewModel::onDismissDialogs,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Lanjutkan Edit", "Keep Editing"))
                }
            },
        )
    }
}

@Composable
private fun PickerFieldBox(
    label: String,
    value: String,
    isError: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isError) 1.5.dp else 1.dp,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialTime: LocalTime,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true,
    )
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
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(state.hour, state.minute) },
                shape = MaterialTheme.shapes.large,
            ) {
                Text("OK")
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
private fun EditableExerciseCard(
    exercise: EditableExerciseUi,
    weightUnit: WeightUnit,
    onWeightChange: (String, String) -> Unit,
    onRepsChange: (String, String) -> Unit,
    onDurationChange: (String, String) -> Unit,
    onBodyweightModeChange: (String, BodyweightMode) -> Unit,
    onDeleteSet: (String) -> Unit,
    onAddSet: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    val unitHeader = SetInputValidator.unitLabel(weightUnit).uppercase()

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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = exercise.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                CompactChip(
                    text = tr("Struktur terkunci", "Structure locked"),
                    containerColor = extendedColors.surfaceAlt,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (exercise.sets.isEmpty()) {
                Text(
                    text = tr(
                        "Belum ada set (exercise akan ditandai Dilewati kecuali Anda menambah set valid).",
                        "No sets (exercise will be marked Skipped unless you add a valid set).",
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // Column Headers (Bodyweight uses its own 2-row labeled layout)
                if (exercise.exerciseType != ExerciseType.BODYWEIGHT) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "#",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(20.dp),
                        )
                        when (exercise.exerciseType) {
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
                            ExerciseType.DURATION -> {
                                Text(
                                    text = "MM:SS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = tr("+$unitHeader (OPS)", "+$unitHeader (OPT)"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            ExerciseType.BODYWEIGHT -> Unit
                        }
                        Spacer(modifier = Modifier.width(44.dp))
                    }
                }

                exercise.sets.forEachIndexed { idx, set ->
                    EditableSetRow(
                        setNumber = idx + 1,
                        exerciseType = exercise.exerciseType,
                        unitHeader = unitHeader,
                        set = set,
                        onWeightChange = { onWeightChange(set.id, it) },
                        onRepsChange = { onRepsChange(set.id, it) },
                        onDurationChange = { onDurationChange(set.id, it) },
                        onBodyweightModeChange = { onBodyweightModeChange(set.id, it) },
                        onDelete = { onDeleteSet(set.id) },
                    )
                }
            }

            OutlinedButton(
                onClick = onAddSet,
                shape = MaterialTheme.shapes.large, // 24dp pill button
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                Text(
                    text = tr("Tambah Set", "Add Set"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun EditableSetRow(
    setNumber: Int,
    exerciseType: ExerciseType,
    unitHeader: String,
    set: EditableSetRowUi,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onDurationChange: (String) -> Unit,
    onBodyweightModeChange: (BodyweightMode) -> Unit,
    onDelete: () -> Unit,
) {
    val appLanguage = LocalAppLanguage.current
    val rowError = set.weightError ?: set.repsError ?: set.durationError

    if (exerciseType == ExerciseType.BODYWEIGHT) {
        val mode = set.bodyweightMode ?: BodyweightMode.REPS_ONLY
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "#$setNumber",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(24.dp),
                    )
                    BodyweightModeSelectorChip(
                        selected = mode,
                        onSelect = onBodyweightModeChange,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = tr("Hapus set $setNumber", "Delete set $setNumber"),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (mode == BodyweightMode.REPS_ONLY) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "REPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        CompactNumericCell(
                            value = set.repsText,
                            placeholder = tr("Jumlah reps", "Reps"),
                            isError = set.repsError != null,
                            keyboardType = KeyboardType.Number,
                            onValueChange = onRepsChange,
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
                            CompactNumericCell(
                                value = set.weightText,
                                placeholder = "0",
                                isError = set.weightError != null,
                                keyboardType = KeyboardType.Decimal,
                                onValueChange = onWeightChange,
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
                            )
                            CompactNumericCell(
                                value = set.repsText,
                                placeholder = "0",
                                isError = set.repsError != null,
                                keyboardType = KeyboardType.Number,
                                onValueChange = onRepsChange,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (rowError != null) {
                    Text(
                        text = AppLocaleManager.localizeDomainError(rowError, appLanguage),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = setNumber.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp),
            )

            when (exerciseType) {
                ExerciseType.WEIGHTED -> {
                    CompactNumericCell(
                        value = set.weightText,
                        placeholder = "0",
                        isError = set.weightError != null,
                        keyboardType = KeyboardType.Decimal,
                        onValueChange = onWeightChange,
                        modifier = Modifier.weight(1f),
                    )
                    CompactNumericCell(
                        value = set.repsText,
                        placeholder = "0",
                        isError = set.repsError != null,
                        keyboardType = KeyboardType.Number,
                        onValueChange = onRepsChange,
                        modifier = Modifier.weight(1f),
                    )
                }

                ExerciseType.DURATION -> {
                    CompactNumericCell(
                        value = set.durationText,
                        placeholder = "01:00",
                        isError = set.durationError != null,
                        keyboardType = KeyboardType.Ascii,
                        onValueChange = onDurationChange,
                        modifier = Modifier.weight(1f),
                    )
                    CompactNumericCell(
                        value = set.weightText,
                        placeholder = "—",
                        isError = set.weightError != null,
                        keyboardType = KeyboardType.Decimal,
                        onValueChange = onWeightChange,
                        modifier = Modifier.weight(1f),
                    )
                }

                ExerciseType.BODYWEIGHT -> Unit
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = tr("Hapus set $setNumber", "Delete set $setNumber"),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (rowError != null) {
            Text(
                text = AppLocaleManager.localizeDomainError(rowError, appLanguage),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 28.dp),
            )
        }
    }
}

@Composable
private fun CompactNumericCell(
    value: String,
    placeholder: String,
    isError: Boolean,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalGymTrackerColors.current
    Box(
        modifier = modifier
            .height(40.dp)
            .background(
                color = extendedColors.surfaceAlt,
                shape = RoundedCornerShape(10.dp),
            )
            .border(
                width = if (isError) 1.5.dp else 1.dp,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BodyweightModeSelectorChip(
    selected: BodyweightMode,
    onSelect: (BodyweightMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = when (selected) {
        BodyweightMode.REPS_ONLY -> tr("Reps Saja", "Reps Only")
        BodyweightMode.ADDED_WEIGHT -> tr("Beban Tambahan (+)", "Added Weight (+)")
        BodyweightMode.ASSISTED_WEIGHT -> tr("Beban Bantuan (-)", "Assisted Weight (-)")
    }

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clickable { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = tr("Pilih mode bodyweight", "Select bodyweight mode"),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            BodyweightMode.entries.forEach { mode ->
                val itemLabel = when (mode) {
                    BodyweightMode.REPS_ONLY -> tr("Reps Saja", "Reps Only")
                    BodyweightMode.ADDED_WEIGHT -> tr("Beban Tambahan (+)", "Added Weight")
                    BodyweightMode.ASSISTED_WEIGHT -> tr("Beban Bantuan (-)", "Assisted Weight")
                }
                DropdownMenuItem(
                    text = { Text(itemLabel) },
                    onClick = {
                        expanded = false
                        onSelect(mode)
                    },
                )
            }
        }
    }
}
