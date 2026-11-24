package com.cycoel.gymtracker.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AppPreferencesUiState(
    val isLoaded: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
)

/**
 * Root app preferences state driving instant Theme (SYSTEM/LIGHT/DARK),
 * in-app Language (Bahasa Indonesia / English), and first-run Onboarding gate (PRD §5.17).
 */
@HiltViewModel
class AppPreferencesViewModel @Inject constructor(
    preferencesRepository: PreferencesRepository,
) : ViewModel() {

    val uiState: StateFlow<AppPreferencesUiState> = preferencesRepository.preferences
        .map { prefs -> AppPreferencesUiState(isLoaded = true, preferences = prefs) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AppPreferencesUiState(isLoaded = false),
        )
}
