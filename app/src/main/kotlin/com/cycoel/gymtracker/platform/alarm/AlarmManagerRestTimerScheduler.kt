package com.cycoel.gymtracker.platform.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.cycoel.gymtracker.MainActivity
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.platform.notification.RestTimerNotificationHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AlarmManager-backed [RestTimerScheduler] (PRD §5.6; TA §7).
 *
 * Uses exact alarms only after checking [AlarmManager.canScheduleExactAlarms] on Android 12+;
 * falls back gracefully to inexact RTC wakeup alarm when exact alarm permission is denied.
 * Never starts a permanent foreground service.
 */
@Singleton
class AlarmManagerRestTimerScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : RestTimerScheduler {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    override fun canScheduleExactAlarms(): Boolean {
        val am = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun hasNotificationPermission(): Boolean =
        RestTimerNotificationHelper.hasNotificationPermission(context)

    override fun schedule(dueAtEpochMs: Long): RestTimerScheduleMode {
        val am = alarmManager ?: return RestTimerScheduleMode.INEXACT_FALLBACK
        val pendingIntent = buildAlarmPendingIntent(PendingIntent.FLAG_UPDATE_CURRENT)
            ?: return RestTimerScheduleMode.INEXACT_FALLBACK

        RestTimerNotificationHelper.cancelNotification(context)

        return if (canScheduleExactAlarms()) {
            try {
                val showIntent = buildShowAlarmPendingIntent()
                am.setAlarmClock(
                    AlarmManager.AlarmClockInfo(dueAtEpochMs, showIntent),
                    pendingIntent,
                )
                RestTimerScheduleMode.EXACT
            } catch (se: SecurityException) {
                Log.w(TAG, "Exact alarm rejected by system; falling back to inexact alarm.", se)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAtEpochMs, pendingIntent)
                RestTimerScheduleMode.INEXACT_FALLBACK
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAtEpochMs, pendingIntent)
            RestTimerScheduleMode.INEXACT_FALLBACK
        }
    }

    override fun cancel() {
        val am = alarmManager ?: return
        val existing = buildAlarmPendingIntent(PendingIntent.FLAG_NO_CREATE)
        if (existing != null) {
            am.cancel(existing)
            existing.cancel()
        }
        RestTimerNotificationHelper.cancelNotification(context)
    }

    override fun showOngoingNotification(
        dueAtEpochMs: Long,
        planName: String,
        language: AppLanguage,
    ) {
        RestTimerNotificationHelper.showOngoingRestTimerNotification(
            context = context,
            dueAtEpochMs = dueAtEpochMs,
            planName = planName,
            language = language,
        )
    }

    override fun cancelOngoingNotification() {
        RestTimerNotificationHelper.cancelOngoingNotification(context)
    }

    override fun notifyTimerFinished(
        planName: String,
        preferences: UserPreferences,
    ) {
        RestTimerNotificationHelper.showRestTimerFinishedNotification(
            context = context,
            planName = planName,
            preferences = preferences,
        )
    }

    private fun buildShowAlarmPendingIntent(): PendingIntent? {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW_ALARM,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildAlarmPendingIntent(extraFlags: Int): PendingIntent? {
        val intent = Intent(context, RestTimerAlarmReceiver::class.java).apply {
            action = ACTION_REST_TIMER_EXPIRED
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REST_TIMER,
            intent,
            extraFlags or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val TAG = "RestTimerScheduler"
        const val ACTION_REST_TIMER_EXPIRED = "com.cycoel.gymtracker.action.REST_TIMER_EXPIRED"
        const val ACTION_REST_TIMER_SKIP = "com.cycoel.gymtracker.action.REST_TIMER_SKIP"
        private const val REQUEST_CODE_REST_TIMER = 3101
        private const val REQUEST_CODE_SHOW_ALARM = 3104
    }
}
