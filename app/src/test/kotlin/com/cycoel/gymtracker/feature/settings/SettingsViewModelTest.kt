package com.cycoel.gymtracker.feature.settings

import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakePrefsRepo : PreferencesRepository {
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

    private class FakeDraftRepo(initial: ActiveWorkoutDraft? = null) : ActiveDraftRepository {
        val state = MutableStateFlow(initial)
        override fun observeActiveDraft(): Flow<ActiveWorkoutDraft?> = state
        override suspend fun getActiveDraft(): ActiveWorkoutDraft? = state.value
        override suspend fun saveDraft(draft: ActiveWorkoutDraft) { state.value = draft }
        override suspend fun clearDraft() { state.value = null }
    }

    private class FakeScheduler(
        var exactAllowed: Boolean = false,
        var notifAllowed: Boolean = false,
    ) : RestTimerScheduler {
        var scheduleCalls = 0
        var cancelCalls = 0
        override fun schedule(dueAtEpochMs: Long): RestTimerScheduleMode {
            scheduleCalls++
            return RestTimerScheduleMode.EXACT
        }
        override fun cancel() { cancelCalls++ }
        override fun canScheduleExactAlarms(): Boolean = exactAllowed
        override fun hasNotificationPermission(): Boolean = notifAllowed
    }

    @Test
    fun generalAndWorkoutSettings_persistAllChangesImmediately() = runTest {
        val prefs = FakePrefsRepo()
        val vm = SettingsViewModel(prefs, FakeDraftRepo(), FakeScheduler(), sdkIntProvider = { 36 })
        val collector = launch { vm.uiState.collect() }
        advanceUntilIdle()

        vm.onSelectTheme(AppTheme.DARK)
        vm.onSelectLanguage(AppLanguage.ENGLISH)
        vm.onSelectWeightUnit(WeightUnit.LB)
        vm.onToggleAutoStartRestTimer(false)
        vm.onSelectExerciseListViewMode(ListViewMode.CARD)
        vm.onSelectHistoryListViewMode(ListViewMode.LIST)
        vm.onSelectCategorySortMode(CategorySortMode.CUSTOM)
        advanceUntilIdle()

        val saved = vm.uiState.value.preferences
        assertEquals(AppTheme.DARK, saved.theme)
        assertEquals(AppLanguage.ENGLISH, saved.language)
        assertEquals(WeightUnit.LB, saved.weightUnit)
        assertFalse(saved.autoStartRestTimer)
        assertEquals(ListViewMode.CARD, saved.exerciseListViewMode)
        assertEquals(ListViewMode.LIST, saved.historyListViewMode)
        assertEquals(CategorySortMode.CUSTOM, saved.categorySortMode)

        collector.cancel()
    }

    @Test
    fun restTimerSettings_validatesCustomDuration_togglesAlertsIndependently_andNeverAltersRunningTimer() = runTest {
        val runningDraft = ActiveWorkoutDraft(
            draftUuid = "d1",
            planId = "p1",
            planNameSnapshot = "Push Day",
            startedAtEpochMs = 1_000L,
            timezoneId = "UTC",
            utcOffsetSeconds = 0,
            activeDurationSeconds = 120L,
            activeSegmentStartedAtEpochMs = 1_000L,
            note = "",
            workoutState = WorkoutDraftState.ACTIVE,
            timerStatus = RestTimerStatus.RUNNING,
            timerDurationSeconds = 180,
            timerStartedAtEpochMs = 10_000L,
            timerDueAtEpochMs = 190_000L,
            timerRemainingSecondsAtPause = null,
            updatedAtEpochMs = 10_000L,
        )
        val prefs = FakePrefsRepo()
        val draftRepo = FakeDraftRepo(runningDraft)
        val scheduler = FakeScheduler(exactAllowed = false, notifAllowed = false)
        val vm = SettingsViewModel(prefs, draftRepo, scheduler, sdkIntProvider = { 34 })
        val collector = launch { vm.uiState.collect() }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasRunningRestTimer)
        assertFalse(vm.uiState.value.hasNotificationPermission)
        assertFalse(vm.uiState.value.canScheduleExactAlarms)

        // Invalid custom duration (0m 0s) is rejected
        vm.onOpenCustomRestDialog()
        vm.onCustomMinutesChange("0")
        vm.onCustomSecondsChange("0")
        vm.onConfirmCustomRestDuration()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.customDurationError)
        assertEquals(180, vm.uiState.value.preferences.defaultRestDurationSeconds)

        // Valid custom duration (2m 15s = 135s) persists WITHOUT mutating running timer or alarms
        vm.onCustomMinutesChange("2")
        vm.onCustomSecondsChange("15")
        vm.onConfirmCustomRestDuration()
        advanceUntilIdle()
        assertNull(vm.uiState.value.customDurationError)
        assertEquals(135, vm.uiState.value.preferences.defaultRestDurationSeconds)
        assertEquals(190_000L, draftRepo.state.value!!.timerDueAtEpochMs)
        assertEquals(0, scheduler.scheduleCalls)
        assertEquals(0, scheduler.cancelCalls)

        // Independent Audio / Visual / Vibration toggles
        vm.onToggleRestAudio(false)
        vm.onToggleRestVisual(true)
        vm.onToggleRestVibration(false)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.preferences.restTimerAudioEnabled)
        assertTrue(vm.uiState.value.preferences.restTimerVisualEnabled)
        assertFalse(vm.uiState.value.preferences.restTimerVibrationEnabled)

        // Refreshing OS permissions updates state cleanly
        scheduler.notifAllowed = true
        scheduler.exactAllowed = true
        vm.onRefreshPermissions()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasNotificationPermission)
        assertTrue(vm.uiState.value.canScheduleExactAlarms)

        collector.cancel()
    }
}
