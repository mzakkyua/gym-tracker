package com.cycoel.gymtracker.feature.categories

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
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.testing.MainDispatcherRule
import com.cycoel.gymtracker.testing.awaitState
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class CategoriesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: GymTrackerDatabase
    private lateinit var categoryRepository: RoomCategoryRepository
    private lateinit var exerciseRepository: RoomExerciseRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val txRunner = RoomDatabaseTransactionRunner(database)
        val ids = UuidGenerator()
        val clock = SystemClockProvider()
        categoryRepository = RoomCategoryRepository(database.categoryDao(), txRunner, ids, clock)
        exerciseRepository = RoomExerciseRepository(database.exerciseDao(), txRunner, ids, clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun crudCustomReorderAndDeleteSafeguards_workEndToEnd() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "categories_vm.preferences_pb") },
        )
        val prefsRepository = DataStorePreferencesRepository(dataStore)
        val viewModel = CategoriesViewModel(categoryRepository, exerciseRepository, prefsRepository)

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        viewModel.uiState.awaitState { !it.isLoading }

        // Create 3 categories
        listOf("Push", "Legs", "Core").forEachIndexed { idx, name ->
            viewModel.onOpenCreateEditor()
            viewModel.onEditorNameChange(name)
            viewModel.onSaveEditor()
            viewModel.uiState.awaitState { it.editor == null && it.items.size == idx + 1 }
        }

        // Default sort is Alphabetical: Core, Legs, Push
        val afterCreate = viewModel.uiState.awaitState { it.items.size == 3 }
        assertEquals(CategorySortMode.ALPHABETICAL, afterCreate.sortMode)
        assertEquals(listOf("Core", "Legs", "Push"), afterCreate.items.map { it.category.name })

        // Duplicate normalized name rejected
        viewModel.onOpenCreateEditor()
        viewModel.onEditorNameChange("  push ")
        viewModel.onSaveEditor()
        val dupState = viewModel.uiState.awaitState { it.editor?.nameError != null }
        assertNotNull(dupState.editor?.nameError)
        viewModel.onDismissEditor()
        viewModel.uiState.awaitState { it.editor == null }

        // Assign an exercise to Push -> count reflects 1
        val pushCategory = afterCreate.items.first { it.category.name == "Push" }.category
        val bench = exerciseRepository.create("Bench Press", ExerciseType.WEIGHTED, listOf(pushCategory.id))
        val countedState = viewModel.uiState.awaitState { state ->
            state.items.firstOrNull { it.category.id == pushCategory.id }?.exerciseCount == 1
        }
        assertEquals(1, countedState.items.first { it.category.id == pushCategory.id }.exerciseCount)

        // Switch to Custom Order and reorder (move index 2 -> 0)
        viewModel.onSortModeChange(CategorySortMode.CUSTOM)
        val customState = viewModel.uiState.awaitState { it.sortMode == CategorySortMode.CUSTOM }
        val beforeReorder = customState.items.map { it.category.name }
        val expectedAfterReorder = listOf(beforeReorder[2], beforeReorder[0], beforeReorder[1])
        viewModel.onMoveCategory(fromIndex = 2, toIndex = 0)
        val reorderedState = viewModel.uiState.awaitState {
            it.items.map { item -> item.category.name } == expectedAfterReorder
        }
        assertEquals(expectedAfterReorder, reorderedState.items.map { it.category.name })

        // Rename Push -> Upper Push
        viewModel.onOpenRenameEditor(pushCategory)
        viewModel.onEditorNameChange("Upper Push")
        viewModel.onSaveEditor()
        val renamedState = viewModel.uiState.awaitState { state ->
            state.editor == null && state.items.any { it.category.name == "Upper Push" }
        }
        assertNull(renamedState.editor)
        assertEquals("Upper Push", categoryRepository.getById(pushCategory.id)?.name)

        // Delete category: exercise survives without category
        val renamedPush = requireNotNull(categoryRepository.getById(pushCategory.id))
        viewModel.onRequestDeleteCategory(renamedPush)
        viewModel.onConfirmDeleteCategory()
        val afterDeleteState = viewModel.uiState.awaitState { it.items.size == 2 }
        assertEquals(2, afterDeleteState.items.size)
        val benchAfter = requireNotNull(exerciseRepository.getById(bench.id))
        assertEquals(emptyList<String>(), benchAfter.categoryIds)

        collector.cancel()
    }
}
