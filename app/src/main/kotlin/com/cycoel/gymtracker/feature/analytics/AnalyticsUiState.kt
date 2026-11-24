package com.cycoel.gymtracker.feature.analytics

import com.cycoel.gymtracker.core.ui.components.BarChartItem
import com.cycoel.gymtracker.core.ui.components.LineChartPoint
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateFilter
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateRangePreset
import com.cycoel.gymtracker.domain.analytics.ExerciseProgressMetric
import com.cycoel.gymtracker.domain.history.HistoryFilterOption
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.WeightUnit
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AnalyticsTab {
    OVERALL,
    PROGRESS,
    VOLUME,
    RECORDS,
}

data class ComparisonStatUi(
    val valueText: String,
    val dateText: String,
    val sessionId: String?,
)

data class ExerciseVolumeRankUi(
    val exerciseKey: String,
    val displayName: String,
    val volumeFormatted: String,
    val sharePercentText: String,
    val shareFraction: Float,
    val sessionCountLabel: String,
)

data class PrProgressionRowUi(
    val sessionId: String,
    val valueText: String,
    val deltaText: String?,
    val dateText: String,
    val planName: String,
    val contextSummary: String,
)

data class PersonalRecordRowUi(
    val id: String,
    val exerciseId: String,
    val exerciseDisplayName: String,
    val recordType: PersonalRecordType,
    val recordLabel: String,
    val valueText: String,
    val dateText: String,
    val fullDateText: String,
    val sourceSessionId: String,
    val sourcePlanName: String,
    val contextSummary: String,
    val isNew: Boolean,
    val progressionHistory: List<PrProgressionRowUi>,
)

data class PersonalRecordGroupUi(
    val exerciseId: String,
    val exerciseDisplayName: String,
    val records: List<PersonalRecordRowUi>,
)

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val totalSavedSessions: Int = 0,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val selectedTab: AnalyticsTab = AnalyticsTab.OVERALL,
    val globalDateFilter: AnalyticsDateFilter = AnalyticsDateFilter(AnalyticsDateRangePreset.M3),
    val activeTabDateFilter: AnalyticsDateFilter = AnalyticsDateFilter(AnalyticsDateRangePreset.M3),
    val hasLocalDateOverride: Boolean = false,
    val showCustomDatePicker: Boolean = false,

    // Overall tab
    val overallSessions: Int = 0,
    val overallExercises: Int = 0,
    val overallSets: Int = 0,
    val overallReps: String = "0",
    val overallVolume: String = "0 kg",
    val overallAvgDuration: String = "0 min",
    val overallFrequencySummary: String = "0.0 / week · 0.0 / month",
    val weeklyFrequencyBars: List<BarChartItem> = emptyList(),

    // Exercise Progress tab
    val exerciseOptions: List<HistoryFilterOption> = emptyList(),
    val selectedExerciseKey: String? = null,
    val selectedExerciseName: String = "",
    val selectedMetric: ExerciseProgressMetric = ExerciseProgressMetric.WEIGHT,
    val progressChartTitle: String = "",
    val progressPoints: List<LineChartPoint> = emptyList(),
    val previousSessionComparison: ComparisonStatUi = ComparisonStatUi("—", "No prior session", null),
    val bestInRangeComparison: ComparisonStatUi = ComparisonStatUi("—", "No data in range", null),

    // Volume tab
    val volumeTotalFormatted: String = "0 kg",
    val volumeAvgPerSessionFormatted: String = "0 kg",
    val volumeHighestSessionValue: String = "—",
    val volumeHighestSessionSubtitle: String = "No eligible sessions",
    val volumeHighestSessionId: String? = null,
    val volumeSessionPoints: List<LineChartPoint> = emptyList(),
    val volumeExerciseBreakdown: List<ExerciseVolumeRankUi> = emptyList(),

    // Personal Records tab
    val prGroups: List<PersonalRecordGroupUi> = emptyList(),
    val selectedPrDetail: PersonalRecordRowUi? = null,
)

fun AnalyticsTab.displayLabel(): String = when (this) {
    AnalyticsTab.OVERALL -> "Overall"
    AnalyticsTab.PROGRESS -> "Progress"
    AnalyticsTab.VOLUME -> "Volume"
    AnalyticsTab.RECORDS -> "Records"
}

fun AnalyticsDateRangePreset.shortLabel(): String = when (this) {
    AnalyticsDateRangePreset.D7 -> "7d"
    AnalyticsDateRangePreset.D30 -> "30d"
    AnalyticsDateRangePreset.M3 -> "3m"
    AnalyticsDateRangePreset.M6 -> "6m"
    AnalyticsDateRangePreset.Y1 -> "1y"
    AnalyticsDateRangePreset.ALL_TIME -> "All"
    AnalyticsDateRangePreset.CUSTOM -> "Custom"
}

fun AnalyticsDateFilter.rangeSubtitle(): String = when (preset) {
    AnalyticsDateRangePreset.D7 -> "7 days"
    AnalyticsDateRangePreset.D30 -> "30 days"
    AnalyticsDateRangePreset.M3 -> "3 months"
    AnalyticsDateRangePreset.M6 -> "6 months"
    AnalyticsDateRangePreset.Y1 -> "1 year"
    AnalyticsDateRangePreset.ALL_TIME -> "All time"
    AnalyticsDateRangePreset.CUSTOM -> {
        val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        val s = customStart?.format(fmt)
        val e = customEnd?.format(fmt)
        when {
            s != null && e != null && s != e -> "$s – $e"
            s != null -> s
            else -> "Custom"
        }
    }
}

fun ExerciseProgressMetric.displayLabel(): String = when (this) {
    ExerciseProgressMetric.WEIGHT -> "Weight"
    ExerciseProgressMetric.REPS -> "Reps"
    ExerciseProgressMetric.VOLUME -> "Volume"
    ExerciseProgressMetric.DURATION -> "Duration"
}
