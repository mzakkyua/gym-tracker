package com.cycoel.gymtracker.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cycoel.gymtracker.app.navigation.GymTrackerNavGraph
import com.cycoel.gymtracker.app.navigation.GymTrackerRoutes
import com.cycoel.gymtracker.app.navigation.TopLevelDestination
import com.cycoel.gymtracker.feature.session.AppSessionCoordinatorViewModel
import com.cycoel.gymtracker.feature.session.AppSessionEvent
import com.cycoel.gymtracker.feature.session.DiscardWorkoutDialog

// ─────────────────────────────────────────────────────────────────────────────
// GymTrackerApp — top-level Composable
//
// Hosts:
//   • Material 3 Scaffold
//   • Bottom Navigation Bar (4 tabs; PRD §4)
//   • NavHost via GymTrackerNavGraph
//   • Active Workout navigation lock & app-launch Draft Recovery dialog (PRD §4.1, §5.7)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun GymTrackerApp(
    navController: NavHostController = rememberNavController(),
    sessionCoordinator: AppSessionCoordinatorViewModel = hiltViewModel(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route
    val sessionState by sessionCoordinator.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        sessionCoordinator.events.collect { event ->
            when (event) {
                AppSessionEvent.NavigateToActiveWorkout -> {
                    navController.navigate(GymTrackerRoutes.ACTIVE_WORKOUT) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    LaunchedEffect(sessionState.errorMessage) {
        val msg = sessionState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        sessionCoordinator.onConsumeError()
    }

    val isOnTopLevel = TopLevelDestination.entries.any { destination ->
        currentDestination?.hierarchy?.any { it.route == destination.route } == true
    } || currentDestination == null

    // PRD §4.1 & Figma Screen 3: Bottom nav is hidden/locked during ACTIVE workout,
    // and unlocked/visible while PAUSED (including on the Paused Workout screen!).
    val showBottomBar = isOnTopLevel ||
        (currentRoute == GymTrackerRoutes.ACTIVE_WORKOUT && sessionState.isWorkoutPaused)

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                GymTrackerBottomBar(
                    currentDestination = currentDestination,
                    highlightWorkoutTab = currentRoute == GymTrackerRoutes.ACTIVE_WORKOUT,
                    isWorkoutActive = sessionState.isWorkoutActive,
                    onNavigate = { destination ->
                        navController.navigate(destination.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        GymTrackerNavGraph(
            navController = navController,
            sessionState = sessionState,
            onStartWorkoutFromPlan = sessionCoordinator::onStartWorkoutFromPlan,
            onResumeWorkout = sessionCoordinator::onResumeWorkout,
            modifier = Modifier.padding(innerPadding),
        )
    }

    // Figma `1 · Dashboard & Master Data.png` Screen 2: App launch Draft Recovery dialog
    val isInSessionFlow = currentRoute == GymTrackerRoutes.ACTIVE_WORKOUT ||
        currentRoute == GymTrackerRoutes.WORKOUT_SUMMARY
    if (sessionState.showLaunchRecoveryDialog && sessionState.hasDraft && !isInSessionFlow) {
        AlertDialog(
            onDismissRequest = { /* Require explicit Resume or Discard choice */ },
            title = {
                Text(
                    text = "Resume workout?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Draft \"${sessionState.draftPlanName}\" found. Resume now or discard this draft.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = sessionCoordinator::onResumeWorkout,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Resume")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = sessionCoordinator::onRequestDiscardDraft,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Discard")
                }
            },
        )
    }

    // Conflict guard when attempting to start a new plan while another draft exists (PRD §4.1, §5.4)
    val conflictName = sessionState.conflictDraftPlanName
    if (conflictName != null) {
        AlertDialog(
            onDismissRequest = sessionCoordinator::onDismissConflictDialog,
            title = {
                Text(
                    text = "Workout already in progress",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "You already have an unfinished workout (\"$conflictName\"). Resume it or discard it before starting another plan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = sessionCoordinator::onResumeWorkout,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Resume Workout")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = sessionCoordinator::onRequestDiscardDraft,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text("Discard Draft")
                }
            },
        )
    }

    if (sessionState.showDiscardConfirmDialog) {
        DiscardWorkoutDialog(
            onKeepWorkout = sessionCoordinator::onKeepDraftFromDiscard,
            onDiscardPermanently = sessionCoordinator::onConfirmDiscardDraft,
        )
    }
}

@Composable
private fun GymTrackerBottomBar(
    currentDestination: NavDestination?,
    highlightWorkoutTab: Boolean,
    isWorkoutActive: Boolean,
    onNavigate: (TopLevelDestination) -> Unit,
) {
    Column {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline,
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = if (highlightWorkoutTab) {
                    destination == TopLevelDestination.WORKOUT
                } else {
                    currentDestination?.hierarchy?.any {
                        it.route == destination.route
                    } == true
                }

                NavigationBarItem(
                    selected = selected,
                    onClick = {
                        if (!isWorkoutActive || selected) {
                            onNavigate(destination)
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = stringResource(destination.labelResId),
                        )
                    },
                    label = { Text(stringResource(destination.labelResId)) },
                    enabled = !isWorkoutActive || selected,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
