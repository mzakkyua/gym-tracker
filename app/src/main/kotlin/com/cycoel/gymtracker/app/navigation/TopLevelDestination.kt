package com.cycoel.gymtracker.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.graphics.vector.ImageVector

// ─────────────────────────────────────────────────────────────────────────────
// TopLevelDestination — the 4 bottom-nav tabs (PRD §4)
//
// Settings is intentionally NOT a top-level destination; it is accessed via
// an icon in the top app bar or overflow menu (PRD §4).
// ─────────────────────────────────────────────────────────────────────────────
enum class TopLevelDestination(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val labelResId: Int, // resolved in GymTrackerApp via stringResource
) {
    DASHBOARD(
        route          = "dashboard",
        selectedIcon   = Icons.Filled.Home,
        unselectedIcon = Icons.Filled.Home,
        labelResId     = com.cycoel.gymtracker.R.string.nav_dashboard,
    ),
    WORKOUT(
        route          = "workout",
        selectedIcon   = Icons.Filled.FitnessCenter,
        unselectedIcon = Icons.Filled.FitnessCenter,
        labelResId     = com.cycoel.gymtracker.R.string.nav_workout,
    ),
    HISTORY(
        route          = "history",
        selectedIcon   = Icons.Filled.History,
        unselectedIcon = Icons.Filled.History,
        labelResId     = com.cycoel.gymtracker.R.string.nav_history,
    ),
    ANALYTICS(
        route          = "analytics",
        selectedIcon   = Icons.Filled.Analytics,
        unselectedIcon = Icons.Filled.Analytics,
        labelResId     = com.cycoel.gymtracker.R.string.nav_analytics,
    ),
}
