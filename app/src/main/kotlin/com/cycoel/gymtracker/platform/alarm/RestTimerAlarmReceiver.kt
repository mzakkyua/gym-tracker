package com.cycoel.gymtracker.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import com.cycoel.gymtracker.platform.notification.RestTimerNotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Fires when a scheduled Rest Timer deadline arrives (even while app is backgrounded or swiped away).
 * Marks the persisted timer FINISHED (no auto-restart) and posts a notification respecting preferences.
 */
@AndroidEntryPoint
class RestTimerAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var activeDraftRepository: ActiveDraftRepository
    @Inject lateinit var preferencesRepository: PreferencesRepository
    @Inject lateinit var clockProvider: ClockProvider

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AlarmManagerRestTimerScheduler.ACTION_REST_TIMER_EXPIRED) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val draft = activeDraftRepository.getActiveDraft() ?: return@launch
                if (draft.workoutState != WorkoutDraftState.ACTIVE ||
                    draft.timerStatus != RestTimerStatus.RUNNING
                ) {
                    return@launch
                }

                val now = clockProvider.nowEpochMs()
                val dueAt = draft.timerDueAtEpochMs ?: return@launch
                // Guard against stale alarms from a superseded timer start.
                if (now + CLOCK_TOLERANCE_MS < dueAt) return@launch

                val updated = WorkoutSessionEngine.markTimerFinishedIfDue(draft, maxOf(now, dueAt))
                activeDraftRepository.saveDraft(updated)

                val prefs = preferencesRepository.preferences.first()
                RestTimerNotificationHelper.showRestTimerFinishedNotification(
                    context = appContext,
                    planName = draft.planNameSnapshot,
                    preferences = prefs,
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed handling rest timer expiration", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "RestTimerAlarmReceiver"
        private const val CLOCK_TOLERANCE_MS = 2_000L
    }
}
