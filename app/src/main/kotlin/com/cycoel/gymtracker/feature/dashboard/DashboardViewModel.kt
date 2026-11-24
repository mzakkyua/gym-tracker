package com.cycoel.gymtracker.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.analytics.DashboardAggregator
import com.cycoel.gymtracker.domain.analytics.DashboardPeriod
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import com.cycoel.gymtracker.feature.history.HistoryViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.NumberFormat
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class DashboardViewModel @Inject constructor(
    workoutSessionRepository: WorkoutSessionRepository,
    preferencesRepository: PreferencesRepository,
    deletionCoordinator: PendingSessionDeletionCoordinator,
    private val clockProvider: ClockProvider,
) : ViewModel() {

    private val selectedPeriodFlow = MutableStateFlow(DashboardPeriod.THIS_MONTH)

    val uiState: StateFlow<DashboardUiState> = combine(
        workoutSessionRepository.observeAll(),
        preferencesRepository.preferences,
        deletionCoordinator.state,
        selectedPeriodFlow,
    ) { allSessions, prefs, deletionState, period ->
        val visibleSessions = allSessions.filterNot { it.id in deletionState.pendingSessionIds }
        val today = Instant.ofEpochMilli(clockProvider.nowEpochMs())
            .atZone(clockProvider.currentZoneId())
            .toLocalDate()

        val summary = DashboardAggregator.buildSummary(
            allSessions = visibleSessions,
            period = period,
            today = today,
        )

        val numberFmt = NumberFormat.getIntegerInstance(Locale.US)
        val recentUi = summary.recentWorkout?.let { recent ->
            val dateText = recent.date.format(RECENT_DATE_FORMATTER)
            val durText = HistoryViewModel.formatMinutesDuration(recent.activeDurationSeconds)
            val volText = WorkoutCalculations.formatVolume(recent.totalVolumeMgReps, prefs.weightUnit)
            val exLabel = if (recent.exerciseCount == 1) "1 exercise" else "${recent.exerciseCount} exercises"
            DashboardRecentWorkoutUi(
                sessionId = recent.sessionId,
                planName = recent.planName,
                subtitle = "$dateText · $durText · $volText · $exLabel",
                prCount = recent.prCount,
            )
        }

        val freqFormatted = String.format(Locale.US, "%.1f / wk", summary.workoutsPerWeek)

        DashboardUiState(
            isLoading = false,
            selectedPeriod = period,
            workoutCount = summary.workoutCount,
            frequencyLabel = freqFormatted,
            totalSets = summary.totalSets,
            totalRepsFormatted = numberFmt.format(summary.totalReps),
            totalVolumeFormatted = WorkoutCalculations.formatVolume(summary.totalVolumeMgReps, prefs.weightUnit),
            avgDurationFormatted = if (summary.workoutCount > 0) {
                HistoryViewModel.formatMinutesDuration(summary.averageDurationSeconds)
            } else {
                "0 min"
            },
            weekDays = summary.weekDays,
            recentWorkout = recentUi,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState(isLoading = true),
    )

    fun onSelectPeriod(period: DashboardPeriod) {
        selectedPeriodFlow.value = period
    }

    companion object {
        private val RECENT_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
    }
}
