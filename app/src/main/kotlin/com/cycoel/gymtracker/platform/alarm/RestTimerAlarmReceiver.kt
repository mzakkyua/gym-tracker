package com.cycoel.gymtracker.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.timer.RestTimerExpirationCoordinator
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fires when a scheduled Rest Timer deadline arrives (even while app is backgrounded or swiped away),
 * or when the user taps the Skip action button on the ongoing countdown notification.
 */
@AndroidEntryPoint
class RestTimerAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var activeDraftRepository: ActiveDraftRepository
    @Inject lateinit var restTimerScheduler: RestTimerScheduler
    @Inject lateinit var restTimerExpirationCoordinator: RestTimerExpirationCoordinator
    @Inject lateinit var clockProvider: ClockProvider

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != AlarmManagerRestTimerScheduler.ACTION_REST_TIMER_EXPIRED &&
            action != AlarmManagerRestTimerScheduler.ACTION_REST_TIMER_SKIP
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (action == AlarmManagerRestTimerScheduler.ACTION_REST_TIMER_SKIP) {
                    val draft = activeDraftRepository.getActiveDraft()
                    if (draft != null && draft.workoutState == WorkoutDraftState.ACTIVE) {
                        val skipped = WorkoutSessionEngine.skipRestTimer(draft, clockProvider.nowEpochMs())
                        activeDraftRepository.saveDraft(skipped)
                    }
                    restTimerScheduler.cancel()
                    return@launch
                }

                restTimerExpirationCoordinator.completeIfDue(clockToleranceMs = CLOCK_TOLERANCE_MS)
            } catch (e: Exception) {
                Log.e(TAG, "Failed handling rest timer broadcast action=$action", e)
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
