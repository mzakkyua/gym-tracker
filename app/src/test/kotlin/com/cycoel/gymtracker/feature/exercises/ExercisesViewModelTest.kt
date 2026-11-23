package com.cycoel.gymtracker.feature.exercises

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.core.common.UuidGenerator
import com.cycoel.gymtracker.core.time.SystemClockProvider
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.data.preferences.DataStorePreferencesRepository
import com.cycoel.gymtracker.data.repository.RoomCategoryRepository
import com.cycoel.gymtracker.data.repository.RoomExerciseRepository
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.testing.MainDispatcherRule
import com.cycoel.gymtracker.testing.awaitState
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ExercisesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: GymTrackerDatabase
    private lateinit var exerciseRepository: RoomExerciseRepository
    private lateinit var categoryRepository: RoomCategoryRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val txRunner = RoomDatabaseTransactionRunner(database)
        val ids = UuidGenerator()
        val clock = SystemClockProvider()
        exerciseRepository = RoomExerciseRepository(database.exerciseDao(), txRunner, ids, clock)
        categoryRepository = RoomCategoryRepository(database.categoryDao(), txRunner, ids, clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createValidateInlineCategoryAndToggleViewMode_worksEndToEnd() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "exercises_vm.preferences_pb") },
        )
        val prefsRepository = DataStorePreferencesRepository(dataStore)
        val viewModel = ExercisesViewModel(exerciseRepository, categoryRepository, prefsRepository)

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        val initialState = viewModel.uiState.awaitState { !it.isLoading }
        assertEquals(0, initialState.totalExerciseCount)
        assertEquals(ListViewMode.LIST, initialState.viewMode)

        // Open editor and test blank validation
        viewModel.onOpenCreateEditor()
        viewModel.onSaveEditor()
        val blankErrorState = viewModel.uiState.awaitState { it.editor?.nameError != null }
        assertNotNull(blankErrorState.editor?.nameError)

        // Create inline category from Exercise editor -> auto-selected (PRD §5.2)
        viewModel.onOpenInlineCategoryDialog()
        viewModel.onInlineCategoryNameChange("Chest")
        viewModel.onConfirmInlineCategory()
        val stateAfterInlineCat = viewModel.uiState.awaitState {
            val ed = it.editor
            ed != null && !ed.inlineCategoryDialogOpen && ed.selectedCategoryIds.size == 1
        }
        assertFalse(stateAfterInlineCat.editor!!.inlineCategoryDialogOpen)
        assertEquals(1, stateAfterInlineCat.editor!!.selectedCategoryIds.size)

        // Save exercise
        viewModel.onEditorNameChange("  Bench  Press ")
        viewModel.onEditorTypeChange(ExerciseType.WEIGHTED)
        viewModel.onSaveEditor()

        val afterCreate = viewModel.uiState.awaitState { it.editor == null && it.items.size == 1 }
        assertNull(afterCreate.editor)
        val created = afterCreate.items.first()
        assertEquals("Bench Press", created.exercise.name)
        assertEquals(listOf("Chest"), created.categories.map { it.name })

        // Duplicate normalized name rejected in UI state
        viewModel.onOpenCreateEditor()
        viewModel.onEditorNameChange("bench press")
        viewModel.onSaveEditor()
        val dupErrorState = viewModel.uiState.awaitState { it.editor?.nameError != null }
        assertNotNull(dupErrorState.editor?.nameError)
        viewModel.onDismissEditor()
        viewModel.uiState.awaitState { it.editor == null }

        // Edit exercise type triggers future-only notice flag
        viewModel.onOpenEditEditor(created.exercise)
        viewModel.onEditorTypeChange(ExerciseType.BODYWEIGHT)
        val editNoticeState = viewModel.uiState.awaitState { it.editor?.showTypeChangeNotice == true }
        assertTrue(editNoticeState.editor!!.showTypeChangeNotice)
        viewModel.onDismissEditor()
        viewModel.uiState.awaitState { it.editor == null }

        // Toggle view mode persists to DataStore
        viewModel.onToggleViewMode()
        val cardModeState = viewModel.uiState.awaitState { it.viewMode == ListViewMode.CARD }
        assertEquals(ListViewMode.CARD, cardModeState.viewMode)

        // Archive -> filter out archived -> restore -> permanent delete
        viewModel.onArchiveExercise(created.exercise)
        val archivedState = viewModel.uiState.awaitState {
            it.items.firstOrNull()?.exercise?.lifecycle == EntityLifecycle.ARCHIVED
        }
        assertEquals(EntityLifecycle.ARCHIVED, archivedState.items.first().exercise.lifecycle)

        viewModel.onToggleIncludeArchived()
        val hiddenArchivedState = viewModel.uiState.awaitState { !it.filter.includeArchived && it.items.isEmpty() }
        assertTrue(hiddenArchivedState.items.isEmpty())

        viewModel.onToggleIncludeArchived()
        viewModel.onRestoreExercise(created.exercise)
        val restoredState = viewModel.uiState.awaitState {
            it.items.firstOrNull()?.exercise?.lifecycle == EntityLifecycle.ACTIVE
        }
        assertEquals(EntityLifecycle.ACTIVE, restoredState.items.first().exercise.lifecycle)

        viewModel.onRequestDeleteExercise(created.exercise)
        val confirmState = viewModel.uiState.awaitState { it.pendingDeleteExercise != null }
        assertNotNull(confirmState.pendingDeleteExercise)
        viewModel.onConfirmDeleteExercise()
        val deletedState = viewModel.uiState.awaitState { it.totalExerciseCount == 0 }
        assertEquals(0, deletedState.totalExerciseCount)

        collector.cancel()
    }
}
