package com.cycoel.gymtracker.feature.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cycoel.gymtracker.core.ui.theme.tabularNumerals
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.LocalAppLocale
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.domain.history.CalendarDayCell
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.feature.history.UndoDeleteBanner
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle

private val WEEKDAY_HEADERS_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val WEEKDAY_HEADERS_ID = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

/**
 * Interactive monthly Calendar screen matching Figma `3 · History, Calendar & Analytics.png` Screen 4
 * (PRD §5.10).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    onNavigateBack: () -> Unit,
    onOpenSessionDetail: (String) -> Unit,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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
                        text = tr("Kalender", "Calendar"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Kembali", "Back"),
                        )
                    }
                },
                actions = {
                    if (uiState.displayedMonth != YearMonth.from(uiState.today)) {
                        TextButton(onClick = viewModel::onJumpToToday) {
                            Text(tr("Hari ini", "Today"), fontWeight = FontWeight.SemiBold)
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    // Month navigation header: <  November 2026 v  >
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = viewModel::onPreviousMonth) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = tr("Bulan sebelumnya", "Previous month"),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = viewModel::onOpenMonthYearPicker)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = uiState.monthYearLabel,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = tr("Pilih bulan dan tahun", "Pick month and year"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(onClick = viewModel::onNextMonth) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = tr("Bulan berikutnya", "Next month"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Weekday header (Mon..Sun / Sen..Min)
                    val weekdayHeaders = if (LocalAppLanguage.current == AppLanguage.INDONESIAN) {
                        WEEKDAY_HEADERS_ID
                    } else {
                        WEEKDAY_HEADERS_EN
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekdayHeaders.forEach { dayName ->
                            Text(
                                text = dayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Monthly Grid
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        uiState.cells.chunked(7).forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                week.forEach { cell ->
                                    CalendarDayTile(
                                        cell = cell,
                                        onClick = { viewModel.onSelectDate(cell.date) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Helper caption
                    Text(
                        text = tr(
                            "Ketuk tanggal mana saja untuk melihat sesi latihan pada hari tersebut.",
                            "Tap any date to view recorded workouts for that day.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 5-second Undo bar if user deleted a session after navigating from Calendar -> Detail
            val undo = uiState.pendingUndo
            if (undo != null) {
                UndoDeleteBanner(
                    undo = undo,
                    onUndo = viewModel::onUndoDelete,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }

    // Day Sessions Bottom Sheet matching Figma Screen 4
    if (uiState.showDayBottomSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::onDismissDaySheet,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            DaySessionsSheetContent(
                header = uiState.selectedDateHeader,
                sessions = uiState.selectedDateSessions,
                onSelectSession = { sessionId ->
                    viewModel.onDismissDaySheet()
                    onOpenSessionDetail(sessionId)
                },
            )
        }
    }

    // Month & Year Picker Dialog (PRD §5.10)
    if (uiState.showMonthYearPicker) {
        MonthYearPickerDialog(
            current = uiState.displayedMonth,
            onSelect = viewModel::onSelectMonthYear,
            onDismiss = viewModel::onDismissMonthYearPicker,
        )
    }
}

@Composable
private fun CalendarDayTile(
    cell: CalendarDayCell,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activityDesc = when (cell.sessionCount) {
        0 -> tr("tidak ada latihan", "no workouts")
        1 -> tr("1 latihan", "1 workout")
        else -> tr("${cell.sessionCount} latihan", "${cell.sessionCount} workouts")
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .semantics {
                contentDescription = "${cell.date}, $activityDesc"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val circleModifier = when {
            cell.isSelected -> Modifier
                .size(36.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
            cell.isToday -> Modifier
                .size(36.dp)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
            else -> Modifier.size(36.dp)
        }

        val textColor = when {
            cell.isSelected -> MaterialTheme.colorScheme.onPrimary
            cell.isToday -> MaterialTheme.colorScheme.primary
            cell.isInCurrentMonth -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        }

        Box(
            modifier = circleModifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = cell.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium.tabularNumerals(),
                fontWeight = if (cell.isSelected || cell.isToday || cell.sessionCount > 0) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Normal
                },
                color = textColor,
            )
        }

        Spacer(modifier = Modifier.height(3.dp))

        // Activity indicator dots + count when > 2 (PRD §5.10; Figma Screen 4)
        Box(
            modifier = Modifier.height(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (cell.sessionCount > 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val dotColor = if (cell.isInCurrentMonth) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    }
                    val dotCount = cell.sessionCount.coerceAtMost(3)
                    repeat(dotCount) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(dotColor, CircleShape),
                        )
                    }
                    if (cell.sessionCount > 3) {
                        Text(
                            text = "${cell.sessionCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = dotColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DaySessionsSheetContent(
    header: String,
    sessions: List<CalendarDaySessionUi>,
    onSelectSession: (String) -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = header,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(2.dp))

        if (sessions.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = extendedColors.surfaceAlt,
            ) {
                Text(
                    text = tr("Tidak ada latihan tercatat pada tanggal ini.", "No workouts recorded on this date."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp, horizontal = 16.dp),
                )
            }
        } else {
            sessions.forEach { session ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSession(session.sessionId) },
                    shape = MaterialTheme.shapes.medium,
                    color = extendedColors.surfaceAlt,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = session.planName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (session.prCount > 0) {
                                    CompactChip(
                                        text = "${session.prCount} PR",
                                        containerColor = extendedColors.prContainer,
                                        contentColor = extendedColors.prGold,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = session.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = tr("Buka ${session.planName}", "Open ${session.planName}"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun MonthYearPickerDialog(
    current: YearMonth,
    onSelect: (YearMonth) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedYear by rememberSaveable(current.year, current.monthValue) { mutableIntStateOf(current.year) }
    var selectedMonth by rememberSaveable(current.year, current.monthValue) { mutableIntStateOf(current.monthValue) }
    val appLocale = LocalAppLocale.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = tr("Pilih Bulan & Tahun", "Select Month & Year"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { selectedYear-- }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = tr("Tahun sebelumnya", "Previous year"),
                        )
                    }
                    Text(
                        text = selectedYear.toString(),
                        style = MaterialTheme.typography.titleLarge.tabularNumerals(),
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = { selectedYear++ }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = tr("Tahun berikutnya", "Next year"),
                        )
                    }
                }

                Month.entries.chunked(3).forEach { rowMonths ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowMonths.forEach { month ->
                            val isSelected = month.value == selectedMonth
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedMonth = month.value },
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                ),
                            ) {
                                Text(
                                    text = month.getDisplayName(TextStyle.SHORT, appLocale),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelect(YearMonth.of(selectedYear, selectedMonth)) },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(tr("Pilih", "Select"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Batal", "Cancel"))
            }
        },
    )
}
