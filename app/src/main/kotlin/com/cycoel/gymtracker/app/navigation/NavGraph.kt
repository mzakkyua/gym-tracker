package com.cycoel.gymtracker.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.cycoel.gymtracker.feature.analytics.AnalyticsScreen
import com.cycoel.gymtracker.feature.dashboard.DashboardScreen
import com.cycoel.gymtracker.feature.history.HistoryScreen
import com.cycoel.gymtracker.feature.workout.WorkoutScreen

// ─────────────────────────────────────────────────────────────────────────────
// GymTrackerNavGraph
//
// Milestone 0: 4 top-level placeholder destinations.
// Future milestones will add nested routes (e.g., exercise detail, plan builder,
// workout session, history detail, settings) as composable {} entries here.
//
// Navigation locked during active workout is enforced at the app scaffold level
// (GymTrackerApp.kt) — this NavGraph itself does not enforce it.
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun GymTrackerNavGraph(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController    = navController,
        startDestination = TopLevelDestination.DASHBOARD.route,
        modifier         = modifier,
    ) {
        composable(route = TopLevelDestination.DASHBOARD.route) {
            DashboardScreen()
        }
        composable(route = TopLevelDestination.WORKOUT.route) {
            WorkoutScreen()
        }
        composable(route = TopLevelDestination.HISTORY.route) {
            HistoryScreen()
        }
        composable(route = TopLevelDestination.ANALYTICS.route) {
            AnalyticsScreen()
        }
    }
}
