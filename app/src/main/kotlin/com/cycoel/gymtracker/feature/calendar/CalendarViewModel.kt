package com.cycoel.gymtracker.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.history.CalendarAggregator
import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import com.cycoel.gymtracker.feature.history.HistoryViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@HiltViewModel
class CalendarViewModel @Inject constructor(
    workoutSessionRepository: WorkoutSessionRepository,
    preferencesRepository: PreferencesRepository,
    private val deletionCoordinator: PendingSessionDeletionCoordinator,
    private val clockProvider: ClockProvider,
) : ViewModel() {

    private fun currentLocalToday(): LocalDate =
        Instant.ofEpochMilli(clockProvider.nowEpochMs())
            .atZone(clockProvider.currentZoneId())
            .toLocalDate()

    private data class CalendarControlState(
        val displayedMonth: YearMonth,
        val selectedDate: LocalDate? = null,
        val showDayBottomSheet: Boolean = false,
        val showMonthYearPicker: Boolean = false,
    )

    private val controlState = MutableStateFlow(
        CalendarControlState(displayedMonth = YearMonth.from(currentLocalToday())),
    )

    val uiState: StateFlow<CalendarUiState> = combine(
        workoutSessionRepository.observeAll(),
        preferencesRepository.preferences,
        deletionCoordinator.state,
        controlState,
    ) { allSessions, prefs, deletionState, controls ->
        val today = currentLocalToday()
        val visibleSessions = allSessions.filterNot { it.id in deletionState.pendingSessionIds }
        val prHighlightsBySession = PersonalRecordCalculator.computeHighlightsBySession(visibleSessions)

        val grid = CalendarAggregator.buildMonthGrid(
            yearMonth = controls.displayedMonth,
            sessions = visibleSessions,
            today = today,
            selectedDate = controls.selectedDate,
        )

        val locale = AppLocaleManager.javaLocale(prefs.language)
        val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
        val selectedDateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", locale)
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)

        val selectedDate = controls.selectedDate
        val daySessions = selectedDate?.let { grid.sessionsByDate[it].orEmpty() }.orEmpty()
        val daySessionItems = daySessions.map { session ->
            val zone = HistoryDateTimeValidator.resolveSessionZoneId(session)
            val startTime = Instant.ofEpochMilli(session.startedAtEpochMs)
                .atZone(zone)
                .format(timeFormatter)
            val durationText = AppLocaleManager.formatMinutesDuration(session.activeDurationSeconds, prefs.language)
            val volumeText = WorkoutCalculations.formatVolume(
                WorkoutCalculations.calculateSessionVolumeMgReps(session),
                prefs.weightUnit,
            )
            CalendarDaySessionUi(
                sessionId = session.id,
                planName = session.planNameSnapshot,
                subtitle = "$startTime · $durationText · $volumeText",
                prCount = prHighlightsBySession[session.id]?.size ?: 0,
            )
        }

        val headerText = if (selectedDate != null) {
            val countLabel = when (daySessionItems.size) {
                0 -> AppLocaleManager.pick(prefs.language, "Tidak ada latihan", "No workouts")
                1 -> AppLocaleManager.pick(prefs.language, "1 latihan", "1 workout")
                else -> AppLocaleManager.pick(prefs.language, "${daySessionItems.size} latihan", "${daySessionItems.size} workouts")
            }
            "${selectedDate.format(selectedDateFormatter)} · $countLabel"
        } else {
            ""
        }

        CalendarUiState(
            isLoading = false,
            displayedMonth = controls.displayedMonth,
            monthYearLabel = controls.displayedMonth.format(monthYearFormatter),
            today = today,
            selectedDate = selectedDate,
            cells = grid.cells,
            showDayBottomSheet = controls.showDayBottomSheet && selectedDate != null,
            selectedDateHeader = headerText,
            selectedDateSessions = daySessionItems,
            showMonthYearPicker = controls.showMonthYearPicker,
            pendingUndo = deletionState.activeUndo,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CalendarUiState(
            isLoading = true,
            displayedMonth = YearMonth.from(currentLocalToday()),
            today = currentLocalToday(),
        ),
    )

    fun onPreviousMonth() {
        controlState.update { it.copy(displayedMonth = it.displayedMonth.minusMonths(1)) }
    }

    fun onNextMonth() {
        controlState.update { it.copy(displayedMonth = it.displayedMonth.plusMonths(1)) }
    }

    fun onJumpToToday() {
        val today = currentLocalToday()
        controlState.update {
            it.copy(
                displayedMonth = YearMonth.from(today),
                selectedDate = today,
            )
        }
    }

    fun onOpenMonthYearPicker() {
        controlState.update { it.copy(showMonthYearPicker = true) }
    }

    fun onDismissMonthYearPicker() {
        controlState.update { it.copy(showMonthYearPicker = false) }
    }

    fun onSelectMonthYear(yearMonth: YearMonth) {
        controlState.update {
            it.copy(
                displayedMonth = yearMonth,
                showMonthYearPicker = false,
            )
        }
    }

    fun onSelectDate(date: LocalDate) {
        controlState.update {
            it.copy(
                displayedMonth = YearMonth.from(date),
                selectedDate = date,
                showDayBottomSheet = true,
            )
        }
    }

    fun onDismissDaySheet() {
        controlState.update { it.copy(showDayBottomSheet = false) }
    }

    fun onUndoDelete() {
        deletionCoordinator.undoDelete()
    }
}
