package com.cycoel.gymtracker.feature.analytics

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateRangePreset
import com.cycoel.gymtracker.domain.analytics.DashboardPeriod
import com.cycoel.gymtracker.domain.analytics.ExerciseProgressMetric
import com.cycoel.gymtracker.domain.history.DeleteWorkoutSessionUseCase
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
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
import com.cycoel.gymtracker.feature.dashboard.DashboardViewModel
import com.cycoel.gymtracker.testing.MainDispatcherRule
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardAndAnalyticsViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val utc = ZoneId.of("UTC")

    private class FakeClock(private val date: LocalDate) : ClockProvider {
        override fun nowEpochMs(): Long = date.atTime(12, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "m5_id_${++n}"
    }

    private class FakeTx : DatabaseTransactionRunner {
        override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
    }

    private class FakeSessionRepo(initial: List<WorkoutSession>) : WorkoutSessionRepository {
        val state = MutableStateFlow(initial)
        override fun observeAll(): Flow<List<WorkoutSession>> = state
        override suspend fun getAll(): List<WorkoutSession> = state.value
        override fun observeById(sessionId: String): Flow<WorkoutSession?> =
            state.map { it.firstOrNull { s -> s.id == sessionId } }
        override suspend fun getById(sessionId: String): WorkoutSession? =
            state.value.firstOrNull { it.id == sessionId }
        override suspend fun getPreviousPerformanceByExerciseIds(exerciseIds: List<String>) =
            emptyMap<String, WorkoutSessionExercise>()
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
            state.map { it.filter { e -> e.lifecycle == lifecycle } }
        override fun observeActiveAndArchived(): Flow<List<Exercise>> = state
        override suspend fun getById(id: String): Exercise? = state.value.firstOrNull { it.id == id }
        override suspend fun isNameReserved(normalizedName: String, excludeExerciseId: String?) = false
        override suspend fun create(name: String, type: ExerciseType, categoryIds: List<String>) = error("unused")
        override suspend fun update(id: String, name: String, type: ExerciseType, categoryIds: List<String>) = error("unused")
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
        override suspend fun getForExercise(exerciseId: String) = state.value.filter { it.exerciseId == exerciseId }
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
        override suspend fun setLanguage(language: AppLanguage) = Unit
        override suspend fun setTheme(theme: AppTheme) = Unit
        override suspend fun setWeightUnit(weightUnit: WeightUnit) { state.value = state.value.copy(weightUnit = weightUnit) }
        override suspend fun setDefaultRestDurationSeconds(seconds: Int) = Unit
        override suspend fun setAutoStartRestTimer(enabled: Boolean) = Unit
        override suspend fun setRestTimerAudioEnabled(enabled: Boolean) = Unit
        override suspend fun setRestTimerVisualEnabled(enabled: Boolean) = Unit
        override suspend fun setRestTimerVibrationEnabled(enabled: Boolean) = Unit
        override suspend fun setExerciseListViewMode(mode: ListViewMode) = Unit
        override suspend fun setHistoryListViewMode(mode: ListViewMode) = Unit
        override suspend fun setCategorySortMode(mode: CategorySortMode) = Unit
        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
    }

    private fun makeSession(id: String, date: LocalDate, kg: Double, reps: Int): WorkoutSession {
        val start = date.atTime(LocalTime.of(18, 0)).atZone(utc).toInstant().toEpochMilli()
        return WorkoutSession(
            id = id,
            planId = "p1",
            planNameSnapshot = "Push Day A",
            startedAtEpochMs = start,
            endedAtEpochMs = start + 3_600_000L,
            activeDurationSeconds = 3_480L,
            timezoneId = "UTC",
            utcOffsetSeconds = 0,
            note = "",
            savedAtEpochMs = start + 3_600_000L,
            schemaVersion = 1,
            exercises = listOf(
                WorkoutSessionExercise(
                    id = "${id}_e1",
                    sessionId = id,
                    exerciseId = "ex_bench",
                    exerciseNameSnapshot = "Bench Press",
                    exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                    position = 0,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "${id}_s1",
                            sessionExerciseId = "${id}_e1",
                            position = 0,
                            weightMg = WeightConverter.kgToMg(kg),
                            reps = reps,
                            createdAtEpochMs = start,
                            updatedAtEpochMs = start,
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun dashboardAndAnalyticsViewModels_switchPeriodsTabsLocalOverrides_andRecalculateOnHistoryMutation() =
        runTest {
            val s1 = makeSession("s1", LocalDate.of(2026, 10, 15), 80.0, 8)
            val s2 = makeSession("s2", LocalDate.of(2026, 11, 23), 90.0, 6)
            val sessionRepo = FakeSessionRepo(listOf(s1, s2))
            val exRepo = FakeExerciseRepo(
                listOf(
                    Exercise(
                        id = "ex_bench",
                        name = "Bench Press",
                        normalizedName = "bench press",
                        type = ExerciseType.WEIGHTED,
                        lifecycle = EntityLifecycle.ACTIVE,
                        createdAtEpochMs = 1L,
                        updatedAtEpochMs = 1L,
                    ),
                ),
            )
            val prefsRepo = FakePrefsRepo()
            val clock = FakeClock(LocalDate.of(2026, 11, 24))
            val deleteUseCase = DeleteWorkoutSessionUseCase(FakeTx(), sessionRepo, FakePrRepo(), SeqIds())
            val coordinator = PendingSessionDeletionCoordinator.createForTest(
                deleteUseCase,
                StandardTestDispatcher(testScheduler),
            )

            val dashVm = DashboardViewModel(sessionRepo, prefsRepo, coordinator, clock)
            val analyticsVm = AnalyticsViewModel(sessionRepo, exRepo, prefsRepo, coordinator, clock)
            val j1 = launch { dashVm.uiState.collect() }
            val j2 = launch { analyticsVm.uiState.collect() }
            runCurrent()

            // Dashboard defaults to THIS_MONTH -> only s2 (Nov 23)
            assertEquals(1, dashVm.uiState.value.workoutCount)
            dashVm.onSelectPeriod(DashboardPeriod.ALL_TIME)
            runCurrent()
            assertEquals(2, dashVm.uiState.value.workoutCount)

            // Analytics: global defaults to M3 (both s1 & s2)
            assertEquals(2, analyticsVm.uiState.value.overallSessions)
            analyticsVm.onSelectTab(AnalyticsTab.PROGRESS)
            runCurrent()
            assertEquals(2, analyticsVm.uiState.value.progressPoints.size)
            assertEquals("80 kg", analyticsVm.uiState.value.previousSessionComparison.valueText)
            assertEquals("90 kg", analyticsVm.uiState.value.bestInRangeComparison.valueText)

            // Local tab override to 7d (only Nov 23 in range; Overall stays on M3 global!)
            analyticsVm.onSelectTabDatePreset(AnalyticsDateRangePreset.D7)
            runCurrent()
            assertTrue(analyticsVm.uiState.value.hasLocalDateOverride)
            assertEquals(1, analyticsVm.uiState.value.progressPoints.size)
            assertEquals(2, analyticsVm.uiState.value.overallSessions) // untouched by Progress override

            // Reset tab override back to global
            analyticsVm.onResetTabDateOverride()
            runCurrent()
            assertFalse(analyticsVm.uiState.value.hasLocalDateOverride)
            assertEquals(2, analyticsVm.uiState.value.progressPoints.size)

            // Switch metric to REPS
            analyticsVm.onSelectMetric(ExerciseProgressMetric.REPS)
            runCurrent()
            assertEquals("8 reps", analyticsVm.uiState.value.bestInRangeComparison.valueText)

            // Records tab & PR Detail sheet
            analyticsVm.onSelectTab(AnalyticsTab.RECORDS)
            runCurrent()
            val maxWeightRow = analyticsVm.uiState.value.prGroups.single().records
                .first { it.recordType == PersonalRecordType.MAX_WEIGHT }
            assertEquals("90 kg", maxWeightRow.valueText)
            assertEquals(2, maxWeightRow.progressionHistory.size)

            analyticsVm.onOpenPrDetail(maxWeightRow.id)
            runCurrent()
            assertNotNull(analyticsVm.uiState.value.selectedPrDetail)

            // Simulate History deletion of s2 -> Dashboard & Analytics PRs recalculate immediately!
            sessionRepo.deleteSession("s2")
            runCurrent()
            assertEquals(1, dashVm.uiState.value.workoutCount)
            val updatedWeightPr = analyticsVm.uiState.value.prGroups.single().records
                .first { it.recordType == PersonalRecordType.MAX_WEIGHT }
            assertEquals("80 kg", updatedWeightPr.valueText)

            j1.cancel()
            j2.cancel()
        }
}
