package com.cycoel.gymtracker.feature.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.AnalyticsBarChartCard
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.components.EmptyStateCard
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.components.SessionLineChartCard
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.core.ui.theme.tabularNumerals
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateFilter
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateRangePreset
import com.cycoel.gymtracker.domain.analytics.ExerciseProgressMetric
import com.cycoel.gymtracker.domain.history.HistoryFilterOption
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Progress Analytics screen matching Figma `3 · History, Calendar & Analytics.png` Screens 5 & 6
 * (PRD §5.12, §5.13).
 *
 * Hosts 4 tabs: Overall, Progress (Exercise Progress), Volume, and Records (Personal Records).
 * Supports a global date range filter with per-tab local overrides and tap-to-open Workout Detail.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    onOpenSessionDetail: (String) -> Unit = {},
    viewModel: AnalyticsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val appLanguage = LocalAppLanguage.current
    val haptic = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var showGlobalMenu by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = "Analytics",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    if (uiState.selectedTab != AnalyticsTab.RECORDS) {
                        Box(modifier = Modifier.padding(end = 8.dp)) {
                            GymTrackerFilterChip(
                                selected = true,
                                label = tr(
                                    "Semua Tab: ${uiState.globalDateFilter.preset.shortLabel(appLanguage)}",
                                    "All Tabs: ${uiState.globalDateFilter.preset.shortLabel(appLanguage)}",
                                ),
                                onClick = { showGlobalMenu = true },
                            )
                            DropdownMenu(
                                expanded = showGlobalMenu,
                                onDismissRequest = { showGlobalMenu = false },
                            ) {
                                AnalyticsDateRangePreset.entries.forEach { preset ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = when (preset) {
                                                    AnalyticsDateRangePreset.D7 -> tr("7 hari terakhir", "Last 7 days")
                                                    AnalyticsDateRangePreset.D30 -> tr("30 hari terakhir", "Last 30 days")
                                                    AnalyticsDateRangePreset.M3 -> tr("3 bulan terakhir", "Last 3 months")
                                                    AnalyticsDateRangePreset.M6 -> tr("6 bulan terakhir", "Last 6 months")
                                                    AnalyticsDateRangePreset.Y1 -> tr("1 tahun terakhir", "Last 1 year")
                                                    AnalyticsDateRangePreset.ALL_TIME -> tr("Semua Waktu", "All Time")
                                                    AnalyticsDateRangePreset.CUSTOM -> tr("Rentang Tanggal Kustom...", "Custom Date Range...")
                                                },
                                            )
                                        },
                                        onClick = {
                                            showGlobalMenu = false
                                            viewModel.onSelectGlobalDatePreset(preset)
                                        },
                                    )
                                }
                            }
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            // 4-Tab Bar matching Figma Screens 5 & 6
            val selectedTabIndex = AnalyticsTab.entries.indexOf(uiState.selectedTab)
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline) },
            ) {
                AnalyticsTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = {
                            if (uiState.selectedTab != tab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.onSelectTab(tab)
                            }
                        },
                        text = {
                            Text(
                                text = tab.displayLabel(appLanguage),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (uiState.selectedTab == tab) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Medium
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                uiState.totalSavedSessions == 0 -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        EmptyStateCard(
                            icon = Icons.Default.Analytics,
                            title = tr("Belum ada analitik", "No analytics yet"),
                            description = tr(
                                "Selesaikan dan simpan minimal satu latihan untuk membuka statistik, grafik progres, tren volume, dan Personal Records.",
                                "Complete and save at least one workout to unlock statistics, progress charts, volume trends, and Personal Records.",
                            ),
                        )
                    }
                }

                else -> {
                    when (uiState.selectedTab) {
                        AnalyticsTab.OVERALL -> OverallTabContent(
                            uiState = uiState,
                            onSelectDatePreset = viewModel::onSelectTabDatePreset,
                            onResetLocalOverride = viewModel::onResetTabDateOverride,
                        )
                        AnalyticsTab.PROGRESS -> ExerciseProgressTabContent(
                            uiState = uiState,
                            onSelectExercise = viewModel::onSelectExercise,
                            onSelectMetric = viewModel::onSelectMetric,
                            onSelectDatePreset = viewModel::onSelectTabDatePreset,
                            onResetLocalOverride = viewModel::onResetTabDateOverride,
                            onOpenSessionDetail = onOpenSessionDetail,
                        )
                        AnalyticsTab.VOLUME -> VolumeTabContent(
                            uiState = uiState,
                            onSelectDatePreset = viewModel::onSelectTabDatePreset,
                            onResetLocalOverride = viewModel::onResetTabDateOverride,
                            onOpenSessionDetail = onOpenSessionDetail,
                        )
                        AnalyticsTab.RECORDS -> PersonalRecordsTabContent(
                            uiState = uiState,
                            onOpenPrDetail = viewModel::onOpenPrDetail,
                        )
                    }
                }
            }
        }
    }

    // Custom Date Range Picker Dialog (PRD §5.12)
    if (uiState.showCustomDatePicker) {
        AnalyticsCustomDateRangeDialog(
            currentFilter = uiState.activeTabDateFilter,
            onApply = viewModel::onApplyCustomDateRange,
            onDismiss = viewModel::onDismissCustomDatePicker,
        )
    }

    // PR Detail & Progression History Bottom Sheet (PRD §5.13)
    val prDetail = uiState.selectedPrDetail
    if (prDetail != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::onDismissPrDetail,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            PrDetailSheetContent(
                pr = prDetail,
                onOpenSession = { sessionId ->
                    viewModel.onDismissPrDetail()
                    onOpenSessionDetail(sessionId)
                },
            )
        }
    }
}

@Composable
private fun DateRangeSelectorRow(
    activeFilter: AnalyticsDateFilter,
    hasLocalOverride: Boolean,
    onSelectPreset: (AnalyticsDateRangePreset) -> Unit,
    onResetOverride: () -> Unit,
) {
    val appLanguage = LocalAppLanguage.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(
                items = AnalyticsDateRangePreset.entries,
                key = { it.name },
                contentType = { "date_preset_chip" },
            ) { preset ->
                GymTrackerFilterChip(
                    selected = activeFilter.preset == preset,
                    label = preset.shortLabel(appLanguage),
                    onClick = { onSelectPreset(preset) },
                )
            }
        }
        if (hasLocalOverride) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr(
                        "Filter tab: ${activeFilter.rangeSubtitle(appLanguage)}",
                        "Tab override: ${activeFilter.rangeSubtitle(appLanguage)}",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = onResetOverride,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(tr("Ikuti global", "Use global"), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun OverallTabContent(
    uiState: AnalyticsUiState,
    onSelectDatePreset: (AnalyticsDateRangePreset) -> Unit,
    onResetLocalOverride: () -> Unit,
) {
    val appLanguage = LocalAppLanguage.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "overall_date_row", contentType = "date_row") {
            DateRangeSelectorRow(
                activeFilter = uiState.activeTabDateFilter,
                hasLocalOverride = uiState.hasLocalDateOverride,
                onSelectPreset = onSelectDatePreset,
                onResetOverride = onResetLocalOverride,
            )
        }

        item(key = "overall_kpis", contentType = "overall_kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Hero summary card: Sessions + human-readable frequency in one clear glance
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.FitnessCenter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = tr(
                                        "${uiState.overallSessions} Sesi Latihan",
                                        if (uiState.overallSessions == 1) "1 Workout Session" else "${uiState.overallSessions} Workout Sessions",
                                    ),
                                    style = MaterialTheme.typography.titleMedium.tabularNumerals(),
                                    fontWeight = FontWeight.Bold,
                                )
                                CompactChip(
                                    text = uiState.activeTabDateFilter.rangeSubtitle(appLanguage),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = tr(
                                    "Frekuensi: ${uiState.overallFrequencySummary}",
                                    "Frequency: ${uiState.overallFrequencySummary}",
                                ),
                                style = MaterialTheme.typography.bodySmall.tabularNumerals(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnalyticsStatCard(
                        label = "Total Volume",
                        value = uiState.overallVolume,
                        icon = Icons.Default.Scale,
                        modifier = Modifier.weight(1f),
                    )
                    AnalyticsStatCard(
                        label = tr("Durasi Rata-rata", "Avg Duration"),
                        value = uiState.overallAvgDuration,
                        icon = Icons.Default.Timer,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnalyticsStatCard(
                        label = tr("Total Set", "Total Sets"),
                        value = uiState.overallSets.toString(),
                        icon = Icons.Default.CheckCircle,
                        modifier = Modifier.weight(1f),
                    )
                    AnalyticsStatCard(
                        label = "Total Reps",
                        value = uiState.overallReps,
                        icon = Icons.Default.Repeat,
                        modifier = Modifier.weight(1f),
                    )
                }
                AnalyticsStatCard(
                    label = tr("Total Exercise Diselesaikan", "Completed Exercises"),
                    value = uiState.overallExercises.toString(),
                    icon = Icons.Default.FitnessCenter,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "overall_frequency_chart", contentType = "bar_chart") {
            AnalyticsBarChartCard(
                title = tr("Frekuensi Mingguan", "Weekly Frequency"),
                subtitle = uiState.activeTabDateFilter.rangeSubtitle(appLanguage),
                items = uiState.weeklyFrequencyBars,
                emptyMessage = tr("Belum ada latihan pada rentang tanggal ini.", "No workouts recorded in this date range."),
                footerHint = tr(
                    "Jumlah sesi latihan tiap minggu (mulai Senin).",
                    "Number of workout sessions per week (starting Monday).",
                ),
            )
        }
    }
}

@Composable
private fun ExerciseProgressTabContent(
    uiState: AnalyticsUiState,
    onSelectExercise: (String) -> Unit,
    onSelectMetric: (ExerciseProgressMetric) -> Unit,
    onSelectDatePreset: (AnalyticsDateRangePreset) -> Unit,
    onResetLocalOverride: () -> Unit,
    onOpenSessionDetail: (String) -> Unit,
) {
    val appLanguage = LocalAppLanguage.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Exercise dropdown selector matching Figma Screen 5
        item(key = "exercise_dropdown", contentType = "exercise_dropdown") {
            ExerciseSelectorDropdown(
                options = uiState.exerciseOptions,
                selectedLabel = uiState.selectedExerciseName.ifBlank { tr("Pilih Exercise", "Select Exercise") },
                onSelect = onSelectExercise,
            )
        }

        // Metric pills (Weight | Reps | Volume | Duration) matching Figma Screen 5
        item(key = "metric_selector", contentType = "metric_selector") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = ExerciseProgressMetric.entries,
                    key = { it.name },
                    contentType = { "metric_chip" },
                ) { metric ->
                    GymTrackerFilterChip(
                        selected = uiState.selectedMetric == metric,
                        label = metric.displayLabel(appLanguage),
                        onClick = { onSelectMetric(metric) },
                    )
                }
            }
        }

        // Date Range pills (7d | 30d | 3m | 6m | 1y | All | Custom)
        item(key = "progress_date_row", contentType = "date_row") {
            DateRangeSelectorRow(
                activeFilter = uiState.activeTabDateFilter,
                hasLocalOverride = uiState.hasLocalDateOverride,
                onSelectPreset = onSelectDatePreset,
                onResetOverride = onResetLocalOverride,
            )
        }

        // Interactive Canvas Line Chart (one point per session; tap point/callout -> Workout Detail)
        item(key = "progress_line_chart", contentType = "line_chart") {
            val metricLower = uiState.selectedMetric.displayLabel(appLanguage).lowercase()
            SessionLineChartCard(
                title = uiState.progressChartTitle,
                rangeLabel = uiState.activeTabDateFilter.rangeSubtitle(appLanguage),
                points = uiState.progressPoints,
                emptyMessage = tr(
                    "Belum ada data $metricLower untuk ${uiState.selectedExerciseName} pada rentang ini.",
                    "No $metricLower data recorded for ${uiState.selectedExerciseName} in this range.",
                ),
                onOpenPointDetail = onOpenSessionDetail,
                yAxisMaxLabel = uiState.progressYAxisMax,
                yAxisMinLabel = uiState.progressYAxisMin,
                trendSummary = uiState.progressTrendSummary,
            )
        }

        // Comparison Cards matching Figma Screen 5 (Previous Session | Best in active range)
        item(key = "comparison_cards", contentType = "comparison_cards") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ComparisonCard(
                    title = tr("Sesi Sebelumnya", "Previous Session"),
                    stat = uiState.previousSessionComparison,
                    onClick = { uiState.previousSessionComparison.sessionId?.let(onOpenSessionDetail) },
                    modifier = Modifier.weight(1f),
                )
                ComparisonCard(
                    title = tr("Terbaik (rentang aktif)", "Best (active range)"),
                    stat = uiState.bestInRangeComparison,
                    onClick = { uiState.bestInRangeComparison.sessionId?.let(onOpenSessionDetail) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun VolumeTabContent(
    uiState: AnalyticsUiState,
    onSelectDatePreset: (AnalyticsDateRangePreset) -> Unit,
    onResetLocalOverride: () -> Unit,
    onOpenSessionDetail: (String) -> Unit,
) {
    val appLanguage = LocalAppLanguage.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "volume_date_row", contentType = "date_row") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DateRangeSelectorRow(
                    activeFilter = uiState.activeTabDateFilter,
                    hasLocalOverride = uiState.hasLocalDateOverride,
                    onSelectPreset = onSelectDatePreset,
                    onResetOverride = onResetLocalOverride,
                )
                Text(
                    text = tr(
                        "Volume dihitung dari total beban × repetisi pada set berbobot.",
                        "Volume is calculated from total weight × reps on weighted sets.",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "volume_kpis", contentType = "volume_kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnalyticsStatCard("Total Volume", uiState.volumeTotalFormatted, Icons.Default.Scale, Modifier.weight(1f))
                    AnalyticsStatCard(tr("Rata-rata / Sesi", "Avg / Session"), uiState.volumeAvgPerSessionFormatted, Icons.Default.Analytics, Modifier.weight(1f))
                }
                ComparisonCard(
                    title = tr("Sesi Volume Tertinggi", "Highest Volume Session"),
                    stat = ComparisonStatUi(
                        valueText = uiState.volumeHighestSessionValue,
                        dateText = uiState.volumeHighestSessionSubtitle,
                        sessionId = uiState.volumeHighestSessionId,
                    ),
                    onClick = { uiState.volumeHighestSessionId?.let(onOpenSessionDetail) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "volume_trend_chart", contentType = "bar_chart") {
            SessionLineChartCard(
                title = tr("Volume per Sesi", "Volume per Session"),
                rangeLabel = uiState.activeTabDateFilter.rangeSubtitle(appLanguage),
                points = uiState.volumeSessionPoints,
                emptyMessage = tr("Belum ada set bervolume pada rentang tanggal ini.", "No volume-generating sets recorded in this date range."),
                onOpenPointDetail = onOpenSessionDetail,
                yAxisMaxLabel = uiState.volumeYAxisMax,
                yAxisMinLabel = uiState.volumeYAxisMin,
                trendSummary = uiState.volumeTrendSummary,
            )
        }

        if (uiState.volumeExerciseBreakdown.isNotEmpty()) {
            item(key = "volume_breakdown_card", contentType = "volume_breakdown") {
                val extendedColors = LocalGymTrackerColors.current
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
                            text = tr("Volume per Exercise", "Volume by Exercise"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        uiState.volumeExerciseBreakdown.forEach { rank ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = rank.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${rank.volumeFormatted} (${rank.sharePercentText})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(extendedColors.surfaceAlt),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(rank.shareFraction.coerceIn(0.03f, 1f))
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                }
                                Text(
                                    text = rank.sessionCountLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalRecordsTabContent(
    uiState: AnalyticsUiState,
    onOpenPrDetail: (String) -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "pr_caption", contentType = "pr_caption") {
            Text(
                text = tr(
                    "Rekor terbaik sepanjang masa per exercise. Ketuk rekor mana saja untuk melihat riwayat peningkatannya.",
                    "All-time best records per exercise. Tap any record to see its progression history.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (uiState.prGroups.isEmpty()) {
            item(key = "pr_empty", contentType = "pr_empty") {
                EmptyStateCard(
                    icon = Icons.Default.EmojiEvents,
                    title = tr("Belum ada Personal Records", "No Personal Records yet"),
                    description = tr(
                        "Catat set dengan beban, repetisi, volume, atau durasi untuk mulai membangun Personal Records Anda.",
                        "Log sets with weight, reps, volume, or duration to build your Personal Records.",
                    ),
                )
            }
        } else {
            items(
                items = uiState.prGroups,
                key = { it.exerciseId },
                contentType = { "pr_group_card" },
            ) { group ->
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
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = group.exerciseDisplayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        group.records.forEach { record ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenPrDetail(record.id) }
                                    .padding(vertical = 6.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = extendedColors.prGold,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = record.recordLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (record.isNew) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    CompactChip(
                                        text = tr("Baru", "New"),
                                        containerColor = extendedColors.prContainer,
                                        contentColor = extendedColors.prGold,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = record.valueText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = record.dateText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrDetailSheetContent(
    pr: PersonalRecordRowUi,
    onOpenSession: (String) -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = extendedColors.prGold,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pr.exerciseDisplayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = pr.recordLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = extendedColors.prContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, extendedColors.prGold),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = pr.valueText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${pr.fullDateText} · ${pr.sourcePlanName}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = pr.contextSummary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Button(
            onClick = { onOpenSession(pr.sourceSessionId) },
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Lihat Detail Latihan", "View Workout Detail"))
        }

        Text(
            text = tr("Riwayat Progres (${pr.progressionHistory.size})", "Progression History (${pr.progressionHistory.size})"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = pr.progressionHistory,
                key = { "${it.sessionId}_${it.valueText}" },
                contentType = { "pr_history_row" },
            ) { entry ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSession(entry.sessionId) },
                    shape = MaterialTheme.shapes.small,
                    color = extendedColors.surfaceAlt,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = entry.valueText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (!entry.deltaText.isNullOrBlank()) {
                                    CompactChip(
                                        text = entry.deltaText,
                                        containerColor = extendedColors.successContainer,
                                        contentColor = extendedColors.success,
                                    )
                                }
                            }
                            Text(
                                text = "${entry.dateText} · ${entry.planName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = entry.contextSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = tr("Buka latihan", "Open workout"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun ExerciseSelectorDropdown(
    options: List<HistoryFilterOption>,
    selectedLabel: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = options.isNotEmpty()) { expanded = true },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = tr("Pilih exercise", "Select exercise"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(0.9f),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onSelect(option.key)
                    },
                )
            }
        }
    }
}

@Composable
private fun AnalyticsStatCard(
    label: String,
    value: String,
    icon: ImageVector? = null,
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.tabularNumerals(),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComparisonCard(
    title: String,
    stat: ComparisonStatUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.then(
            if (stat.sessionId != null) Modifier.clickable(onClick = onClick) else Modifier,
        ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stat.valueText,
                style = MaterialTheme.typography.titleLarge.tabularNumerals(),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stat.dateText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnalyticsCustomDateRangeDialog(
    currentFilter: AnalyticsDateFilter,
    onApply: (LocalDate?, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    val startMs = currentFilter.customStart?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val endMs = currentFilter.customEnd?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = startMs,
        initialSelectedEndDateMillis = endMs,
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = {
                    val start = state.selectedStartDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    val end = state.selectedEndDateMillis?.let {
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
            TextButton(onClick = onDismiss) {
                Text(tr("Batal", "Cancel"))
            }
        },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    text = tr("Rentang Tanggal Kustom", "Custom Date Range"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            modifier = Modifier.height(460.dp),
        )
    }
}
