package com.cycoel.gymtracker.domain.repository

import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import kotlinx.coroutines.flow.Flow

/**
 * DataStore-backed preferences repository (PRD §5.17, §5.18; TA §4.11).
 * Settings are excluded from backup archives and preserved across Reset All Data.
 */
interface PreferencesRepository {
    val preferences: Flow<UserPreferences>

    suspend fun setLanguage(language: AppLanguage)
    suspend fun setTheme(theme: AppTheme)
    suspend fun setWeightUnit(weightUnit: WeightUnit)
    suspend fun setDefaultRestDurationSeconds(seconds: Int)
    suspend fun setAutoStartRestTimer(enabled: Boolean)
    suspend fun setRestTimerAudioEnabled(enabled: Boolean)
    suspend fun setRestTimerVisualEnabled(enabled: Boolean)
    suspend fun setRestTimerVibrationEnabled(enabled: Boolean)
    suspend fun setExerciseListViewMode(mode: ListViewMode)
    suspend fun setHistoryListViewMode(mode: ListViewMode)
    suspend fun setCategorySortMode(mode: CategorySortMode)
    suspend fun setOnboardingCompleted(completed: Boolean)
}
