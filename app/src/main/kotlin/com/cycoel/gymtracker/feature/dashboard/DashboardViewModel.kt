package com.cycoel.gymtracker.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.DispatcherProvider
import com.cycoel.gymtracker.core.common.flowOnIfNotNull
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.analytics.DashboardAggregator
import com.cycoel.gymtracker.domain.analytics.DashboardPeriod
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.NumberFormat
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class DashboardViewModel private constructor(
    workoutSessionRepository: WorkoutSessionRepository,
    preferencesRepository: PreferencesRepository,
    deletionCoordinator: PendingSessionDeletionCoordinator,
    private val clockProvider: ClockProvider,
    computeDispatcher: CoroutineDispatcher?,
) : ViewModel() {

    @Inject
    constructor(
        workoutSessionRepository: WorkoutSessionRepository,
        preferencesRepository: PreferencesRepository,
        deletionCoordinator: PendingSessionDeletionCoordinator,
        clockProvider: ClockProvider,
        dispatchers: DispatcherProvider,
    ) : this(
        workoutSessionRepository = workoutSessionRepository,
        preferencesRepository = preferencesRepository,
        deletionCoordinator = deletionCoordinator,
        clockProvider = clockProvider,
        computeDispatcher = dispatchers.default,
    )

    constructor(
        workoutSessionRepository: WorkoutSessionRepository,
        preferencesRepository: PreferencesRepository,
        deletionCoordinator: PendingSessionDeletionCoordinator,
        clockProvider: ClockProvider,
    ) : this(
        workoutSessionRepository = workoutSessionRepository,
        preferencesRepository = preferencesRepository,
        deletionCoordinator = deletionCoordinator,
        clockProvider = clockProvider,
        computeDispatcher = null,
    )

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

        val locale = AppLocaleManager.javaLocale(prefs.language)
        val recentDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", locale)
        val numberFmt = NumberFormat.getIntegerInstance(Locale.US)
        val recentUi = summary.recentWorkout?.let { recent ->
            val dateText = recent.date.format(recentDateFormatter)
            val durText = AppLocaleManager.formatMinutesDuration(recent.activeDurationSeconds, prefs.language)
            val volText = WorkoutCalculations.formatVolume(recent.totalVolumeMgReps, prefs.weightUnit)
            val exLabel = AppLocaleManager.pick(
                prefs.language,
                "${recent.exerciseCount} exercise",
                if (recent.exerciseCount == 1) "1 exercise" else "${recent.exerciseCount} exercises",
            )
            DashboardRecentWorkoutUi(
                sessionId = recent.sessionId,
                planName = recent.planName,
                subtitle = "$dateText · $durText · $volText · $exLabel",
                prCount = recent.prCount,
            )
        }

        val freqUnit = AppLocaleManager.pick(prefs.language, "/minggu", "/wk")
        val freqFormatted = String.format(Locale.US, "%.1f%s", summary.workoutsPerWeek, freqUnit)

        DashboardUiState(
            isLoading = false,
            selectedPeriod = period,
            workoutCount = summary.workoutCount,
            frequencyLabel = freqFormatted,
            totalSets = summary.totalSets,
            totalRepsFormatted = numberFmt.format(summary.totalReps),
            totalVolumeFormatted = WorkoutCalculations.formatVolume(summary.totalVolumeMgReps, prefs.weightUnit),
            avgDurationFormatted = if (summary.workoutCount > 0) {
                AppLocaleManager.formatMinutesDuration(summary.averageDurationSeconds, prefs.language)
            } else {
                AppLocaleManager.pick(prefs.language, "0 mnt", "0 min")
            },
            weekDays = summary.weekDays,
            recentWorkout = recentUi,
        )
    }.flowOnIfNotNull(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState(isLoading = true),
    )

    fun onSelectPeriod(period: DashboardPeriod) {
        selectedPeriodFlow.value = period
    }
}
