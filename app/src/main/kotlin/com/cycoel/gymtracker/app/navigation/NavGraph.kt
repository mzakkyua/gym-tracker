package com.cycoel.gymtracker.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.cycoel.gymtracker.feature.analytics.AnalyticsScreen
import com.cycoel.gymtracker.feature.dashboard.DashboardScreen
import com.cycoel.gymtracker.feature.history.HistoryScreen
import com.cycoel.gymtracker.feature.plans.PlanBuilderScreen
import com.cycoel.gymtracker.feature.plans.PlanBuilderViewModel
import com.cycoel.gymtracker.feature.workout.WorkoutScreen

object GymTrackerRoutes {
    const val PLAN_BUILDER_CREATE = "plan_builder"
    const val PLAN_BUILDER_EDIT_PATTERN = "plan_builder/{${PlanBuilderViewModel.ARG_PLAN_ID}}"

    fun planBuilderEdit(planId: String): String = "plan_builder/$planId"
}

@Composable
fun GymTrackerNavGraph(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = TopLevelDestination.DASHBOARD.route,
        modifier = modifier,
    ) {
        composable(route = TopLevelDestination.DASHBOARD.route) {
            DashboardScreen()
        }
        composable(route = TopLevelDestination.WORKOUT.route) {
            WorkoutScreen(
                onCreatePlan = {
                    navController.navigate(GymTrackerRoutes.PLAN_BUILDER_CREATE)
                },
                onEditPlan = { planId ->
                    navController.navigate(GymTrackerRoutes.planBuilderEdit(planId))
                },
            )
        }
        composable(route = GymTrackerRoutes.PLAN_BUILDER_CREATE) {
            PlanBuilderScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(
            route = GymTrackerRoutes.PLAN_BUILDER_EDIT_PATTERN,
            arguments = listOf(
                navArgument(PlanBuilderViewModel.ARG_PLAN_ID) {
                    type = NavType.StringType
                },
            ),
        ) {
            PlanBuilderScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(route = TopLevelDestination.HISTORY.route) {
            HistoryScreen()
        }
        composable(route = TopLevelDestination.ANALYTICS.route) {
            AnalyticsScreen()
        }
    }
}
