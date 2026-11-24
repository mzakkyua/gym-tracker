package com.cycoel.gymtracker.domain.analytics

import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class DashboardPeriod {
    ALL_TIME,
    THIS_WEEK,
    THIS_MONTH,
    THIS_YEAR,
}

data class DashboardWeekDay(
    val date: LocalDate,
    val dayOfMonth: Int,
    val shortLabel: String,
    val isToday: Boolean,
    val sessionCount: Int,
) {
    val hasWorkout: Boolean get() = sessionCount > 0
}

data class RecentWorkoutSummary(
    val sessionId: String,
    val planName: String,
    val date: LocalDate,
    val activeDurationSeconds: Long,
    val totalVolumeMgReps: Long,
    val exerciseCount: Int,
    val prCount: Int,
)

data class DashboardSummary(
    val period: DashboardPeriod,
    val workoutCount: Int,
    val totalSets: Int,
    val totalReps: Int,
    val totalVolumeMgReps: Long,
    val totalActiveDurationSeconds: Long,
    val averageDurationSeconds: Long,
    val workoutsPerWeek: Double,
    val weekDays: List<DashboardWeekDay>,
    val recentWorkout: RecentWorkoutSummary?,
)

/**
 * Pure domain aggregator for the Balanced Dashboard (PRD §5.11).
 * Uses Monday-first weeks (`Mon`..`Sun`) matching Indonesian locale recommendation & Figma Screen 1.
 */
object DashboardAggregator {

    private val DAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun filterSessionsForPeriod(
        sessions: List<WorkoutSession>,
        period: DashboardPeriod,
        today: LocalDate,
    ): List<WorkoutSession> {
        val startBound: LocalDate? = when (period) {
            DashboardPeriod.ALL_TIME -> null
            DashboardPeriod.THIS_WEEK -> startOfMondayWeek(today)
            DashboardPeriod.THIS_MONTH -> today.withDayOfMonth(1)
            DashboardPeriod.THIS_YEAR -> today.withDayOfYear(1)
        }
        return if (startBound == null) {
            sessions
        } else {
            sessions.filter { session ->
                val date = HistoryDateTimeValidator.resolveSessionLocalDate(session)
                !date.isBefore(startBound) && !date.isAfter(today)
            }
        }
    }

    fun buildSummary(
        allSessions: List<WorkoutSession>,
        period: DashboardPeriod,
        today: LocalDate,
    ): DashboardSummary {
        val periodSessions = filterSessionsForPeriod(allSessions, period, today)
        val workoutCount = periodSessions.size
        val totalSets = periodSessions.sumOf { WorkoutCalculations.calculateSessionTotalValidSets(it) }
        val totalReps = periodSessions.sumOf { WorkoutCalculations.calculateSessionTotalReps(it) }
        val totalVolume = periodSessions.sumOf { WorkoutCalculations.calculateSessionVolumeMgReps(it) }
        val totalDuration = periodSessions.sumOf { it.activeDurationSeconds.coerceAtLeast(0L) }
        val avgDuration = if (workoutCount > 0) totalDuration / workoutCount else 0L

        val spanDays = computePeriodSpanDays(periodSessions, period, today)
        val weeks = (spanDays.toDouble() / 7.0).coerceAtLeast(1.0)
        val workoutsPerWeek = if (workoutCount > 0) workoutCount.toDouble() / weeks else 0.0

        // Current Monday–Sunday activity week strip
        val weekStart = startOfMondayWeek(today)
        val countByDate = allSessions
            .groupingBy { HistoryDateTimeValidator.resolveSessionLocalDate(it) }
            .eachCount()

        val weekDays = (0L..6L).map { offset ->
            val date = weekStart.plusDays(offset)
            DashboardWeekDay(
                date = date,
                dayOfMonth = date.dayOfMonth,
                shortLabel = DAY_LABELS[offset.toInt()],
                isToday = date == today,
                sessionCount = countByDate[date] ?: 0,
            )
        }

        // Most recent saved workout overall
        val latest = allSessions.maxWithOrNull(
            compareBy<WorkoutSession> { it.startedAtEpochMs }.thenBy { it.savedAtEpochMs },
        )
        val prHighlights = if (latest != null) {
            PersonalRecordCalculator.computeHighlightsBySession(allSessions)[latest.id].orEmpty()
        } else {
            emptyList()
        }

        val recentWorkout = latest?.let { session ->
            RecentWorkoutSummary(
                sessionId = session.id,
                planName = session.planNameSnapshot,
                date = HistoryDateTimeValidator.resolveSessionLocalDate(session),
                activeDurationSeconds = session.activeDurationSeconds,
                totalVolumeMgReps = WorkoutCalculations.calculateSessionVolumeMgReps(session),
                exerciseCount = session.exercises.size,
                prCount = prHighlights.size,
            )
        }

        return DashboardSummary(
            period = period,
            workoutCount = workoutCount,
            totalSets = totalSets,
            totalReps = totalReps,
            totalVolumeMgReps = totalVolume,
            totalActiveDurationSeconds = totalDuration,
            averageDurationSeconds = avgDuration,
            workoutsPerWeek = workoutsPerWeek,
            weekDays = weekDays,
            recentWorkout = recentWorkout,
        )
    }

    fun startOfMondayWeek(date: LocalDate): LocalDate {
        val offset = date.dayOfWeek.value - DayOfWeek.MONDAY.value
        return date.minusDays(offset.toLong())
    }

    private fun computePeriodSpanDays(
        sessions: List<WorkoutSession>,
        period: DashboardPeriod,
        today: LocalDate,
    ): Long = when (period) {
        DashboardPeriod.THIS_WEEK -> 7L
        DashboardPeriod.THIS_MONTH -> ChronoUnit.DAYS.between(today.withDayOfMonth(1), today) + 1L
        DashboardPeriod.THIS_YEAR -> ChronoUnit.DAYS.between(today.withDayOfYear(1), today) + 1L
        DashboardPeriod.ALL_TIME -> {
            val earliest = sessions
                .map { HistoryDateTimeValidator.resolveSessionLocalDate(it) }
                .minOrNull()
                ?: today
            (ChronoUnit.DAYS.between(earliest, today) + 1L).coerceAtLeast(7L)
        }
    }
}
