package com.cycoel.gymtracker.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.cycoel.gymtracker.feature.analytics.AnalyticsScreen
import com.cycoel.gymtracker.feature.calendar.CalendarScreen
import com.cycoel.gymtracker.feature.dashboard.DashboardScreen
import com.cycoel.gymtracker.feature.datamanagement.DataManagementScreen
import com.cycoel.gymtracker.feature.history.HistoryScreen
import com.cycoel.gymtracker.feature.history.detail.WorkoutDetailScreen
import com.cycoel.gymtracker.feature.history.detail.WorkoutDetailViewModel
import com.cycoel.gymtracker.feature.history.edit.EditWorkoutScreen
import com.cycoel.gymtracker.feature.plans.PlanBuilderScreen
import com.cycoel.gymtracker.feature.plans.PlanBuilderViewModel
import com.cycoel.gymtracker.feature.session.ActiveWorkoutScreen
import com.cycoel.gymtracker.feature.session.AppSessionUiState
import com.cycoel.gymtracker.feature.session.WorkoutSummaryScreen
import com.cycoel.gymtracker.feature.settings.AboutScreen
import com.cycoel.gymtracker.feature.settings.GeneralSettingsScreen
import com.cycoel.gymtracker.feature.settings.RestTimerSettingsScreen
import com.cycoel.gymtracker.feature.settings.SettingsOverviewScreen
import com.cycoel.gymtracker.feature.settings.WorkoutSettingsScreen
import com.cycoel.gymtracker.feature.workout.WorkoutScreen

object GymTrackerRoutes {
    const val PLAN_BUILDER_CREATE = "plan_builder"
    const val PLAN_BUILDER_EDIT_PATTERN = "plan_builder/{${PlanBuilderViewModel.ARG_PLAN_ID}}"
    const val ACTIVE_WORKOUT = "active_workout"
    const val WORKOUT_SUMMARY = "workout_summary"
    const val HISTORY_DETAIL_PATTERN = "history_detail/{${WorkoutDetailViewModel.ARG_SESSION_ID}}"
    const val HISTORY_EDIT_PATTERN = "history_edit/{${WorkoutDetailViewModel.ARG_SESSION_ID}}"
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"
    const val SETTINGS_GENERAL = "settings_general"
    const val SETTINGS_WORKOUT = "settings_workout"
    const val SETTINGS_REST_TIMER = "settings_rest_timer"
    const val SETTINGS_ABOUT = "settings_about"
    const val DATA_MANAGEMENT = "data_management"

    fun planBuilderEdit(planId: String): String = "plan_builder/$planId"
    fun historyDetail(sessionId: String): String = "history_detail/$sessionId"
    fun historyEdit(sessionId: String): String = "history_edit/$sessionId"
}

private val TOP_LEVEL_ROUTES: Set<String> =
    TopLevelDestination.entries.mapTo(hashSetOf()) { it.route }

@Composable
fun GymTrackerNavGraph(
    navController: NavHostController,
    sessionState: AppSessionUiState,
    onStartWorkoutFromPlan: (String) -> Unit,
    onResumeWorkout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = TopLevelDestination.DASHBOARD.route,
        modifier = modifier,
        enterTransition = {
            if (targetState.destination.route in TOP_LEVEL_ROUTES) {
                EnterTransition.None
            } else {
                fadeIn(animationSpec = tween(180)) +
                    slideInHorizontally(animationSpec = tween(180)) { (it * 0.06f).toInt() }
            }
        },
        exitTransition = {
            if (targetState.destination.route in TOP_LEVEL_ROUTES) {
                ExitTransition.None
            } else {
                fadeOut(animationSpec = tween(150)) +
                    slideOutHorizontally(animationSpec = tween(150)) { -(it * 0.04f).toInt() }
            }
        },
        popEnterTransition = {
            if (initialState.destination.route in TOP_LEVEL_ROUTES && targetState.destination.route in TOP_LEVEL_ROUTES) {
                EnterTransition.None
            } else {
                fadeIn(animationSpec = tween(160)) +
                    slideInHorizontally(animationSpec = tween(160)) { -(it * 0.04f).toInt() }
            }
        },
        popExitTransition = {
            if (initialState.destination.route in TOP_LEVEL_ROUTES && targetState.destination.route in TOP_LEVEL_ROUTES) {
                ExitTransition.None
            } else {
                fadeOut(animationSpec = tween(150)) +
                    slideOutHorizontally(animationSpec = tween(150)) { (it * 0.06f).toInt() }
            }
        },
    ) {
        composable(route = TopLevelDestination.DASHBOARD.route) {
            DashboardScreen(
                sessionState = sessionState,
                onStartWorkoutClick = {
                    navController.navigate(TopLevelDestination.WORKOUT.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onResumeWorkoutClick = onResumeWorkout,
                onOpenCalendarClick = {
                    navController.navigate(GymTrackerRoutes.CALENDAR) {
                        launchSingleTop = true
                    }
                },
                onOpenSessionDetail = { sessionId ->
                    navController.navigate(GymTrackerRoutes.historyDetail(sessionId))
                },
                onOpenSettingsClick = {
                    navController.navigate(GymTrackerRoutes.SETTINGS) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(route = TopLevelDestination.WORKOUT.route) {
            WorkoutScreen(
                sessionState = sessionState,
                onCreatePlan = {
                    navController.navigate(GymTrackerRoutes.PLAN_BUILDER_CREATE)
                },
                onEditPlan = { planId ->
                    navController.navigate(GymTrackerRoutes.planBuilderEdit(planId))
                },
                onStartPlan = onStartWorkoutFromPlan,
                onResumeWorkout = onResumeWorkout,
                onOpenSettings = {
                    navController.navigate(GymTrackerRoutes.SETTINGS) {
                        launchSingleTop = true
                    }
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
        composable(route = GymTrackerRoutes.ACTIVE_WORKOUT) {
            ActiveWorkoutScreen(
                onNavigateToSummary = {
                    navController.navigate(GymTrackerRoutes.WORKOUT_SUMMARY) {
                        launchSingleTop = true
                    }
                },
                onNavigateAfterDiscard = {
                    navController.navigate(TopLevelDestination.WORKOUT.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(route = GymTrackerRoutes.WORKOUT_SUMMARY) {
            WorkoutSummaryScreen(
                onBackToEdit = { navController.popBackStack() },
                onGoToDashboard = {
                    navController.navigate(TopLevelDestination.DASHBOARD.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                },
                onViewHistory = {
                    navController.navigate(TopLevelDestination.HISTORY.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                },
                onNavigateAfterDiscard = {
                    navController.navigate(TopLevelDestination.WORKOUT.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(route = TopLevelDestination.HISTORY.route) {
            HistoryScreen(
                onOpenSessionDetail = { sessionId ->
                    navController.navigate(GymTrackerRoutes.historyDetail(sessionId))
                },
                onEditSession = { sessionId ->
                    navController.navigate(GymTrackerRoutes.historyEdit(sessionId))
                },
                onOpenCalendar = {
                    navController.navigate(GymTrackerRoutes.CALENDAR) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(
            route = GymTrackerRoutes.HISTORY_DETAIL_PATTERN,
            arguments = listOf(
                navArgument(WorkoutDetailViewModel.ARG_SESSION_ID) {
                    type = NavType.StringType
                },
            ),
        ) {
            WorkoutDetailScreen(
                onNavigateBack = { navController.popBackStack() },
                onEditWorkout = { sessionId ->
                    navController.navigate(GymTrackerRoutes.historyEdit(sessionId))
                },
            )
        }
        composable(
            route = GymTrackerRoutes.HISTORY_EDIT_PATTERN,
            arguments = listOf(
                navArgument(WorkoutDetailViewModel.ARG_SESSION_ID) {
                    type = NavType.StringType
                },
            ),
        ) {
            EditWorkoutScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(route = GymTrackerRoutes.CALENDAR) {
            CalendarScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenSessionDetail = { sessionId ->
                    navController.navigate(GymTrackerRoutes.historyDetail(sessionId))
                },
            )
        }
        composable(route = TopLevelDestination.ANALYTICS.route) {
            AnalyticsScreen(
                onOpenSessionDetail = { sessionId ->
                    navController.navigate(GymTrackerRoutes.historyDetail(sessionId))
                },
            )
        }
        composable(route = GymTrackerRoutes.SETTINGS) {
            SettingsOverviewScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenGeneral = {
                    navController.navigate(GymTrackerRoutes.SETTINGS_GENERAL) {
                        launchSingleTop = true
                    }
                },
                onOpenWorkout = {
                    navController.navigate(GymTrackerRoutes.SETTINGS_WORKOUT) {
                        launchSingleTop = true
                    }
                },
                onOpenRestTimer = {
                    navController.navigate(GymTrackerRoutes.SETTINGS_REST_TIMER) {
                        launchSingleTop = true
                    }
                },
                onOpenDataManagement = {
                    navController.navigate(GymTrackerRoutes.DATA_MANAGEMENT) {
                        launchSingleTop = true
                    }
                },
                onOpenAbout = {
                    navController.navigate(GymTrackerRoutes.SETTINGS_ABOUT) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(route = GymTrackerRoutes.SETTINGS_GENERAL) {
            GeneralSettingsScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(route = GymTrackerRoutes.SETTINGS_WORKOUT) {
            WorkoutSettingsScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(route = GymTrackerRoutes.SETTINGS_REST_TIMER) {
            RestTimerSettingsScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(route = GymTrackerRoutes.SETTINGS_ABOUT) {
            AboutScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(route = GymTrackerRoutes.DATA_MANAGEMENT) {
            DataManagementScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
