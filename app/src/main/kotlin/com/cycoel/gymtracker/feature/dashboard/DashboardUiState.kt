package com.cycoel.gymtracker.feature.dashboard

import com.cycoel.gymtracker.domain.analytics.DashboardPeriod
import com.cycoel.gymtracker.domain.analytics.DashboardWeekDay

data class DashboardRecentWorkoutUi(
    val sessionId: String,
    val planName: String,
    val subtitle: String,
    val prCount: Int,
)

data class DashboardUiState(
    val isLoading: Boolean = true,
    val selectedPeriod: DashboardPeriod = DashboardPeriod.THIS_MONTH,
    val workoutCount: Int = 0,
    val frequencyLabel: String = "—",
    val totalSets: Int = 0,
    val totalRepsFormatted: String = "0",
    val totalVolumeFormatted: String = "0 kg",
    val avgDurationFormatted: String = "—",
    val weekDays: List<DashboardWeekDay> = emptyList(),
    val recentWorkout: DashboardRecentWorkoutUi? = null,
)

fun DashboardPeriod.displayLabel(): String = when (this) {
    DashboardPeriod.ALL_TIME -> "All-Time"
    DashboardPeriod.THIS_WEEK -> "This Week"
    DashboardPeriod.THIS_MONTH -> "This Month"
    DashboardPeriod.THIS_YEAR -> "This Year"
}
