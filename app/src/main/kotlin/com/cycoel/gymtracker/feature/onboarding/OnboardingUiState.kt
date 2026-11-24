package com.cycoel.gymtracker.feature.onboarding

import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit

/**
 * Six ordered setup wizard steps matching PRD §5.17:
 * Welcome -> Language -> Theme -> Weight Unit -> Workout Preferences -> Finish.
 */
enum class OnboardingStep {
    WELCOME,
    LANGUAGE,
    THEME,
    WEIGHT_UNIT,
    WORKOUT_PREFERENCES,
    FINISH,
}

data class OnboardingUiState(
    val currentStep: OnboardingStep = OnboardingStep.WELCOME,
    val selectedLanguage: AppLanguage = AppLanguage.INDONESIAN,
    val selectedTheme: AppTheme = AppTheme.SYSTEM,
    val selectedWeightUnit: WeightUnit = WeightUnit.KG,
    val selectedRestDurationSeconds: Int = UserPreferences.DEFAULT_REST_DURATION_SECONDS,
    val autoStartRestTimer: Boolean = true,
    val isSaving: Boolean = false,
) {
    val stepIndex: Int get() = currentStep.ordinal
    val totalSteps: Int get() = OnboardingStep.entries.size
    val canGoBack: Boolean get() = currentStep.ordinal > 0
    val isLastStep: Boolean get() = currentStep == OnboardingStep.FINISH
}
