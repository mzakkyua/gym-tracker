package com.cycoel.gymtracker.feature.datamanagement

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.LocalAppLocale
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.data.backup.BackupPreview
import com.cycoel.gymtracker.data.export.ExportFormat
import com.cycoel.gymtracker.domain.history.HistoryFilterOption
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Data Management screen matching Figma `4 · Settings, Data Management & Onboarding.png`
 * Screens 4, 5, and 6 (PRD §5.15, §5.16, §5.18).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataManagementScreen(
    onNavigateBack: () -> Unit,
    viewModel: DataManagementViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val extendedColors = LocalGymTrackerColors.current
    val appLanguage = LocalAppLanguage.current
    val appLocale = LocalAppLocale.current

    val manualBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onManualBackupDestinationSelected {
                context.contentResolver.openOutputStream(uri)
            }
        }
    }

    val restoreFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            viewModel.onRestoreFileSelected(fileName) {
                context.contentResolver.openInputStream(uri)
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onExportDestinationSelected {
                context.contentResolver.openOutputStream(uri)
            }
        }
    }

    val exportXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        ),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onExportDestinationSelected {
                context.contentResolver.openOutputStream(uri)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DataManagementEvent.LaunchManualBackupSaf -> {
                    manualBackupLauncher.launch(event.suggestedFileName)
                }
                DataManagementEvent.LaunchRestoreSaf -> {
                    restoreFileLauncher.launch(arrayOf("*/*"))
                }
                is DataManagementEvent.LaunchExportSaf -> {
                    if (event.mimeType == "application/zip") {
                        exportCsvLauncher.launch(event.suggestedFileName)
                    } else {
                        exportXlsxLauncher.launch(event.suggestedFileName)
                    }
                }
            }
        }
    }

    LaunchedEffect(uiState.userMessage, uiState.errorMessage, appLanguage) {
        val msg = uiState.errorMessage ?: uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(msg, appLanguage))
        viewModel.onConsumeMessages()
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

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
                        text = "Data Management",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, enabled = !uiState.isBusy) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Kembali", "Back"),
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
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 12.dp,
                    bottom = innerPadding.calculateBottomPadding() + navBarBottom + 20.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Automatic Backup Card (Figma Screen 4)
                item(key = "auto_backup_card", contentType = "auto_backup_card") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium, // 16dp
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tr("Backup Otomatis", "Automatic Backup"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                CompactChip(
                                    text = if (uiState.retryPending) {
                                        tr("Menunggu coba ulang", "Retry pending")
                                    } else {
                                        tr("Aktif", "Active")
                                    },
                                    containerColor = if (uiState.retryPending) {
                                        extendedColors.prContainer
                                    } else {
                                        extendedColors.successContainer
                                    },
                                    contentColor = if (uiState.retryPending) {
                                        extendedColors.prGold
                                    } else {
                                        extendedColors.success
                                    },
                                )
                            }

                            val lastSuccessText = remember(uiState.lastSuccessEpochMs, appLocale, appLanguage) {
                                uiState.lastSuccessEpochMs?.let { ms ->
                                    val zdt = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
                                    val ts = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", appLocale).format(zdt)
                                    AppLocaleManager.pick(appLanguage, "Terakhir berhasil: $ts", "Last succeeded: $ts")
                                } ?: AppLocaleManager.pick(appLanguage, "Belum ada backup otomatis", "No automatic backup yet")
                            }
                            Text(
                                text = lastSuccessText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = tr(
                                    "${uiState.storedAutoBackupCount} dari ${uiState.maxAutoBackupCount} backup tersimpan di perangkat",
                                    "${uiState.storedAutoBackupCount} of ${uiState.maxAutoBackupCount} backups stored on device",
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            if (uiState.lastFailureMessage != null) {
                                Text(
                                    text = "${tr("Gagal terakhir:", "Last failure:")} ${uiState.lastFailureMessage}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            // Unencrypted Backup Warning Banner (PRD §5.15; Figma Screen 4)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                color = extendedColors.prContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, extendedColors.prGold),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = extendedColors.prGold,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = tr(
                                            "Backup tidak dienkripsi. File dapat dibaca jika diakses pihak lain.",
                                            "Backups are not encrypted. Files can be read if accessed by others.",
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = viewModel::onRunAutoBackupNow,
                                enabled = !uiState.isBusy,
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("Backup Sekarang", "Back Up Now"))
                            }
                        }
                    }
                }

                // 2. Manual Backup, Restore, Export, Reset Actions Card (Figma Screen 4)
                item(key = "actions_card", contentType = "actions_card") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            DataActionRow(
                                title = "Manual Backup",
                                subtitle = tr(
                                    "Simpan file .gymbackup ke Documents/Downloads",
                                    "Save .gymbackup file to Documents/Downloads",
                                ),
                                titleColor = MaterialTheme.colorScheme.onSurface,
                                enabled = !uiState.isBusy,
                                onClick = viewModel::onRequestManualBackup,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            DataActionRow(
                                title = "Restore",
                                subtitle = tr(
                                    "Pilih file .gymbackup · Replace All",
                                    "Select .gymbackup file · Replace All",
                                ),
                                titleColor = MaterialTheme.colorScheme.onSurface,
                                enabled = !uiState.isBusy,
                                onClick = viewModel::onRequestRestore,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            DataActionRow(
                                title = "Export Data",
                                subtitle = tr(
                                    "CSV (ZIP) atau Excel (.xlsx) · Full / Selective",
                                    "CSV (ZIP) or Excel (.xlsx) · Full / Selective",
                                ),
                                titleColor = MaterialTheme.colorScheme.onSurface,
                                enabled = !uiState.isBusy,
                                onClick = viewModel::onOpenExportDialog,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            DataActionRow(
                                title = "Reset All Data",
                                subtitle = tr(
                                    "Hapus semua data, pertahankan settings",
                                    "Delete all data, keep settings",
                                ),
                                titleColor = MaterialTheme.colorScheme.error,
                                enabled = !uiState.isBusy,
                                onClick = viewModel::onRequestResetAllData,
                            )
                        }
                    }
                }

                if (uiState.retainedSafetyBackupCount > 0) {
                    item(key = "safety_backup_notice", contentType = "safety_backup_notice") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = tr(
                                    "${uiState.retainedSafetyBackupCount} file Safety Backup tersimpan di perangkat dari proses restore yang sebelumnya gagal.",
                                    "${uiState.retainedSafetyBackupCount} Safety Backup file(s) retained on device from a previously interrupted restore.",
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                // 3. Footer Scope Explanation (Figma Screen 4)
                item(key = "footer_disclaimer", contentType = "footer_disclaimer") {
                    Text(
                        text = tr(
                            "Draft dan Settings tidak ikut backup. Backup otomatis dibuat setelah workout disimpan dan saat app pertama dibuka tiap hari.",
                            "Active Draft and App Settings are excluded from backups. Automatic backups are created after each saved workout and on first app open each day.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (uiState.isBusy) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = uiState.busyLabel?.let { AppLocaleManager.localizeDomainError(it, appLanguage) }
                                        ?: tr("Memproses...", "Working..."),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Restore Preview & Replace All Confirmation Dialog (Figma Screen 5)
    val pendingRestore = uiState.pendingRestore
    if (pendingRestore != null) {
        RestorePreviewDialog(
            preview = pendingRestore.preview,
            onConfirm = viewModel::onConfirmRestore,
            onDismiss = viewModel::onDismissRestorePreview,
        )
    }

    // Export Configuration Dialog (CSV ZIP / XLSX, Full / Selective 1 filter)
    if (uiState.exportDialog.isOpen) {
        ExportConfigDialog(
            state = uiState.exportDialog,
            availablePlans = uiState.availablePlans,
            availableExercises = uiState.availableExercises,
            onSelectFormat = viewModel::onSelectExportFormat,
            onSelectScope = viewModel::onSelectExportScope,
            onSetDateRange = viewModel::onSetExportDateRange,
            onSelectPlan = viewModel::onSetExportPlanKey,
            onSelectExercise = viewModel::onSetExportExerciseKey,
            onConfirm = viewModel::onConfirmExportConfig,
            onDismiss = viewModel::onDismissExportDialog,
        )
    }

    // 2-Stage Reset All Data Confirmation Dialogs (PRD §5.18; Figma Screen 6; Decision #5)
    when (uiState.resetStage) {
        ResetDialogStage.NONE -> Unit
        ResetDialogStage.STAGE_1_EXPLAIN -> {
            AlertDialog(
                onDismissRequest = viewModel::onDismissResetDialog,
                title = {
                    Text(
                        text = tr("Hapus semua data?", "Delete all data?"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = tr(
                            "Tahap 1 dari 2. Ini menghapus permanen Workout History, Plan, Exercise, Category, Personal Records, draft aktif, dan seluruh backup otomatis internal.\n\nApp Settings dan file manual backup di luar aplikasi dipertahankan.",
                            "Step 1 of 2. This permanently deletes Workout History, Workout Plans, Exercises, Categories, Personal Records, any Active Workout Draft, and all internal automatic backups.\n\nApp Settings and external manual backup files are preserved.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = viewModel::onProceedToResetStage2,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Text(tr("Lanjut", "Continue"))
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = viewModel::onDismissResetDialog,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Text(tr("Batal", "Cancel"))
                    }
                },
            )
        }
        ResetDialogStage.STAGE_2_CONFIRM_TEXT -> {
            AlertDialog(
                onDismissRequest = viewModel::onDismissResetDialog,
                title = {
                    Text(
                        text = tr("Hapus semua data?", "Delete all data?"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = tr(
                                "Tahap 2 dari 2. Ini menghapus History, Plan, Exercise, Category, PR, draft aktif, dan semua backup otomatis. Settings dipertahankan. File backup manual di luar app tidak ikut terhapus.",
                                "Step 2 of 2. This deletes History, Plans, Exercises, Categories, PRs, active draft, and all automatic backups. Settings are preserved. External manual backup files are not deleted.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = uiState.resetConfirmationInput,
                            onValueChange = viewModel::onResetConfirmationInputChange,
                            label = { Text(tr("Ketik RESET untuk mengonfirmasi", "Type RESET to confirm")) },
                            placeholder = { Text("RESET") },
                            singleLine = true,
                            isError = uiState.resetConfirmationInput.isNotEmpty() && !uiState.isResetPhraseValid,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.error,
                                unfocusedBorderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = viewModel::onConfirmResetAllData,
                        enabled = uiState.isResetPhraseValid,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Text(tr("Hapus Semua", "Delete All"))
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = viewModel::onDismissResetDialog,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Text(tr("Batal", "Cancel"))
                    }
                },
            )
        }
    }
}

@Composable
private fun DataActionRow(
    title: String,
    subtitle: String,
    titleColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RestorePreviewDialog(
    preview: BackupPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current
    val locale = LocalAppLocale.current
    val createdText = remember(preview.createdAtEpochMs, locale) {
        val zdt = Instant.ofEpochMilli(preview.createdAtEpochMs).atZone(ZoneId.systemDefault())
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", locale).format(zdt)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = tr("Restore backup ini?", "Restore this backup?"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactChip(
                    text = preview.displayFileName,
                    containerColor = extendedColors.surfaceAlt,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )

                MetadataLine(label = tr("Dibuat", "Created"), value = createdText)
                MetadataLine(
                    label = tr("Versi", "Version"),
                    value = "App ${preview.appVersionName} · format v${preview.backupFormatVersion} · schema ${preview.roomSchemaVersion}",
                )
                MetadataLine(
                    label = tr("Isi", "Contents"),
                    value = tr(
                        "${preview.sessionCount} sesi · ${preview.planCount} plan · ${preview.exerciseCount} exercise · ${preview.categoryCount} category",
                        "${preview.sessionCount} sessions · ${preview.planCount} plans · ${preview.exerciseCount} exercises · ${preview.categoryCount} categories",
                    ),
                )

                Column {
                    Text(
                        text = "Checksum",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (preview.checksumValid) "Valid" else tr("Tidak valid", "Invalid"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (preview.checksumValid) extendedColors.success else MaterialTheme.colorScheme.error,
                    )
                }

                Text(
                    text = tr(
                        "Replace All: data saat ini diganti seluruhnya. Safety Backup dibuat otomatis dan dipakai untuk rollback jika gagal. Draft dan Settings tidak berubah.",
                        "Replace All: current permanent data will be replaced completely. A Safety Backup is created automatically and used for rollback if restore fails. Active Draft and App Settings remain unchanged.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = MaterialTheme.shapes.large,
            ) {
                Text("Restore")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
            ) {
                Text(tr("Batal", "Cancel"))
            }
        },
    )
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ExportConfigDialog(
    state: ExportDialogState,
    availablePlans: List<HistoryFilterOption>,
    availableExercises: List<HistoryFilterOption>,
    onSelectFormat: (ExportFormat) -> Unit,
    onSelectScope: (ExportScopeOption) -> Unit,
    onSetDateRange: (LocalDate?, LocalDate?) -> Unit,
    onSelectPlan: (String) -> Unit,
    onSelectExercise: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val appLocale = LocalAppLocale.current
    val dateFmt = remember(appLocale) { DateTimeFormatter.ofPattern("d MMM yyyy", appLocale) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Export Data",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Format",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GymTrackerFilterChip(
                        selected = state.format == ExportFormat.CSV_ZIP,
                        label = "CSV (ZIP)",
                        onClick = { onSelectFormat(ExportFormat.CSV_ZIP) },
                    )
                    GymTrackerFilterChip(
                        selected = state.format == ExportFormat.XLSX,
                        label = "Excel (.xlsx)",
                        onClick = { onSelectFormat(ExportFormat.XLSX) },
                    )
                }

                Text(
                    text = tr("Cakupan Export (pilih satu)", "Export Scope (select one)"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GymTrackerFilterChip(
                        selected = state.scope == ExportScopeOption.FULL,
                        label = "Full Export",
                        onClick = { onSelectScope(ExportScopeOption.FULL) },
                    )
                    GymTrackerFilterChip(
                        selected = state.scope == ExportScopeOption.DATE_RANGE,
                        label = tr("Rentang Tanggal", "Date Range"),
                        onClick = { onSelectScope(ExportScopeOption.DATE_RANGE) },
                    )
                    GymTrackerFilterChip(
                        selected = state.scope == ExportScopeOption.WORKOUT_PLAN,
                        label = "Workout Plan",
                        onClick = { onSelectScope(ExportScopeOption.WORKOUT_PLAN) },
                    )
                    GymTrackerFilterChip(
                        selected = state.scope == ExportScopeOption.EXERCISE,
                        label = "Exercise",
                        onClick = { onSelectScope(ExportScopeOption.EXERCISE) },
                    )
                }

                when (state.scope) {
                    ExportScopeOption.FULL -> {
                        Text(
                            text = tr(
                                "Mengekspor 6 dataset (Workout History, Workout Plans, Exercises, Categories, Set Details, Personal Records), termasuk item arsip dan tombstone yang direferensikan.",
                                "Exports all 6 datasets (Workout History, Workout Plans, Exercises, Categories, Set Details, Personal Records), including archived items and referenced tombstones.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ExportScopeOption.DATE_RANGE -> {
                        val rangeLabel = if (state.startDate != null && state.endDate != null) {
                            "${state.startDate.format(dateFmt)} – ${state.endDate.format(dateFmt)}"
                        } else {
                            tr("Pilih rentang tanggal", "Choose date range")
                        }
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(rangeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    ExportScopeOption.WORKOUT_PLAN -> {
                        if (availablePlans.isEmpty()) {
                            Text(
                                text = tr(
                                    "Belum ada sesi latihan untuk difilter berdasarkan plan.",
                                    "No workout sessions available to filter by plan.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Column {
                                availablePlans.forEach { option ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectPlan(option.key) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = state.selectedPlanKey == option.key,
                                            onClick = { onSelectPlan(option.key) },
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    ExportScopeOption.EXERCISE -> {
                        if (availableExercises.isEmpty()) {
                            Text(
                                text = tr(
                                    "Belum ada sesi latihan untuk difilter berdasarkan exercise.",
                                    "No workout sessions available to filter by exercise.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Column {
                                availableExercises.forEach { option ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectExercise(option.key) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = state.selectedExerciseKey == option.key,
                                            onClick = { onSelectExercise(option.key) },
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = MaterialTheme.shapes.large,
            ) {
                Text("Export")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Batal", "Cancel"))
            }
        },
    )

    if (showDatePicker) {
        val startMs = state.startDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val endMs = state.endDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = startMs,
            initialSelectedEndDateMillis = endMs,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        val s = pickerState.selectedStartDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        val e = pickerState.selectedEndDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        } ?: s
                        onSetDateRange(s, e)
                        showDatePicker = false
                    },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(tr("Terapkan", "Apply"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(tr("Batal", "Cancel"))
                }
            },
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.height(440.dp))
        }
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                val name = cursor.getString(idx)
                if (!name.isNullOrBlank()) return name
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "backup.gymbackup"
}
