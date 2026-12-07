package com.cycoel.gymtracker.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.CompactChip
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.core.ui.theme.tabularNumerals
import com.cycoel.gymtracker.domain.analytics.DashboardPeriod
import com.cycoel.gymtracker.domain.analytics.DashboardWeekDay
import com.cycoel.gymtracker.feature.session.AppSessionUiState

/**
 * Balanced Dashboard matching Figma `1 · Dashboard & Master Data.png` Screen 1
 * and `4 · Settings, Data Management & Onboarding.png` Screen 7 (PRD §4.1, §5.11).
 *
 * Hosts:
 * - Start Workout / Resume Workout hero card
 * - Period selector (All-Time, This Week, This Month, This Year)
 * - 2×2 KPI summary cards (Workouts + frequency, Total Sets, Total Reps, Volume + avg duration)
 * - Activity Calendar weekly strip preview (`View calendar` -> full CalendarScreen)
 * - Recent Workout card (opens WorkoutDetailScreen)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    sessionState: AppSessionUiState = AppSessionUiState(),
    onStartWorkoutClick: () -> Unit = {},
    onResumeWorkoutClick: () -> Unit = {},
    onOpenCalendarClick: () -> Unit = {},
    onOpenSessionDetail: (String) -> Unit = {},
    onOpenSettingsClick: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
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
                        text = "Dashboard",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = onOpenSettingsClick) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Settings",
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 10.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Start / Resume Workout Hero Card
            item(key = "hero_card", contentType = "hero_card") {
                StartResumeHeroCard(
                    sessionState = sessionState,
                    onStartWorkoutClick = onStartWorkoutClick,
                    onResumeWorkoutClick = onResumeWorkoutClick,
                )
            }

            // 2. Period Selector Chips (All-Time, This Week, This Month, This Year)
            item(key = "period_selector", contentType = "period_selector") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    DashboardPeriod.entries.forEach { period ->
                        val periodLabel = when (period) {
                            DashboardPeriod.ALL_TIME -> tr("Semua", "All-Time")
                            DashboardPeriod.THIS_WEEK -> tr("Minggu ini", "This Week")
                            DashboardPeriod.THIS_MONTH -> tr("Bulan ini", "This Month")
                            DashboardPeriod.THIS_YEAR -> tr("Tahun ini", "This Year")
                        }
                        GymTrackerFilterChip(
                            selected = uiState.selectedPeriod == period,
                            label = periodLabel,
                            onClick = { viewModel.onSelectPeriod(period) },
                        )
                    }
                }
            }

            // 3. 2x2 Balanced Summary KPI Cards (Workouts, Total Sets, Total Reps, Volume + frequency & avg duration)
            item(key = "kpi_grid", contentType = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DashboardKpiCard(
                            icon = Icons.Default.FitnessCenter,
                            label = tr("Workout", "Workouts"),
                            value = uiState.workoutCount.toString(),
                            footnote = "${uiState.frequencyLabel} · ${tr("~", "avg ")}${uiState.avgDurationFormatted}",
                            modifier = Modifier.weight(1f),
                        )
                        DashboardKpiCard(
                            icon = Icons.Default.CheckCircle,
                            label = tr("Total Set", "Total Sets"),
                            value = uiState.totalSets.toString(),
                            footnote = tr("Set valid selesai", "Valid completed sets"),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DashboardKpiCard(
                            icon = Icons.Default.Repeat,
                            label = "Total Reps",
                            value = uiState.totalRepsFormatted,
                            footnote = tr("Semua set repetisi", "Across all rep sets"),
                            modifier = Modifier.weight(1f),
                        )
                        DashboardKpiCard(
                            icon = Icons.Default.Scale,
                            label = "Volume",
                            value = uiState.totalVolumeFormatted,
                            footnote = tr("Set beban & +beban", "Weighted & added load"),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 4. Activity Calendar Weekly Strip Preview (Figma Screen 1)
            item(key = "activity_calendar_preview", contentType = "activity_calendar_preview") {
                ActivityCalendarPreviewCard(
                    weekDays = uiState.weekDays,
                    onViewCalendarClick = onOpenCalendarClick,
                )
            }

            // 5. Recent Workout Card
            item(key = "recent_workout", contentType = "recent_workout") {
                RecentWorkoutCard(
                    recent = uiState.recentWorkout,
                    onOpenDetail = onOpenSessionDetail,
                )
            }
        }
    }
}

@Composable
private fun StartResumeHeroCard(
    sessionState: AppSessionUiState,
    onStartWorkoutClick: () -> Unit,
    onResumeWorkoutClick: () -> Unit,
) {
    val heroStart = MaterialTheme.colorScheme.primary
    val heroEnd = LocalGymTrackerColors.current.heroEnd

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium, // 16dp
        colors = CardDefaults.cardColors(
            containerColor = heroStart,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val brush = Brush.linearGradient(
                        colors = listOf(heroStart, heroEnd),
                    )
                    onDrawBehind {
                        drawRect(brush = brush)
                    }
                }
                .padding(18.dp),
        ) {
            if (sessionState.hasDraft) {
                Text(
                    text = tr("Latihan sedang berlangsung", "Workout in progress"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tr(
                        "${sessionState.draftPlanName} · ${sessionState.draftCompletedExerciseCount} dari ${sessionState.draftTotalExerciseCount} exercise · draft tersimpan",
                        "${sessionState.draftPlanName} · ${sessionState.draftCompletedExerciseCount} of ${sessionState.draftTotalExerciseCount} exercises · draft saved",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onResumeWorkoutClick,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("Lanjutkan Latihan", "Resume Workout"),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Text(
                    text = tr("Siap latihan hari ini?", "Ready to train today?"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tr("Pilih Workout Plan untuk memulai sesi.", "Choose a Workout Plan to start your session."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onStartWorkoutClick,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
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

@Composable
private fun DashboardKpiCard(
    icon: ImageVector,
    label: String,
    value: String,
    footnote: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium, // 16dp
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
                style = MaterialTheme.typography.headlineSmall.tabularNumerals(),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = footnote,
                style = MaterialTheme.typography.labelSmall.tabularNumerals(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActivityCalendarPreviewCard(
    weekDays: List<DashboardWeekDay>,
    onViewCalendarClick: () -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onViewCalendarClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Kalender Aktivitas", "Activity Calendar"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = tr("Lihat kalender", "View calendar"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val appLanguage = LocalAppLanguage.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                weekDays.forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = AppLocaleManager.weekdayShortLabel(day.date.dayOfWeek, appLanguage),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val circleMod = when {
                            day.hasWorkout -> Modifier
                                .size(34.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                            day.isToday -> Modifier
                                .size(34.dp)
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            else -> Modifier
                                .size(34.dp)
                                .background(extendedColors.surfaceAlt, CircleShape)
                        }
                        Box(
                            modifier = circleMod,
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = day.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium.tabularNumerals(),
                                fontWeight = if (day.hasWorkout || day.isToday) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Medium
                                },
                                color = when {
                                    day.hasWorkout -> MaterialTheme.colorScheme.onPrimary
                                    day.isToday -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentWorkoutCard(
    recent: DashboardRecentWorkoutUi?,
    onOpenDetail: (String) -> Unit,
) {
    val extendedColors = LocalGymTrackerColors.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (recent != null) Modifier.clickable { onOpenDetail(recent.sessionId) } else Modifier,
            ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Latihan Terakhir", "Recent Workout"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (recent != null && recent.prCount > 0) {
                    CompactChip(
                        text = tr("${recent.prCount} PR baru", if (recent.prCount == 1) "1 new PR" else "${recent.prCount} new PR"),
                        containerColor = extendedColors.prContainer,
                        contentColor = extendedColors.prGold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (recent == null) {
                Text(
                    text = tr("Belum ada latihan tercatat", "No workouts recorded yet"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tr(
                        "Mulai Workout Plan di atas untuk melihat ringkasan latihan terakhir Anda di sini.",
                        "Start a workout plan above to see your recent training summary here.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = recent.planName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = recent.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
