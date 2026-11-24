package com.cycoel.gymtracker.domain.timer

enum class RestTimerScheduleMode {
    EXACT,
    INEXACT_FALLBACK,
    CANCELLED,
}

/**
 * Platform boundary for scheduling/cancelling Rest Timer deadline alarms (PRD §5.6; TA §7).
 * Implementations use AlarmManager (with exact-alarm permission check and graceful fallback),
 * never a perpetual foreground service or WorkManager second ticker.
 */
interface RestTimerScheduler {
    fun schedule(dueAtEpochMs: Long): RestTimerScheduleMode
    fun cancel()
    fun canScheduleExactAlarms(): Boolean
    fun hasNotificationPermission(): Boolean
}
