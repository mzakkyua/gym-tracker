package com.cycoel.gymtracker.domain.timer

import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single-shot, idempotent coordinator for Rest Timer expiration (PRD §5.6; TA §7).
 *
 * Both [com.cycoel.gymtracker.platform.alarm.RestTimerAlarmReceiver] (background/alarm path) and
 * [com.cycoel.gymtracker.feature.session.ActiveWorkoutViewModel] (foreground/in-process path)
 * funnel completion through this mutex-guarded coordinator so a finished Rest Timer transitions
 * to [RestTimerStatus.FINISHED] and fires its completion notification strictly once.
 */
@Singleton
class RestTimerExpirationCoordinator @Inject constructor(
    private val activeDraftRepository: ActiveDraftRepository,
    private val preferencesRepository: PreferencesRepository,
    private val restTimerScheduler: RestTimerScheduler,
    private val clockProvider: ClockProvider,
) {
    private val mutex = Mutex()

    /**
     * Checks whether the persisted active workout draft has a running Rest Timer whose deadline
     * has arrived (within [clockToleranceMs]). If due, atomically transitions the draft timer to
     * [RestTimerStatus.FINISHED], cancels any pending alarm/ongoing notification, and posts the
     * configured completion notification.
     *
     * @return `true` if this call completed the timer and triggered the finish notification;
     *         `false` if no running timer was due or another caller already completed it.
     */
    suspend fun completeIfDue(clockToleranceMs: Long = 0L): Boolean = mutex.withLock {
        val draft = activeDraftRepository.getActiveDraft()
        if (draft == null ||
            draft.workoutState != WorkoutDraftState.ACTIVE ||
            draft.timerStatus != RestTimerStatus.RUNNING
        ) {
            restTimerScheduler.cancelOngoingNotification()
            return@withLock false
        }

        val dueAt = draft.timerDueAtEpochMs ?: return@withLock false
        val now = clockProvider.nowEpochMs()
        if (now + clockToleranceMs < dueAt) {
            return@withLock false
        }

        val finished = WorkoutSessionEngine.markTimerFinishedIfDue(draft, maxOf(now, dueAt))
        activeDraftRepository.saveDraft(finished)
        restTimerScheduler.cancel()

        val prefs = preferencesRepository.preferences.first()
        restTimerScheduler.notifyTimerFinished(
            planName = draft.planNameSnapshot,
            preferences = prefs,
        )
        return@withLock true
    }
}
