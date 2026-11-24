package com.cycoel.gymtracker.feature.history

import androidx.lifecycle.SavedStateHandle
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.history.DeleteWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.history.HistorySortOrder
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.history.UpdateWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.feature.calendar.CalendarViewModel
import com.cycoel.gymtracker.feature.history.detail.WorkoutDetailViewModel
import com.cycoel.gymtracker.feature.history.edit.EditWorkoutViewModel
import com.cycoel.gymtracker.testing.MainDispatcherRule
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryAndCalendarViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val utc = ZoneId.of("UTC")

    private class FakeClock(var now: Long) : ClockProvider {
        override fun nowEpochMs(): Long = now
        override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "vm_hist_${++n}"
    }

    private class FakeTxRunner : DatabaseTransactionRunner {
        override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
    }

    private class FakeSessionRepo(initial: List<WorkoutSession>) : WorkoutSessionRepository {
        val state = MutableStateFlow(initial)
        override fun observeAll(): Flow<List<WorkoutSession>> = state
        override suspend fun getAll(): List<WorkoutSession> = state.value
        override fun observeById(sessionId: String): Flow<WorkoutSession?> =
            state.map { list -> list.firstOrNull { it.id == sessionId } }
        override suspend fun getById(sessionId: String): WorkoutSession? =
            state.value.firstOrNull { it.id == sessionId }
        override suspend fun getPreviousPerformanceByExerciseIds(exerciseIds: List<String>) = emptyMap<String, WorkoutSessionExercise>()
        override suspend fun saveSession(session: WorkoutSession) { state.value = state.value + session }
        override suspend fun updateSession(session: WorkoutSession) {
            state.value = state.value.map { if (it.id == session.id) session else it }
        }
        override suspend fun deleteSession(sessionId: String) {
            state.value = state.value.filterNot { it.id == sessionId }
        }
    }

    private class FakeExerciseRepo(initial: List<Exercise>) : ExerciseRepository {
        val state = MutableStateFlow(initial)
        override fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<Exercise>> =
            state.map { it.filter { ex -> ex.lifecycle == lifecycle } }
        override fun observeActiveAndArchived(): Flow<List<Exercise>> = state
        override suspend fun getById(id: String): Exercise? = state.value.firstOrNull { it.id == id }
        override suspend fun isNameReserved(normalizedName: String, excludeExerciseId: String?) = false
        override suspend fun create(name: String, type: ExerciseType, categoryIds: List<String>) =
            error("unused")
        override suspend fun update(id: String, name: String, type: ExerciseType, categoryIds: List<String>) =
            error("unused")
        override suspend fun archive(id: String) = Unit
        override suspend fun restore(id: String) = Unit
        override suspend fun deletePermanently(id: String) = Unit
        override suspend fun releaseUnreferencedTombstoneName(exerciseId: String) = Unit
    }

    private class FakePrRepo : PersonalRecordRepository {
        val state = MutableStateFlow<List<PersonalRecordProjection>>(emptyList())
        override fun observeAll(): Flow<List<PersonalRecordProjection>> = state
        override fun observeForExercise(exerciseId: String): Flow<List<PersonalRecordProjection>> =
            state.map { it.filter { p -> p.exerciseId == exerciseId } }
        override suspend fun getForExercise(exerciseId: String): List<PersonalRecordProjection> =
            state.value.filter { it.exerciseId == exerciseId }
        override suspend fun getByExerciseAndType(exerciseId: String, recordType: PersonalRecordType) =
            state.value.firstOrNull { it.exerciseId == exerciseId && it.recordType == recordType }
        override suspend fun replaceForExercise(exerciseId: String, projections: List<PersonalRecordProjection>) {
            state.value = state.value.filterNot { it.exerciseId == exerciseId } + projections
        }
        override suspend fun replaceAll(projections: List<PersonalRecordProjection>) { state.value = projections }
        override suspend fun clearAll() { state.value = emptyList() }
    }

    private class FakePrefsRepo : PreferencesRepository {
        val state = MutableStateFlow(UserPreferences())
        override val preferences: Flow<UserPreferences> = state
        override suspend fun setLanguage(language: AppLanguage) { state.value = state.value.copy(language = language) }
        override suspend fun setTheme(theme: AppTheme) { state.value = state.value.copy(theme = theme) }
        override suspend fun setWeightUnit(weightUnit: WeightUnit) { state.value = state.value.copy(weightUnit = weightUnit) }
        override suspend fun setDefaultRestDurationSeconds(seconds: Int) = Unit
        override suspend fun setAutoStartRestTimer(enabled: Boolean) = Unit
        override suspend fun setRestTimerAudioEnabled(enabled: Boolean) = Unit
        override suspend fun setRestTimerVisualEnabled(enabled: Boolean) = Unit
        override suspend fun setRestTimerVibrationEnabled(enabled: Boolean) = Unit
        override suspend fun setExerciseListViewMode(mode: ListViewMode) = Unit
        override suspend fun setHistoryListViewMode(mode: ListViewMode) {
            state.value = state.value.copy(historyListViewMode = mode)
        }
        override suspend fun setCategorySortMode(mode: CategorySortMode) = Unit
        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
    }

    private fun buildSession(
        id: String,
        planName: String,
        date: LocalDate,
        startHour: Int,
        weightKg: Double,
        reps: Int,
    ): WorkoutSession {
        val startMs = date.atTime(startHour, 0).atZone(utc).toInstant().toEpochMilli()
        val endMs = date.atTime(startHour + 1, 0).atZone(utc).toInstant().toEpochMilli()
        return WorkoutSession(
            id = id,
            planId = "plan_$planName",
            planNameSnapshot = planName,
            startedAtEpochMs = startMs,
            endedAtEpochMs = endMs,
            activeDurationSeconds = 3_480L,
            timezoneId = "UTC",
            utcOffsetSeconds = 0,
            note = "Felt solid",
            savedAtEpochMs = endMs,
            schemaVersion = 1,
            exercises = listOf(
                WorkoutSessionExercise(
                    id = "${id}_ex1",
                    sessionId = id,
                    exerciseId = "ex_bench",
                    exerciseNameSnapshot = "Bench Press",
                    exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                    position = 0,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "${id}_set1",
                            sessionExerciseId = "${id}_ex1",
                            position = 0,
                            weightMg = WeightConverter.kgToMg(weightKg),
                            reps = reps,
                            createdAtEpochMs = startMs,
                            updatedAtEpochMs = endMs,
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun historyViewModel_togglesViewMode_filtersSorts_andHandlesUndoDelete() = runTest {
        val s1 = buildSession("s1", "Push Day A", LocalDate.of(2026, 11, 11), 18, 80.0, 8)
        val s2 = buildSession("s2", "Pull Day", LocalDate.of(2026, 11, 17), 18, 90.0, 6)

        val sessionRepo = FakeSessionRepo(listOf(s1, s2))
        val exRepo = FakeExerciseRepo(
            listOf(
                Exercise(
                    id = "ex_bench",
                    name = "Barbell Bench Press",
                    normalizedName = "barbell bench press",
                    type = ExerciseType.WEIGHTED,
                    lifecycle = EntityLifecycle.ACTIVE,
                    createdAtEpochMs = 1L,
                    updatedAtEpochMs = 1L,
                ),
            ),
        )
        val prefsRepo = FakePrefsRepo()
        val deleteUseCase = DeleteWorkoutSessionUseCase(FakeTxRunner(), sessionRepo, FakePrRepo(), SeqIds())
        val coordinator = PendingSessionDeletionCoordinator.createForTest(
            deleteUseCase,
            StandardTestDispatcher(testScheduler),
        )

        val vm = HistoryViewModel(sessionRepo, exRepo, prefsRepo, coordinator)
        val collectJob = launch { vm.uiState.collect() }
        runCurrent()

        assertEquals(ListViewMode.CARD, vm.uiState.value.viewMode)
        assertEquals(listOf("s2", "s1"), vm.uiState.value.sessions.map { it.sessionId })

        // Toggle Card -> List
        vm.onToggleViewMode()
        runCurrent()
        assertEquals(ListViewMode.LIST, vm.uiState.value.viewMode)

        // Sort oldest first
        vm.onSelectSortOrder(HistorySortOrder.OLDEST_FIRST)
        runCurrent()
        assertEquals(listOf("s1", "s2"), vm.uiState.value.sessions.map { it.sessionId })

        // Search by Plan name
        vm.onSearchQueryChange("Push")
        runCurrent()
        assertEquals(listOf("s1"), vm.uiState.value.sessions.map { it.sessionId })

        // Request + confirm delete, then Undo
        vm.onRequestDelete(vm.uiState.value.sessions.single())
        runCurrent()
        vm.onConfirmDelete()
        runCurrent()
        assertTrue(vm.uiState.value.sessions.isEmpty())
        assertNotNull(vm.uiState.value.pendingUndo)

        vm.onUndoDelete()
        runCurrent()
        assertEquals(listOf("s1"), vm.uiState.value.sessions.map { it.sessionId })

        collectJob.cancel()
    }

    @Test
    fun detailAndEditViewModels_displayGlobalRename_validateDateTime_andSaveChanges() = runTest {
        val s1 = buildSession("s1", "Push Day A", LocalDate.of(2026, 11, 17), 18, 80.0, 8)
        val sessionRepo = FakeSessionRepo(listOf(s1))
        val exRepo = FakeExerciseRepo(
            listOf(
                Exercise(
                    id = "ex_bench",
                    name = "Flat Barbell Bench",
                    normalizedName = "flat barbell bench",
                    type = ExerciseType.WEIGHTED,
                    lifecycle = EntityLifecycle.ACTIVE,
                    createdAtEpochMs = 1L,
                    updatedAtEpochMs = 1L,
                ),
            ),
        )
        val prefsRepo = FakePrefsRepo()
        val prRepo = FakePrRepo()
        val clock = FakeClock(LocalDate.of(2026, 11, 18).atTime(12, 0).atZone(utc).toInstant().toEpochMilli())
        val deleteUseCase = DeleteWorkoutSessionUseCase(FakeTxRunner(), sessionRepo, prRepo, SeqIds())
        val updateUseCase = UpdateWorkoutSessionUseCase(FakeTxRunner(), sessionRepo, prRepo, SeqIds(), clock)
        val coordinator = PendingSessionDeletionCoordinator.createForTest(
            deleteUseCase,
            StandardTestDispatcher(testScheduler),
        )

        val detailVm = WorkoutDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf(WorkoutDetailViewModel.ARG_SESSION_ID to "s1")),
            workoutSessionRepository = sessionRepo,
            exerciseRepository = exRepo,
            preferencesRepository = prefsRepo,
            deletionCoordinator = coordinator,
        )
        val detailJob = launch { detailVm.uiState.collect() }
        runCurrent()

        assertEquals("Flat Barbell Bench", detailVm.uiState.value.exercises.single().displayName)
        assertTrue(detailVm.uiState.value.exercises.single().sets.single().prBadges.isNotEmpty())

        val editVm = EditWorkoutViewModel(
            savedStateHandle = SavedStateHandle(mapOf(WorkoutDetailViewModel.ARG_SESSION_ID to "s1")),
            workoutSessionRepository = sessionRepo,
            exerciseRepository = exRepo,
            preferencesRepository = prefsRepo,
            updateWorkoutSessionUseCase = updateUseCase,
            idGenerator = SeqIds(),
            clockProvider = clock,
        )
        advanceUntilIdle()

        // Invalid End < Start flags error
        editVm.onEndTimeSelected(17, 30)
        assertNotNull(editVm.uiState.value.dateTimeError)

        // Fix end time, add an empty set -> triggers incomplete sets warning dialog on save
        editVm.onEndTimeSelected(19, 15)
        assertEquals(null, editVm.uiState.value.dateTimeError)
        editVm.onAddSet("s1_ex1")
        editVm.onNoteChange("Updated note")
        editVm.onRequestSave()
        assertTrue(editVm.uiState.value.showIncompleteSetsDialog)
        assertEquals(1, editVm.uiState.value.incompleteIgnoredCount)

        // Confirm save -> persists note & drops empty set
        editVm.onConfirmSaveWithIgnoredSets()
        advanceUntilIdle()
        assertEquals("Updated note", sessionRepo.getById("s1")!!.note)
        assertEquals(1, sessionRepo.getById("s1")!!.exercises.single().sets.size)

        detailJob.cancel()
    }

    @Test
    fun calendarViewModel_navigatesMonths_selectsDate_andListsMultiSessionDay() = runTest {
        val s1 = buildSession("s1", "Core Quick", LocalDate.of(2026, 11, 17), 7, 0.0, 20)
        val s2 = buildSession("s2", "Push Day A", LocalDate.of(2026, 11, 17), 18, 85.0, 6)
        val sessionRepo = FakeSessionRepo(listOf(s1, s2))
        val prefsRepo = FakePrefsRepo()
        val clock = FakeClock(LocalDate.of(2026, 11, 18).atTime(10, 0).atZone(utc).toInstant().toEpochMilli())
        val deleteUseCase = DeleteWorkoutSessionUseCase(FakeTxRunner(), sessionRepo, FakePrRepo(), SeqIds())
        val coordinator = PendingSessionDeletionCoordinator.createForTest(
            deleteUseCase,
            StandardTestDispatcher(testScheduler),
        )

        val vm = CalendarViewModel(sessionRepo, prefsRepo, coordinator, clock)
        val collectJob = launch { vm.uiState.collect() }
        runCurrent()

        assertEquals(YearMonth.of(2026, 11), vm.uiState.value.displayedMonth)
        vm.onSelectDate(LocalDate.of(2026, 11, 17))
        runCurrent()

        assertTrue(vm.uiState.value.showDayBottomSheet)
        assertEquals(2, vm.uiState.value.selectedDateSessions.size)
        assertEquals("Push Day A", vm.uiState.value.selectedDateSessions[0].planName)

        vm.onSelectMonthYear(YearMonth.of(2026, 10))
        runCurrent()
        assertEquals(YearMonth.of(2026, 10), vm.uiState.value.displayedMonth)

        vm.onDismissDaySheet()
        runCurrent()
        assertFalse(vm.uiState.value.showDayBottomSheet)

        collectJob.cancel()
    }
}
