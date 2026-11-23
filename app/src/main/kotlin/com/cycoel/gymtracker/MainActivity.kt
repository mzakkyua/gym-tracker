package com.cycoel.gymtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cycoel.gymtracker.app.ui.GymTrackerApp
import com.cycoel.gymtracker.core.ui.theme.AppTheme
import com.cycoel.gymtracker.core.ui.theme.GymTrackerTheme
import dagger.hilt.android.AndroidEntryPoint

// ─────────────────────────────────────────────────────────────────────────────
// MainActivity — Single Activity (TA §1)
//
// Hosts GymTrackerApp (Compose). No Fragment, no View-based layout.
//
// Theme selection (AppTheme.SYSTEM / LIGHT / DARK) will be driven by
// DataStore preferences via a SettingsViewModel in Milestone 7.
// For Milestone 0, AppTheme.SYSTEM is used as the default.
// ─────────────────────────────────────────────────────────────────────────────
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge display (status bar & nav bar transparent).
        enableEdgeToEdge()

        setContent {
            // Milestone 7: replace AppTheme.SYSTEM with value from SettingsViewModel.
            GymTrackerTheme(appTheme = AppTheme.SYSTEM) {
                GymTrackerApp()
            }
        }
    }
}
