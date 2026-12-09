package com.cycoel.gymtracker.feature.session

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.domain.model.WorkoutPlanExercise
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutPlanRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.timer.RestTimerExpirationCoordinator
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.FinalizeWorkoutSessionUseCase
import com.cycoel.gymtracker.testing.MainDispatcherRule
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutSessionViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeClock(var now: Long = 10_000L) : ClockProvider {
        override fun nowEpochMs(): Long = now
        override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "vm_id_${++n}"
    }

    private class FakeRestTimerScheduler : RestTimerScheduler {
        var exactAlarmAllowed: Boolean = true
        var scheduledDueAt: Long? = null
        var scheduleCount: Int = 0
        var lastScheduleMode: RestTimerScheduleMode? = null
        var ongoingDueAt: Long? = null
        var ongoingPlanName: String? = null
        var finishedNotifyCount: Int = 0
        var lastFinishedPrefs: UserPreferences? = null
        var cancelCount: Int = 0
        override fun schedule(dueAtEpochMs: Long): RestTimerScheduleMode {
            scheduledDueAt = dueAtEpochMs
            scheduleCount++
            val mode = if (exactAlarmAllowed) RestTimerScheduleMode.EXACT else RestTimerScheduleMode.INEXACT_FALLBACK
            lastScheduleMode = mode
            return mode
        }
        override fun cancel() {
            scheduledDueAt = null
            ongoingDueAt = null
            ongoingPlanName = null
            cancelCount++
        }
        override fun canScheduleExactAlarms(): Boolean = exactAlarmAllowed
        override fun hasNotificationPermission(): Boolean = true
        override fun showOngoingNotification(
            dueAtEpochMs: Long,
            planName: String,
            language: AppLanguage,
        ) {
            ongoingDueAt = dueAtEpochMs
            ongoingPlanName = planName
        }
        override fun cancelOngoingNotification() {
            ongoingDueAt = null
            ongoingPlanName = null
        }
        override fun notifyTimerFinished(planName: String, preferences: UserPreferences) {
            finishedNotifyCount++
            lastFinishedPrefs = preferences
            ongoingDueAt = null
        }
    }

    private class FakeDraftRepo : ActiveDraftRepository {
        val state = MutableStateFlow<ActiveWorkoutDraft?>(null)
        override fun observeActiveDraft(): Flow<ActiveWorkoutDraft?> = state
        override suspend fun getActiveDraft(): ActiveWorkoutDraft? = state.value
        override suspend fun saveDraft(draft: ActiveWorkoutDraft) { state.value = draft }
        override suspend fun clearDraft() { state.value = null }
    }

    private class FakeSessionRepo : WorkoutSessionRepository {
        val sessions = MutableStateFlow<List<WorkoutSession>>(emptyList())
        override fun observeAll(): Flow<List<WorkoutSession>> = sessions
        override suspend fun getAll(): List<WorkoutSession> = sessions.value
        override fun observeById(sessionId: String): Flow<WorkoutSession?> =
            sessions.map { list -> list.firstOrNull { it.id == sessionId } }
        override suspend fun getById(sessionId: String): WorkoutSession? =
            sessions.value.firstOrNull { it.id == sessionId }
        override suspend fun getPreviousPerformanceByExerciseIds(exerciseIds: List<String>): Map<String, WorkoutSessionExercise> =
            emptyMap()
        override suspend fun saveSession(session: WorkoutSession) { sessions.value = sessions.value + session }
        override suspend fun updateSession(session: WorkoutSession) {
            sessions.value = sessions.value.map { if (it.id == session.id) session else it }
        }
        override suspend fun deleteSession(sessionId: String) {
            sessions.value = sessions.value.filterNot { it.id == sessionId }
        }
    }

    private class FakePrRepo : PersonalRecordRepository {
        val prs = MutableStateFlow<List<PersonalRecordProjection>>(emptyList())
        override fun observeAll(): Flow<List<PersonalRecordProjection>> = prs
        override fun observeForExercise(exerciseId: String): Flow<List<PersonalRecordProjection>> =
            prs.map { list -> list.filter { it.exerciseId == exerciseId } }
        override suspend fun getForExercise(exerciseId: String): List<PersonalRecordProjection> =
            prs.value.filter { it.exerciseId == exerciseId }
        override suspend fun getByExerciseAndType(exerciseId: String, recordType: PersonalRecordType): PersonalRecordProjection? =
            prs.value.firstOrNull { it.exerciseId == exerciseId && it.recordType == recordType }
        override suspend fun replaceForExercise(exerciseId: String, projections: List<PersonalRecordProjection>) {
            prs.value = prs.value.filterNot { it.exerciseId == exerciseId } + projections
        }
        override suspend fun replaceAll(projections: List<PersonalRecordProjection>) { prs.value = projections }
        override suspend fun clearAll() { prs.value = emptyList() }
    }

    private class FakePrefsRepo : PreferencesRepository {
        val state = MutableStateFlow(UserPreferences())
        override val preferences: Flow<UserPreferences> = state
        override suspend fun setLanguage(language: AppLanguage) { state.value = state.value.copy(language = language) }
        override suspend fun setTheme(theme: AppTheme) { state.value = state.value.copy(theme = theme) }
        override suspend fun setWeightUnit(weightUnit: WeightUnit) { state.value = state.value.copy(weightUnit = weightUnit) }
        override suspend fun setDefaultRestDurationSeconds(seconds: Int) {
            state.value = state.value.copy(defaultRestDurationSeconds = seconds)
        }
        override suspend fun setAutoStartRestTimer(enabled: Boolean) {
            state.value = state.value.copy(autoStartRestTimer = enabled)
        }
        override suspend fun setRestTimerAudioEnabled(enabled: Boolean) {
            state.value = state.value.copy(restTimerAudioEnabled = enabled)
        }
        override suspend fun setRestTimerVisualEnabled(enabled: Boolean) {}
        override suspend fun setRestTimerVibrationEnabled(enabled: Boolean) {}
        override suspend fun setExerciseListViewMode(mode: ListViewMode) {}
        override suspend fun setHistoryListViewMode(mode: ListViewMode) {}
        override suspend fun setCategorySortMode(mode: CategorySortMode) {}
        override suspend fun setOnboardingCompleted(completed: Boolean) {}
    }

    private class FakePlanRepo(private val plan: WorkoutPlan) : WorkoutPlanRepository {
        override fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<WorkoutPlan>> =
            MutableStateFlow(listOf(plan).filter { it.lifecycle == lifecycle })
        override fun observeActiveAndArchived(): Flow<List<WorkoutPlan>> = MutableStateFlow(listOf(plan))
        override suspend fun getById(id: String): WorkoutPlan? = plan.takeIf { it.id == id }
        override suspend fun create(name: String, orderedExerciseIds: List<String>): WorkoutPlan = plan
        override suspend fun update(id: String, name: String, orderedExerciseIds: List<String>): WorkoutPlan = plan
        override suspend fun archive(id: String) {}
        override suspend fun restore(id: String) {}
        override suspend fun deletePermanently(id: String) {}
    }

    private val passThroughTx = object : DatabaseTransactionRunner {
        override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
    }

    private fun testPlan(): WorkoutPlan {
        val bench = Exercise("e1", "Bench Press", "bench press", ExerciseType.WEIGHTED, EntityLifecycle.ACTIVE, 1, 1)
        return WorkoutPlan(
            id = "p1",
            name = "Push Day",
            lifecycle = EntityLifecycle.ACTIVE,
            createdAtEpochMs = 1,
            updatedAtEpochMs = 1,
            exercises = listOf(WorkoutPlanExercise("pe1", "p1", "e1", 0, 1, bench)),
        )
    }

    @Test
    fun coordinator_startsPlan_blocksConflictingStart_andPromptsLaunchRecovery() = runTest {
        val draftRepo = FakeDraftRepo()
        val planRepo = FakePlanRepo(testPlan())
        val prefsRepo = FakePrefsRepo()
        val scheduler = FakeRestTimerScheduler()
        val clock = FakeClock()
        val ids = SeqIds()

        val coordinator = AppSessionCoordinatorViewModel(
            draftRepo, planRepo, prefsRepo, scheduler, ids, clock,
        )
        val collectJob = backgroundScope.launch { coordinator.uiState.collect {} }
        advanceUntilIdle()

        assertFalse(coordinator.uiState.value.hasDraft)
        assertFalse(coordinator.uiState.value.showLaunchRecoveryDialog)

        coordinator.onStartWorkoutFromPlan("p1")
        advanceUntilIdle()
        assertTrue(coordinator.uiState.value.hasDraft)
        assertTrue(coordinator.uiState.value.isWorkoutActive)
        assertEquals("Push Day", coordinator.uiState.value.draftPlanName)

        // Starting another plan while draft exists opens conflict guard
        coordinator.onStartWorkoutFromPlan("p1")
        advanceUntilIdle()
        assertEquals("Push Day", coordinator.uiState.value.conflictDraftPlanName)

        // New coordinator instance (simulating app relaunch) sees persisted draft -> shows launch recovery dialog
        val relaunchedCoordinator = AppSessionCoordinatorViewModel(
            draftRepo, planRepo, prefsRepo, scheduler, ids, clock,
        )
        val collectJob2 = backgroundScope.launch { relaunchedCoordinator.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(relaunchedCoordinator.uiState.value.showLaunchRecoveryDialog)

        relaunchedCoordinator.onRequestDiscardDraft()
        advanceUntilIdle()
        assertTrue(relaunchedCoordinator.uiState.value.showDiscardConfirmDialog)

        relaunchedCoordinator.onConfirmDiscardDraft()
        advanceUntilIdle()
        assertFalse(relaunchedCoordinator.uiState.value.hasDraft)
        assertNull(draftRepo.getActiveDraft())
        assertTrue(scheduler.cancelCount > 0)

        collectJob.cancel()
        collectJob2.cancel()
    }

    @Test
    fun activeWorkoutAndSummaryViewModels_executeFullLogPauseResumeAndSaveWorkflow() = runTest {
        val draftRepo = FakeDraftRepo()
        val sessionRepo = FakeSessionRepo()
        val prRepo = FakePrRepo()
        val prefsRepo = FakePrefsRepo()
        val planRepo = FakePlanRepo(testPlan())
        val scheduler = FakeRestTimerScheduler()
        val clock = FakeClock(50_000L)
        val ids = SeqIds()

        val coordinator = AppSessionCoordinatorViewModel(draftRepo, planRepo, prefsRepo, scheduler, ids, clock)
        coordinator.onStartWorkoutFromPlan("p1")
        runCurrent()

        val expirationCoordinator = RestTimerExpirationCoordinator(draftRepo, prefsRepo, scheduler, clock)
        val activeVm = ActiveWorkoutViewModel(
            draftRepo,
            sessionRepo,
            prefsRepo,
            scheduler,
            expirationCoordinator,
            ids,
            clock,
        )
        val job1 = backgroundScope.launch { activeVm.uiState.collect {} }
        runCurrent()

        val ex = activeVm.uiState.value.exercises.single()
        val set1 = ex.sets.single()

        // Buffer decimal typing mid-input without snapping
        activeVm.onWeightInputChange(ex.id, set1.id, "82.")
        runCurrent()
        assertEquals("82.", activeVm.uiState.value.exercises.single().sets.single().weightText)

        activeVm.onWeightInputChange(ex.id, set1.id, "82.5")
        activeVm.onRepsInputChange(ex.id, set1.id, "8")
        runCurrent()

        // Complete set -> schedules rest timer alarm
        activeVm.onToggleCompleteSet(ex.id, set1.id)
        runCurrent()
        assertTrue(activeVm.uiState.value.exercises.single().sets.single().isCompleted)
        assertEquals(RestTimerStatus.RUNNING, activeVm.uiState.value.restTimer.status)
        assertNotNull(scheduler.scheduledDueAt)

        // Apply default rest duration does not alter currently running timer
        val dueBefore = scheduler.scheduledDueAt
        activeVm.onApplyDefaultRestDuration(90)
        runCurrent()
        assertEquals(90, prefsRepo.preferences.first().defaultRestDurationSeconds)
        assertEquals(dueBefore, draftRepo.getActiveDraft()!!.timerDueAtEpochMs)

        // Pause workout -> cancels alarm and enters PAUSED state
        clock.now += 20_000L
        activeVm.onPauseWorkout()
        runCurrent()
        assertEquals(WorkoutDraftState.PAUSED, activeVm.uiState.value.workoutState)
        assertNull(scheduler.scheduledDueAt)

        // Resume workout -> reschedules remaining timer alarm
        clock.now += 60_000L
        activeVm.onResumeWorkout()
        runCurrent()
        assertEquals(WorkoutDraftState.ACTIVE, activeVm.uiState.value.workoutState)
        assertNotNull(scheduler.scheduledDueAt)
        assertEquals(scheduler.scheduledDueAt, scheduler.ongoingDueAt)
        assertEquals("Push Day", scheduler.ongoingPlanName)

        // Toggle quick sound off & back on from Rest Timer sheet
        assertTrue(activeVm.uiState.value.restTimer.isSoundEnabled)
        activeVm.onToggleRestTimerSound(false)
        runCurrent()
        assertFalse(activeVm.uiState.value.restTimer.isSoundEnabled)
        assertFalse(prefsRepo.state.value.restTimerAudioEnabled)
        activeVm.onToggleRestTimerSound(true)
        runCurrent()
        assertTrue(activeVm.uiState.value.restTimer.isSoundEnabled)

        // Add set 2 -> auto-copies previous set values (82.5 kg x 8, unchecked) so Summary triggers Option 2 warning
        activeVm.onAddSet(ex.id)
        runCurrent()
        val setsAfterAdd = activeVm.uiState.value.exercises.single().sets
        assertEquals(2, setsAfterAdd.size)
        assertEquals("82.5", setsAfterAdd[1].weightText)
        assertEquals("8", setsAfterAdd[1].repsText)
        assertFalse(setsAfterAdd[1].isCompleted)

        // Open Summary and verify Option 2 unchecked-sets warning & ignore-unchecked save
        val finalizeUseCase = FinalizeWorkoutSessionUseCase(passThroughTx, draftRepo, sessionRepo, prRepo, ids, clock)
        val summaryVm = WorkoutSummaryViewModel(
            draftRepo, prRepo, prefsRepo, finalizeUseCase, scheduler, ids, clock,
        )
        val job2 = backgroundScope.launch { summaryVm.uiState.collect {} }
        runCurrent()

        assertTrue(summaryVm.uiState.value.canSave)
        assertEquals(2, summaryVm.uiState.value.totalValidSets)
        assertEquals(1, summaryVm.uiState.value.autoCompletedValidCount)
        assertEquals(1, summaryVm.uiState.value.checkedValidSetCount)
        assertEquals(0, summaryVm.uiState.value.ignoredRowCount)

        summaryVm.onRequestSave()
        runCurrent()
        assertTrue(summaryVm.uiState.value.showUncompletedSetsDialog)

        summaryVm.onConfirmSave(includeUncompletedValidSets = false)
        runCurrent()
        assertTrue(summaryVm.uiState.value.isSaved)
        assertEquals(1, sessionRepo.sessions.value.size)
        assertEquals(1, sessionRepo.sessions.value.single().exercises.single().sets.size)
        assertNull(draftRepo.getActiveDraft())
        assertTrue(summaryVm.uiState.value.newRecords.isNotEmpty())

        job1.cancel()
        job2.cancel()
    }

    @Test
    fun formatPresetLabel_matchesDesignAndPrdPresetLabels() {
        val labels = com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine.REST_TIMER_PRESETS_SECONDS
            .map { ActiveWorkoutViewModel.formatPresetLabel(it) }
        assertEquals(listOf("30s", "60s", "90s", "2m", "3m", "5m"), labels)
        assertEquals("02:30", ActiveWorkoutViewModel.formatPresetLabel(150))
    }

    @Test
    fun restTimerExpirationCoordinator_isIdempotent_andFiresStrictlyOnce() = runTest {
        val draftRepo = FakeDraftRepo()
        val prefsRepo = FakePrefsRepo()
        val planRepo = FakePlanRepo(testPlan())
        val scheduler = FakeRestTimerScheduler()
        val clock = FakeClock(100_000L)
        val ids = SeqIds()

        val coordinator = AppSessionCoordinatorViewModel(draftRepo, planRepo, prefsRepo, scheduler, ids, clock)
        coordinator.onStartWorkoutFromPlan("p1")
        runCurrent()

        val running = com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine.startRestTimer(
            draft = draftRepo.getActiveDraft()!!,
            durationSeconds = 30,
            nowEpochMs = clock.now,
            forceRestart = true,
        ) as com.cycoel.gymtracker.domain.workout.StartTimerOutcome.Started
        draftRepo.saveDraft(running.updatedDraft)

        val expirationCoordinator = RestTimerExpirationCoordinator(draftRepo, prefsRepo, scheduler, clock)

        // Not due yet
        assertFalse(expirationCoordinator.completeIfDue())
        assertEquals(0, scheduler.finishedNotifyCount)

        // Advance past deadline -> completes once; second call is a no-op
        clock.now += 30_000L
        assertTrue(expirationCoordinator.completeIfDue())
        assertFalse(expirationCoordinator.completeIfDue())
        assertEquals(1, scheduler.finishedNotifyCount)
        assertEquals(RestTimerStatus.FINISHED, draftRepo.getActiveDraft()!!.timerStatus)
    }

    @Test
    fun activeWorkoutViewModel_reschedulesToExactOnPermissionGrant_andFiresInProcessWhenBackgrounded() = runTest {
        val draftRepo = FakeDraftRepo()
        val sessionRepo = FakeSessionRepo()
        val prefsRepo = FakePrefsRepo()
        val planRepo = FakePlanRepo(testPlan())
        val scheduler = FakeRestTimerScheduler().apply { exactAlarmAllowed = false }
        val clock = FakeClock(200_000L)
        val ids = SeqIds()

        val coordinator = AppSessionCoordinatorViewModel(draftRepo, planRepo, prefsRepo, scheduler, ids, clock)
        coordinator.onStartWorkoutFromPlan("p1")
        runCurrent()

        val expirationCoordinator = RestTimerExpirationCoordinator(draftRepo, prefsRepo, scheduler, clock)
        val activeVm = ActiveWorkoutViewModel(
            draftRepo,
            sessionRepo,
            prefsRepo,
            scheduler,
            expirationCoordinator,
            ids,
            clock,
        )
        val collectJob = backgroundScope.launch { activeVm.uiState.collect {} }
        runCurrent()

        // Start 10s timer while exact alarm is denied -> falls back to INEXACT_FALLBACK
        activeVm.onStartRestTimerManual(durationSeconds = 10)
        runCurrent()
        assertEquals(RestTimerScheduleMode.INEXACT_FALLBACK, scheduler.lastScheduleMode)
        assertFalse(activeVm.uiState.value.restTimer.isExactAlarmAvailable)
        assertTrue(activeVm.uiState.value.restTimer.showInexactFallbackNotice)
        val schedulesBeforeGrant = scheduler.scheduleCount

        // User grants Exact Alarm in Settings and returns to app -> immediately reschedules as EXACT
        scheduler.exactAlarmAllowed = true
        activeVm.onRefreshPermissions()
        runCurrent()
        assertEquals(schedulesBeforeGrant + 1, scheduler.scheduleCount)
        assertEquals(RestTimerScheduleMode.EXACT, scheduler.lastScheduleMode)
        assertTrue(activeVm.uiState.value.restTimer.isExactAlarmAvailable)
        assertFalse(activeVm.uiState.value.restTimer.showInexactFallbackNotice)

        // Simulate user exiting the app (UI stops collecting uiState, stopping tickerFlow)
        collectJob.cancel()
        runCurrent()

        // Deadline elapses while backgrounded with process alive -> single-shot watcher fires once
        clock.now += 10_000L
        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(1, scheduler.finishedNotifyCount)
        assertEquals(RestTimerStatus.FINISHED, draftRepo.getActiveDraft()!!.timerStatus)
    }
}
