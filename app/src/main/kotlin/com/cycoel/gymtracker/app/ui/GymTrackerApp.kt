package com.cycoel.gymtracker.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cycoel.gymtracker.app.navigation.GymTrackerNavGraph
import com.cycoel.gymtracker.app.navigation.TopLevelDestination

// ─────────────────────────────────────────────────────────────────────────────
// GymTrackerApp — top-level Composable
//
// Hosts:
//   • Material 3 Scaffold
//   • Bottom Navigation Bar (4 tabs; PRD §4)
//   • NavHost via GymTrackerNavGraph
//
// PRD §4.1: During an active workout, bottom navigation is locked.
// The lock mechanism will be enforced here via a WorkoutState flag
// provided by WorkoutViewModel (Milestone 3). Currently no-op.
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun GymTrackerApp(
    navController: NavHostController = rememberNavController(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    // Milestone 3: replace with actual WorkoutViewModel state.
    val isWorkoutActive = false
    val showBottomBar = TopLevelDestination.entries.any { destination ->
        currentDestination?.hierarchy?.any { it.route == destination.route } == true
    } || currentDestination == null

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                GymTrackerBottomBar(
                    currentDestination = currentDestination,
                    isWorkoutActive = isWorkoutActive,
                    onNavigate = { destination ->
                        navController.navigate(destination.route) {
                            // Avoid stacking destinations; pop back to start.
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
            modifier      = Modifier.padding(innerPadding),
        )
    }
}

@Composable
private fun GymTrackerBottomBar(
    currentDestination: NavDestination?,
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
                val selected = currentDestination?.hierarchy?.any {
                    it.route == destination.route
                } == true

                NavigationBarItem(
                    selected = selected,
                    onClick  = {
                        // PRD §4.1: Lock navigation when workout is active.
                        // Milestone 3: show Pause confirmation dialog instead of blocking silently.
                        if (!isWorkoutActive || selected) {
                            onNavigate(destination)
                        }
                    },
                    icon = {
                        Icon(
                            imageVector    = if (selected) destination.selectedIcon else destination.unselectedIcon,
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
