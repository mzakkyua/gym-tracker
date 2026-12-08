package com.cycoel.gymtracker.domain.timer

import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.UserPreferences

enum class RestTimerScheduleMode {
    EXACT,
    INEXACT_FALLBACK,
    CANCELLED,
}

/**
 * Platform boundary for scheduling/cancelling Rest Timer deadline alarms and system notifications
 * (PRD §5.6; TA §7). Implementations use AlarmManager (with exact-alarm permission check and
 * graceful fallback) plus a silent chronometer-based ongoing notification, never a perpetual
 * foreground service or WorkManager second ticker.
 */
interface RestTimerScheduler {
    fun schedule(dueAtEpochMs: Long): RestTimerScheduleMode
    fun cancel()
    fun canScheduleExactAlarms(): Boolean
    fun hasNotificationPermission(): Boolean

    /** Posts or updates the live status-bar/shade countdown notification until [dueAtEpochMs]. */
    fun showOngoingNotification(
        dueAtEpochMs: Long,
        planName: String,
        language: AppLanguage = AppLanguage.INDONESIAN,
    ) = Unit

    /** Dismisses any active ongoing countdown notification. */
    fun cancelOngoingNotification() = Unit

    /** Fires the Rest Timer completion notification (respecting audio/vibration/visual preferences). */
    fun notifyTimerFinished(
        planName: String,
        preferences: UserPreferences,
    ) = Unit
}
