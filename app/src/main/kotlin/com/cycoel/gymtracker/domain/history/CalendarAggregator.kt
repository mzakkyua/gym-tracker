package com.cycoel.gymtracker.domain.history

import com.cycoel.gymtracker.domain.model.WorkoutSession
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

data class CalendarDayCell(
    val date: LocalDate,
    val isInCurrentMonth: Boolean,
    val isToday: Boolean,
    val isSelected: Boolean,
    val sessionCount: Int,
)

data class CalendarMonthGrid(
    val yearMonth: YearMonth,
    val cells: List<CalendarDayCell>,
    val sessionsByDate: Map<LocalDate, List<WorkoutSession>>,
)

/**
 * Pure domain Calendar aggregator (PRD §5.10, §5.11, §7).
 * Uses Monday-first weeks (`Mon`..`Sun`) matching the Indonesian locale recommendation and Figma Screen 4.
 */
object CalendarAggregator {

    fun groupSessionsByLocalDate(
        sessions: List<WorkoutSession>,
    ): Map<LocalDate, List<WorkoutSession>> =
        sessions
            .groupBy { HistoryDateTimeValidator.resolveSessionLocalDate(it) }
            .mapValues { (_, list) ->
                list.sortedWith(
                    compareByDescending<WorkoutSession> { it.startedAtEpochMs }
                        .thenByDescending { it.savedAtEpochMs },
                )
            }

    fun buildMonthGrid(
        yearMonth: YearMonth,
        sessions: List<WorkoutSession>,
        today: LocalDate,
        selectedDate: LocalDate?,
    ): CalendarMonthGrid {
        val sessionsByDate = groupSessionsByLocalDate(sessions)

        val firstOfMonth = yearMonth.atDay(1)
        val leadingOffset = firstOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value // 0..6
        val gridStart = firstOfMonth.minusDays(leadingOffset.toLong())

        val lastOfMonth = yearMonth.atEndOfMonth()
        val trailingOffset = DayOfWeek.SUNDAY.value - lastOfMonth.dayOfWeek.value // 0..6
        val gridEnd = lastOfMonth.plusDays(trailingOffset.toLong())

        val cells = mutableListOf<CalendarDayCell>()
        var cursor = gridStart
        while (!cursor.isAfter(gridEnd)) {
            val count = sessionsByDate[cursor]?.size ?: 0
            cells += CalendarDayCell(
                date = cursor,
                isInCurrentMonth = cursor.month == yearMonth.month && cursor.year == yearMonth.year,
                isToday = cursor == today,
                isSelected = cursor == selectedDate,
                sessionCount = count,
            )
            cursor = cursor.plusDays(1)
        }

        return CalendarMonthGrid(
            yearMonth = yearMonth,
            cells = cells,
            sessionsByDate = sessionsByDate,
        )
    }
}
