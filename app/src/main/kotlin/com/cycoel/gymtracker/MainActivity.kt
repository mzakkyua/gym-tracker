package com.cycoel.gymtracker

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.app.ui.AppPreferencesViewModel
import com.cycoel.gymtracker.app.ui.GymTrackerApp
import com.cycoel.gymtracker.core.i18n.ProvideAppLocale
import com.cycoel.gymtracker.core.ui.theme.GymTrackerTheme
import dagger.hilt.android.AndroidEntryPoint

// ─────────────────────────────────────────────────────────────────────────────
// MainActivity — Single Activity (TA §1)
//
// Hosts GymTrackerApp (Compose) with reactive DataStore-backed Theme
// (SYSTEM / LIGHT / DARK) and instant in-app Language (Bahasa Indonesia / English).
// ─────────────────────────────────────────────────────────────────────────────
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge display (status bar & nav bar transparent).
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            val appPrefsViewModel: AppPreferencesViewModel = hiltViewModel()
            val prefsState by appPrefsViewModel.uiState.collectAsStateWithLifecycle()

            ProvideAppLocale(language = prefsState.preferences.language) {
                GymTrackerTheme(appTheme = prefsState.preferences.theme) {
                    GymTrackerApp(appPreferencesState = prefsState)
                }
            }
        }
    }
}
