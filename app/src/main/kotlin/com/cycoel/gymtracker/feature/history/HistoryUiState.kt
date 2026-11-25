package com.cycoel.gymtracker.feature.history

import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.domain.history.HistoryFilterCriteria
import com.cycoel.gymtracker.domain.history.HistoryFilterOption
import com.cycoel.gymtracker.domain.history.HistorySortOrder
import com.cycoel.gymtracker.domain.history.PendingUndoDeletion
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.WeightUnit
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class HistorySessionItemUi(
    val sessionId: String,
    val planName: String,
    val formattedDate: String,
    val formattedTime: String,
    val formattedDuration: String,
    val exerciseCount: Int,
    val completedExerciseCount: Int,
    val totalSets: Int,
    val formattedVolume: String,
    val prCount: Int,
    val exercisePreview: String,
)

data class HistoryUiState(
    val isLoading: Boolean = true,
    val viewMode: ListViewMode = ListViewMode.CARD,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val criteria: HistoryFilterCriteria = HistoryFilterCriteria(),
    val sessions: List<HistorySessionItemUi> = emptyList(),
    val totalSavedSessionCount: Int = 0,
    val availablePlans: List<HistoryFilterOption> = emptyList(),
    val availableExercises: List<HistoryFilterOption> = emptyList(),
    val pendingUndo: PendingUndoDeletion? = null,
    val deleteConfirmTarget: HistorySessionItemUi? = null,
    val showDateFilterDialog: Boolean = false,
    val showPlanFilterDialog: Boolean = false,
    val showExerciseFilterDialog: Boolean = false,
    val showSortDialog: Boolean = false,
) {
    val selectedPlanLabel: String?
        get() = criteria.selectedPlanKey?.let { key ->
            availablePlans.firstOrNull { it.key == key }?.label
        }

    val selectedExerciseLabel: String?
        get() = criteria.selectedExerciseKey?.let { key ->
            availableExercises.firstOrNull { it.key == key }?.label
        }
}

fun HistorySortOrder.displayLabel(language: AppLanguage = AppLanguage.ENGLISH): String = when (this) {
    HistorySortOrder.NEWEST_FIRST -> AppLocaleManager.pick(language, "Terbaru", "Newest First")
    HistorySortOrder.OLDEST_FIRST -> AppLocaleManager.pick(language, "Terlama", "Oldest First")
    HistorySortOrder.DURATION -> AppLocaleManager.pick(language, "Durasi Terlama", "Duration")
    HistorySortOrder.TOTAL_VOLUME -> AppLocaleManager.pick(language, "Volume Tertinggi", "Total Volume")
}

fun formatCompactDateRange(
    startDate: LocalDate?,
    endDate: LocalDate?,
    language: AppLanguage = AppLanguage.ENGLISH,
): String? {
    if (startDate == null && endDate == null) return null
    val locale = AppLocaleManager.javaLocale(language)
    val fmt = DateTimeFormatter.ofPattern("d MMM", locale)
    return when {
        startDate != null && endDate != null && startDate == endDate -> startDate.format(fmt)
        startDate != null && endDate != null -> "${startDate.format(fmt)}–${endDate.format(fmt)}"
        startDate != null -> AppLocaleManager.pick(language, "Dari ${startDate.format(fmt)}", "From ${startDate.format(fmt)}")
        else -> AppLocaleManager.pick(language, "Hingga ${endDate!!.format(fmt)}", "Until ${endDate!!.format(fmt)}")
    }
}
