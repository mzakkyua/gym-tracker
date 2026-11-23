package com.cycoel.gymtracker.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStorePreferencesRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun defaults_matchPrdSpecification() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "defaults.preferences_pb") },
        )
        val repository = DataStorePreferencesRepository(dataStore)

        val prefs = repository.preferences.first()
        assertEquals(AppLanguage.INDONESIAN, prefs.language)
        assertEquals(AppTheme.SYSTEM, prefs.theme)
        assertEquals(WeightUnit.KG, prefs.weightUnit)
        assertEquals(UserPreferences.DEFAULT_REST_DURATION_SECONDS, prefs.defaultRestDurationSeconds)
        assertTrue(prefs.restTimerAudioEnabled)
        assertTrue(prefs.restTimerVisualEnabled)
        assertTrue(prefs.restTimerVibrationEnabled)
        assertEquals(ListViewMode.LIST, prefs.exerciseListViewMode)
        assertEquals(ListViewMode.CARD, prefs.historyListViewMode)
        assertEquals(CategorySortMode.ALPHABETICAL, prefs.categorySortMode)
        assertFalse(prefs.onboardingCompleted)
    }

    @Test
    fun updates_persistAllPreferenceFields() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "updates.preferences_pb") },
        )
        val repository = DataStorePreferencesRepository(dataStore)

        repository.setLanguage(AppLanguage.ENGLISH)
        repository.setTheme(AppTheme.DARK)
        repository.setWeightUnit(WeightUnit.LB)
        repository.setDefaultRestDurationSeconds(90)
        repository.setRestTimerAudioEnabled(false)
        repository.setRestTimerVisualEnabled(false)
        repository.setRestTimerVibrationEnabled(false)
        repository.setExerciseListViewMode(ListViewMode.CARD)
        repository.setHistoryListViewMode(ListViewMode.LIST)
        repository.setCategorySortMode(CategorySortMode.CUSTOM)
        repository.setOnboardingCompleted(true)

        val prefs = repository.preferences.first()
        assertEquals(AppLanguage.ENGLISH, prefs.language)
        assertEquals(AppTheme.DARK, prefs.theme)
        assertEquals(WeightUnit.LB, prefs.weightUnit)
        assertEquals(90, prefs.defaultRestDurationSeconds)
        assertFalse(prefs.restTimerAudioEnabled)
        assertFalse(prefs.restTimerVisualEnabled)
        assertFalse(prefs.restTimerVibrationEnabled)
        assertEquals(ListViewMode.CARD, prefs.exerciseListViewMode)
        assertEquals(ListViewMode.LIST, prefs.historyListViewMode)
        assertEquals(CategorySortMode.CUSTOM, prefs.categorySortMode)
        assertTrue(prefs.onboardingCompleted)
    }

    @Test(expected = IllegalArgumentException::class)
    fun setDefaultRestDurationSeconds_rejectsNonPositiveValues() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "invalid.preferences_pb") },
        )
        val repository = DataStorePreferencesRepository(dataStore)
        repository.setDefaultRestDurationSeconds(0)
    }

    @Test
    fun unknownEnumStrings_fallBackSafelyToDefaults() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "corrupt_enum.preferences_pb") },
        )
        dataStore.edit {
            it[stringPreferencesKey("language")] = "UNKNOWN_LANG"
            it[stringPreferencesKey("theme")] = "INVALID_THEME"
        }
        val repository = DataStorePreferencesRepository(dataStore)

        val prefs = repository.preferences.first()
        assertEquals(AppLanguage.INDONESIAN, prefs.language)
        assertEquals(AppTheme.SYSTEM, prefs.theme)
    }
}
