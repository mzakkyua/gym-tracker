package com.cycoel.gymtracker.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates the optional first-run Setup Wizard (PRD §5.17; TA §4.11).
 *
 * - Default selections match PRD §5.17: Bahasa Indonesia, System Theme, kg, Rest Timer 3 min (180s).
 * - Language & Theme changes are previewed immediately by writing to [PreferencesRepository].
 * - Skipping setup commits PRD defaults and sets `onboardingCompleted = true` so the wizard never
 *   reappears on subsequent app launches.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onSelectLanguage(language: AppLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun onSelectTheme(theme: AppTheme) {
        _uiState.update { it.copy(selectedTheme = theme) }
        viewModelScope.launch {
            preferencesRepository.setTheme(theme)
        }
    }

    fun onSelectWeightUnit(unit: WeightUnit) {
        _uiState.update { it.copy(selectedWeightUnit = unit) }
    }

    fun onSelectRestDurationSeconds(seconds: Int) {
        if (seconds !in 1..3600) return
        _uiState.update { it.copy(selectedRestDurationSeconds = seconds) }
    }

    fun onToggleAutoStartRestTimer(enabled: Boolean) {
        _uiState.update { it.copy(autoStartRestTimer = enabled) }
    }

    fun onNextStep() {
        _uiState.update { state ->
            val nextOrdinal = (state.currentStep.ordinal + 1).coerceAtMost(OnboardingStep.entries.lastIndex)
            state.copy(currentStep = OnboardingStep.entries[nextOrdinal])
        }
    }

    fun onPreviousStep() {
        _uiState.update { state ->
            val prevOrdinal = (state.currentStep.ordinal - 1).coerceAtLeast(0)
            state.copy(currentStep = OnboardingStep.entries[prevOrdinal])
        }
    }

    /**
     * Skips the setup wizard immediately and applies PRD §5.17 defaults:
     * Bahasa Indonesia, System Theme, kg, Rest Timer 3 minutes (180s).
     */
    fun onSkipSetup() {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            preferencesRepository.setLanguage(AppLanguage.INDONESIAN)
            preferencesRepository.setTheme(AppTheme.SYSTEM)
            preferencesRepository.setWeightUnit(WeightUnit.KG)
            preferencesRepository.setDefaultRestDurationSeconds(UserPreferences.DEFAULT_REST_DURATION_SECONDS)
            preferencesRepository.setAutoStartRestTimer(true)
            preferencesRepository.setOnboardingCompleted(true)
            _uiState.update { it.copy(isSaving = false) }
        }
    }

    /**
     * Persists all user selections and completes onboarding permanently.
     */
    fun onFinishSetup() {
        val current = _uiState.value
        if (current.isSaving) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            preferencesRepository.setLanguage(current.selectedLanguage)
            preferencesRepository.setTheme(current.selectedTheme)
            preferencesRepository.setWeightUnit(current.selectedWeightUnit)
            preferencesRepository.setDefaultRestDurationSeconds(current.selectedRestDurationSeconds)
            preferencesRepository.setAutoStartRestTimer(current.autoStartRestTimer)
            preferencesRepository.setOnboardingCompleted(true)
            _uiState.update { it.copy(isSaving = false) }
        }
    }
}
