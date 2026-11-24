package com.cycoel.gymtracker.domain.model

enum class AppLanguage {
    INDONESIAN,
    ENGLISH,
}

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class WeightUnit {
    KG,
    LB,
}

enum class ListViewMode {
    LIST,
    CARD,
}

enum class CategorySortMode {
    ALPHABETICAL,
    CUSTOM,
}

/**
 * User preferences stored in Jetpack DataStore (PRD §5.17; TA §4.11).
 * Excluded from backup archives and preserved across Reset All Data (PRD §5.18).
 */
data class UserPreferences(
    val language: AppLanguage = AppLanguage.INDONESIAN,
    val theme: AppTheme = AppTheme.SYSTEM,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultRestDurationSeconds: Int = DEFAULT_REST_DURATION_SECONDS,
    val autoStartRestTimer: Boolean = true,
    val restTimerAudioEnabled: Boolean = true,
    val restTimerVisualEnabled: Boolean = true,
    val restTimerVibrationEnabled: Boolean = true,
    val exerciseListViewMode: ListViewMode = ListViewMode.LIST,
    val historyListViewMode: ListViewMode = ListViewMode.CARD,
    val categorySortMode: CategorySortMode = CategorySortMode.ALPHABETICAL,
    val onboardingCompleted: Boolean = false,
) {
    companion object {
        const val DEFAULT_REST_DURATION_SECONDS = 180
    }
}
