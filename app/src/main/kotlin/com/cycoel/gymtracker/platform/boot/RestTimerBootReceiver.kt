package com.cycoel.gymtracker.platform.boot

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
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
 * Restores an active Rest Timer alarm after device reboot from persisted ActiveWorkoutDraft
 * (PRD §5.6; TA §7). If the deadline already passed during reboot, marks the timer finished
 * and posts the completion notification when permitted.
 */
@AndroidEntryPoint
class RestTimerBootReceiver : BroadcastReceiver() {

    @Inject lateinit var activeDraftRepository: ActiveDraftRepository
    @Inject lateinit var preferencesRepository: PreferencesRepository
    @Inject lateinit var restTimerScheduler: RestTimerScheduler
    @Inject lateinit var clockProvider: ClockProvider

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isExactAlarmStateChanged =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            !isExactAlarmStateChanged
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                recoverAfterBoot(
                    appContext = appContext,
                    activeDraftRepository = activeDraftRepository,
                    preferencesRepository = preferencesRepository,
                    restTimerScheduler = restTimerScheduler,
                    clockProvider = clockProvider,
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed restoring rest timer after boot", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "RestTimerBootReceiver"

        internal suspend fun recoverAfterBoot(
            appContext: Context,
            activeDraftRepository: ActiveDraftRepository,
            preferencesRepository: PreferencesRepository,
            restTimerScheduler: RestTimerScheduler,
            clockProvider: ClockProvider,
        ) {
            val draft = activeDraftRepository.getActiveDraft() ?: return
            if (draft.workoutState != WorkoutDraftState.ACTIVE ||
                draft.timerStatus != RestTimerStatus.RUNNING
            ) {
                return
            }

            val dueAt = draft.timerDueAtEpochMs ?: return
            val now = clockProvider.nowEpochMs()
            val prefs = preferencesRepository.preferences.first()
            if (dueAt > now) {
                restTimerScheduler.schedule(dueAt)
                restTimerScheduler.showOngoingNotification(
                    dueAtEpochMs = dueAt,
                    planName = draft.planNameSnapshot,
                    language = prefs.language,
                )
            } else {
                val finished = WorkoutSessionEngine.markTimerFinishedIfDue(draft, now)
                activeDraftRepository.saveDraft(finished)
                RestTimerNotificationHelper.showRestTimerFinishedNotification(
                    context = appContext,
                    planName = draft.planNameSnapshot,
                    preferences = prefs,
                )
            }
        }
    }
}
