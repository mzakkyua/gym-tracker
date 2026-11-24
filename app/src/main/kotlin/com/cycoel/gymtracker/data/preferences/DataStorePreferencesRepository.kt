package com.cycoel.gymtracker.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class DataStorePreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : PreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                language = parseEnum(prefs[Keys.LANGUAGE], AppLanguage.INDONESIAN),
                theme = parseEnum(prefs[Keys.THEME], AppTheme.SYSTEM),
                weightUnit = parseEnum(prefs[Keys.WEIGHT_UNIT], WeightUnit.KG),
                defaultRestDurationSeconds = (prefs[Keys.DEFAULT_REST_DURATION_SECONDS]
                    ?: UserPreferences.DEFAULT_REST_DURATION_SECONDS)
                    .coerceAtLeast(1),
                autoStartRestTimer = prefs[Keys.AUTO_START_REST_TIMER] ?: true,
                restTimerAudioEnabled = prefs[Keys.REST_TIMER_AUDIO_ENABLED] ?: true,
                restTimerVisualEnabled = prefs[Keys.REST_TIMER_VISUAL_ENABLED] ?: true,
                restTimerVibrationEnabled = prefs[Keys.REST_TIMER_VIBRATION_ENABLED] ?: true,
                exerciseListViewMode = parseEnum(prefs[Keys.EXERCISE_LIST_VIEW_MODE], ListViewMode.LIST),
                historyListViewMode = parseEnum(prefs[Keys.HISTORY_LIST_VIEW_MODE], ListViewMode.CARD),
                categorySortMode = parseEnum(prefs[Keys.CATEGORY_SORT_MODE], CategorySortMode.ALPHABETICAL),
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            )
        }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    override suspend fun setTheme(theme: AppTheme) {
        dataStore.edit { it[Keys.THEME] = theme.name }
    }

    override suspend fun setWeightUnit(weightUnit: WeightUnit) {
        dataStore.edit { it[Keys.WEIGHT_UNIT] = weightUnit.name }
    }

    override suspend fun setDefaultRestDurationSeconds(seconds: Int) {
        require(seconds > 0) { "Default rest duration must be greater than 0 seconds." }
        dataStore.edit { it[Keys.DEFAULT_REST_DURATION_SECONDS] = seconds }
    }

    override suspend fun setAutoStartRestTimer(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_START_REST_TIMER] = enabled }
    }

    override suspend fun setRestTimerAudioEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REST_TIMER_AUDIO_ENABLED] = enabled }
    }

    override suspend fun setRestTimerVisualEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REST_TIMER_VISUAL_ENABLED] = enabled }
    }

    override suspend fun setRestTimerVibrationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REST_TIMER_VIBRATION_ENABLED] = enabled }
    }

    override suspend fun setExerciseListViewMode(mode: ListViewMode) {
        dataStore.edit { it[Keys.EXERCISE_LIST_VIEW_MODE] = mode.name }
    }

    override suspend fun setHistoryListViewMode(mode: ListViewMode) {
        dataStore.edit { it[Keys.HISTORY_LIST_VIEW_MODE] = mode.name }
    }

    override suspend fun setCategorySortMode(mode: CategorySortMode) {
        dataStore.edit { it[Keys.CATEGORY_SORT_MODE] = mode.name }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val DEFAULT_REST_DURATION_SECONDS = intPreferencesKey("default_rest_duration_seconds")
        val AUTO_START_REST_TIMER = booleanPreferencesKey("auto_start_rest_timer")
        val REST_TIMER_AUDIO_ENABLED = booleanPreferencesKey("rest_timer_audio_enabled")
        val REST_TIMER_VISUAL_ENABLED = booleanPreferencesKey("rest_timer_visual_enabled")
        val REST_TIMER_VIBRATION_ENABLED = booleanPreferencesKey("rest_timer_vibration_enabled")
        val EXERCISE_LIST_VIEW_MODE = stringPreferencesKey("exercise_list_view_mode")
        val HISTORY_LIST_VIEW_MODE = stringPreferencesKey("history_list_view_mode")
        val CATEGORY_SORT_MODE = stringPreferencesKey("category_sort_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
