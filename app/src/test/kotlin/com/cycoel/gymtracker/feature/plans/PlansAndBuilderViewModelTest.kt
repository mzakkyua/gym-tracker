package com.cycoel.gymtracker.feature.plans

import android.app.Application
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.core.common.UuidGenerator
import com.cycoel.gymtracker.core.time.SystemClockProvider
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.data.repository.RoomCategoryRepository
import com.cycoel.gymtracker.data.repository.RoomExerciseRepository
import com.cycoel.gymtracker.data.repository.RoomWorkoutPlanRepository
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.testing.MainDispatcherRule
import com.cycoel.gymtracker.testing.awaitState
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class PlansAndBuilderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: GymTrackerDatabase
    private lateinit var exerciseRepository: RoomExerciseRepository
    private lateinit var categoryRepository: RoomCategoryRepository
    private lateinit var planRepository: RoomWorkoutPlanRepository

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
        planRepository = RoomWorkoutPlanRepository(
            database.workoutPlanDao(),
            database.exerciseDao(),
            txRunner,
            ids,
            clock,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun planBuilder_createInlineExerciseReorderAndSave_worksEndToEnd() = runTest {
        val bench = exerciseRepository.create("Bench Press", ExerciseType.WEIGHTED)
        val archivedSquat = exerciseRepository.create("Hack Squat", ExerciseType.WEIGHTED)
        exerciseRepository.archive(archivedSquat.id)

        val builderVm = PlanBuilderViewModel(
            savedStateHandle = SavedStateHandle(),
            workoutPlanRepository = planRepository,
            exerciseRepository = exerciseRepository,
            categoryRepository = categoryRepository,
        )
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            builderVm.uiState.collect {}
        }

        // Archived exercise MUST NOT appear in picker (PRD §5.1)
        val loadedPicker = builderVm.uiState.awaitState { it.availableActiveExercises.isNotEmpty() }
        assertEquals(listOf(bench.id), loadedPicker.availableActiveExercises.map { it.exercise.id })

        // Saving empty plan sets both name and exercise validation errors
        builderVm.onSavePlan()
        val errorState = builderVm.uiState.awaitState { it.nameError != null && it.exercisesError != null }
        assertNotNull(errorState.nameError)
        assertNotNull(errorState.exercisesError)
        assertFalse(errorState.savedSuccessfully)

        // Select Bench Press from picker
        builderVm.onPlanNameChange("Push Day A")
        builderVm.onToggleExerciseSelection(bench)

        // Create a brand-new Exercise inline from Plan Builder (PRD §5.3) -> auto-selected!
        builderVm.onOpenInlineExerciseEditor()
        builderVm.onInlineExerciseNameChange("Overhead Press")
        builderVm.onInlineExerciseTypeChange(ExerciseType.WEIGHTED)
        builderVm.onSaveInlineExercise()

        val afterInlineEx = builderVm.uiState.awaitState {
            it.inlineExerciseEditor == null && it.selectedExercises.size == 2
        }
        assertEquals(
            listOf("Bench Press", "Overhead Press"),
            afterInlineEx.selectedExercises.map { it.name },
        )

        // Reorder: move Overhead Press before Bench Press
        builderVm.onMoveExercise(fromIndex = 1, toIndex = 0)
        val reordered = builderVm.uiState.awaitState {
            it.selectedExercises.map { item -> item.name } == listOf("Overhead Press", "Bench Press")
        }
        assertEquals(
            listOf("Overhead Press", "Bench Press"),
            reordered.selectedExercises.map { it.name },
        )

        // Save plan
        builderVm.onSavePlan()
        val savedState = builderVm.uiState.awaitState { it.savedSuccessfully }
        assertTrue(savedState.savedSuccessfully)

        // Verify persisted plan order in PlansViewModel
        val plansVm = PlansViewModel(planRepository)
        val plansCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            plansVm.uiState.collect {}
        }

        val loadedPlans = plansVm.uiState.awaitState { !it.isLoading && it.activePlans.size == 1 }
        val savedPlan = loadedPlans.activePlans.first()
        assertEquals("Push Day A", savedPlan.name)
        assertEquals(
            listOf("Overhead Press", "Bench Press"),
            savedPlan.exercises.map { it.exercise?.name },
        )

        // Archive -> appears in archivedPlans -> Restore -> appears back in activePlans
        plansVm.onArchivePlan(savedPlan)
        val archivedState = plansVm.uiState.awaitState {
            it.activePlans.isEmpty() && it.archivedPlans.size == 1
        }
        assertTrue(archivedState.activePlans.isEmpty())
        assertEquals(1, archivedState.archivedPlans.size)

        plansVm.onRestorePlan(archivedState.archivedPlans.first())
        val restoredState = plansVm.uiState.awaitState { it.activePlans.size == 1 }
        assertEquals(1, restoredState.activePlans.size)

        collector.cancel()
        plansCollector.cancel()
    }

    @Test
    fun planBuilderEditMode_handlesDeletedTombstoneAndReleasesNameOnRemoval() = runTest {
        val bench = exerciseRepository.create("Bench Press", ExerciseType.WEIGHTED)
        val fly = exerciseRepository.create("Cable Fly", ExerciseType.WEIGHTED)
        val plan = planRepository.create("Push Day", listOf(bench.id, fly.id))

        // Permanently delete Cable Fly while still in Push Day -> tombstone with reserved name
        exerciseRepository.deletePermanently(fly.id)
        assertTrue(exerciseRepository.isNameReserved("cable fly"))

        val editVm = PlanBuilderViewModel(
            savedStateHandle = SavedStateHandle(mapOf(PlanBuilderViewModel.ARG_PLAN_ID to plan.id)),
            workoutPlanRepository = planRepository,
            exerciseRepository = exerciseRepository,
            categoryRepository = categoryRepository,
        )
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            editVm.uiState.collect {}
        }

        val loaded = editVm.uiState.awaitState { !it.isLoading && it.selectedExercises.size == 2 }
        val items = loaded.selectedExercises
        assertEquals(2, items.size)
        assertFalse(items[0].isDeletedTombstone)
        assertTrue(items[1].isDeletedTombstone)
        assertEquals("Cable Fly", items[1].name)

        // Remove deleted tombstone from plan and save -> reserved name is released!
        editVm.onRemoveExercise(fly.id)
        editVm.onSavePlan()
        val saved = editVm.uiState.awaitState { it.savedSuccessfully }
        assertTrue(saved.savedSuccessfully)

        assertFalse(exerciseRepository.isNameReserved("cable fly"))
        val updatedPlan = requireNotNull(planRepository.getById(plan.id))
        assertEquals(listOf(bench.id), updatedPlan.exercises.map { it.exerciseId })

        collector.cancel()
    }

    @Test
    fun masterData_persistsAcrossDatabaseCloseAndReopen() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dbFile = File(tempFolder.newFolder(), "restart-persistence.db")
        val ids = UuidGenerator()
        val clock = SystemClockProvider()

        // First "app launch": create categories (with custom order), exercises, and workout plan.
        val db1 = Room.databaseBuilder(context, GymTrackerDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        val planId: String
        try {
            val tx1 = RoomDatabaseTransactionRunner(db1)
            val catRepo1 = RoomCategoryRepository(db1.categoryDao(), tx1, ids, clock)
            val exRepo1 = RoomExerciseRepository(db1.exerciseDao(), tx1, ids, clock)
            val planRepo1 = RoomWorkoutPlanRepository(db1.workoutPlanDao(), db1.exerciseDao(), tx1, ids, clock)

            val catA = catRepo1.create("Push")
            val catB = catRepo1.create("Legs")
            catRepo1.updateCustomOrder(listOf(catB.id, catA.id))

            val ex1 = exRepo1.create("Squat", ExerciseType.WEIGHTED, listOf(catB.id))
            val ex2 = exRepo1.create("Bench Press", ExerciseType.WEIGHTED, listOf(catA.id))
            val createdPlan = planRepo1.create("Full Body", listOf(ex2.id, ex1.id))
            planId = createdPlan.id
        } finally {
            db1.close()
        }

        // Second "app launch": reopen same SQLite file and verify everything persisted identically.
        val db2 = Room.databaseBuilder(context, GymTrackerDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        try {
            val tx2 = RoomDatabaseTransactionRunner(db2)
            val catRepo2 = RoomCategoryRepository(db2.categoryDao(), tx2, ids, clock)
            val planRepo2 = RoomWorkoutPlanRepository(db2.workoutPlanDao(), db2.exerciseDao(), tx2, ids, clock)

            val persistedCategories = catRepo2.observeAll(CategorySortMode.CUSTOM).first()
            assertEquals(listOf("Legs", "Push"), persistedCategories.map { it.name })

            val persistedPlan = requireNotNull(planRepo2.getById(planId))
            assertEquals("Full Body", persistedPlan.name)
            assertEquals(EntityLifecycle.ACTIVE, persistedPlan.lifecycle)
            assertEquals(listOf("Bench Press", "Squat"), persistedPlan.exercises.map { it.exercise?.name })
        } finally {
            db2.close()
        }
    }
}
