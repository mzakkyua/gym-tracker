package com.cycoel.gymtracker.feature.settings

import com.cycoel.gymtracker.domain.model.UserPreferences

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val hasNotificationPermission: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val isApi33OrHigher: Boolean = false,
    val isApi31OrHigher: Boolean = false,
    val hasRunningRestTimer: Boolean = false,
    val showCustomRestDialog: Boolean = false,
    val customMinutesInput: String = "",
    val customSecondsInput: String = "",
    val customDurationError: String? = null,
)

fun formatRestDurationShort(seconds: Int): String {
    val safe = seconds.coerceAtLeast(1)
    val mins = safe / 60
    val secs = safe % 60
    return when {
        mins == 0 -> "${secs}s"
        secs == 0 && mins == 1 -> "60s"
        secs == 0 -> "${mins}m"
        mins == 1 && secs == 30 -> "90s"
        else -> "${mins}m ${secs}s"
    }
}
