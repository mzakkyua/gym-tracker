package com.cycoel.gymtracker.feature.calendar

import com.cycoel.gymtracker.domain.history.CalendarDayCell
import com.cycoel.gymtracker.domain.history.PendingUndoDeletion
import java.time.LocalDate
import java.time.YearMonth

data class CalendarDaySessionUi(
    val sessionId: String,
    val planName: String,
    val subtitle: String,
    val prCount: Int,
)

data class CalendarUiState(
    val isLoading: Boolean = true,
    val displayedMonth: YearMonth = YearMonth.now(),
    val monthYearLabel: String = "",
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate? = null,
    val cells: List<CalendarDayCell> = emptyList(),
    val showDayBottomSheet: Boolean = false,
    val selectedDateHeader: String = "",
    val selectedDateSessions: List<CalendarDaySessionUi> = emptyList(),
    val showMonthYearPicker: Boolean = false,
    val pendingUndo: PendingUndoDeletion? = null,
)
