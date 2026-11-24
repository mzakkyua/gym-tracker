package com.cycoel.gymtracker.feature.onboarding

import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class InMemoryPreferencesRepo : PreferencesRepository {
        val state = MutableStateFlow(UserPreferences())
        override val preferences: Flow<UserPreferences> = state
        override suspend fun setLanguage(language: AppLanguage) { state.value = state.value.copy(language = language) }
        override suspend fun setTheme(theme: AppTheme) { state.value = state.value.copy(theme = theme) }
        override suspend fun setWeightUnit(weightUnit: WeightUnit) { state.value = state.value.copy(weightUnit = weightUnit) }
        override suspend fun setDefaultRestDurationSeconds(seconds: Int) { state.value = state.value.copy(defaultRestDurationSeconds = seconds) }
        override suspend fun setAutoStartRestTimer(enabled: Boolean) { state.value = state.value.copy(autoStartRestTimer = enabled) }
        override suspend fun setRestTimerAudioEnabled(enabled: Boolean) { state.value = state.value.copy(restTimerAudioEnabled = enabled) }
        override suspend fun setRestTimerVisualEnabled(enabled: Boolean) { state.value = state.value.copy(restTimerVisualEnabled = enabled) }
        override suspend fun setRestTimerVibrationEnabled(enabled: Boolean) { state.value = state.value.copy(restTimerVibrationEnabled = enabled) }
        override suspend fun setExerciseListViewMode(mode: ListViewMode) { state.value = state.value.copy(exerciseListViewMode = mode) }
        override suspend fun setHistoryListViewMode(mode: ListViewMode) { state.value = state.value.copy(historyListViewMode = mode) }
        override suspend fun setCategorySortMode(mode: CategorySortMode) { state.value = state.value.copy(categorySortMode = mode) }
        override suspend fun setOnboardingCompleted(completed: Boolean) { state.value = state.value.copy(onboardingCompleted = completed) }
    }

    @Test
    fun skipSetup_persistsPrdDefaultsAndCompletesOnboarding() = runTest {
        val prefs = InMemoryPreferencesRepo()
        val vm = OnboardingViewModel(prefs)

        // User changes options mid-wizard then chooses Skip setup -> PRD defaults must apply
        vm.onSelectLanguage(AppLanguage.ENGLISH)
        vm.onSelectTheme(AppTheme.DARK)
        vm.onSelectWeightUnit(WeightUnit.LB)
        vm.onSelectRestDurationSeconds(60)
        advanceUntilIdle()

        vm.onSkipSetup()
        advanceUntilIdle()

        val saved = prefs.state.value
        assertEquals(AppLanguage.INDONESIAN, saved.language)
        assertEquals(AppTheme.SYSTEM, saved.theme)
        assertEquals(WeightUnit.KG, saved.weightUnit)
        assertEquals(180, saved.defaultRestDurationSeconds)
        assertTrue(saved.autoStartRestTimer)
        assertTrue(saved.onboardingCompleted)
    }

    @Test
    fun fullSixStepFlow_andFinishSetup_persistsCustomSelections() = runTest {
        val prefs = InMemoryPreferencesRepo()
        val vm = OnboardingViewModel(prefs)

        assertEquals(OnboardingStep.WELCOME, vm.uiState.value.currentStep)
        assertFalse(vm.uiState.value.canGoBack)

        vm.onNextStep()
        assertEquals(OnboardingStep.LANGUAGE, vm.uiState.value.currentStep)
        vm.onSelectLanguage(AppLanguage.ENGLISH)

        vm.onNextStep()
        assertEquals(OnboardingStep.THEME, vm.uiState.value.currentStep)
        vm.onSelectTheme(AppTheme.DARK)

        vm.onNextStep()
        assertEquals(OnboardingStep.WEIGHT_UNIT, vm.uiState.value.currentStep)
        vm.onSelectWeightUnit(WeightUnit.LB)

        vm.onNextStep()
        assertEquals(OnboardingStep.WORKOUT_PREFERENCES, vm.uiState.value.currentStep)
        vm.onSelectRestDurationSeconds(90)
        vm.onToggleAutoStartRestTimer(false)

        // Test going back and forward again
        vm.onPreviousStep()
        assertEquals(OnboardingStep.WEIGHT_UNIT, vm.uiState.value.currentStep)
        vm.onNextStep()
        vm.onNextStep()
        assertEquals(OnboardingStep.FINISH, vm.uiState.value.currentStep)
        assertTrue(vm.uiState.value.isLastStep)

        vm.onFinishSetup()
        advanceUntilIdle()

        val saved = prefs.state.value
        assertEquals(AppLanguage.ENGLISH, saved.language)
        assertEquals(AppTheme.DARK, saved.theme)
        assertEquals(WeightUnit.LB, saved.weightUnit)
        assertEquals(90, saved.defaultRestDurationSeconds)
        assertFalse(saved.autoStartRestTimer)
        assertTrue(saved.onboardingCompleted)
    }
}
