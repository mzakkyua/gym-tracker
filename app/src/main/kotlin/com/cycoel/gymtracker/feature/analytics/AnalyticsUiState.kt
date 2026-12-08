package com.cycoel.gymtracker.feature.analytics

import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.ui.components.BarChartItem
import com.cycoel.gymtracker.core.ui.components.LineChartPoint
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateFilter
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateRangePreset
import com.cycoel.gymtracker.domain.analytics.ExerciseProgressMetric
import com.cycoel.gymtracker.domain.history.HistoryFilterOption
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.WeightUnit
import java.time.format.DateTimeFormatter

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
    val progressYAxisMax: String? = null,
    val progressYAxisMin: String? = null,
    val progressTrendSummary: String? = null,
    val previousSessionComparison: ComparisonStatUi = ComparisonStatUi("—", "No prior session", null),
    val bestInRangeComparison: ComparisonStatUi = ComparisonStatUi("—", "No data in range", null),

    // Volume tab
    val volumeTotalFormatted: String = "0 kg",
    val volumeAvgPerSessionFormatted: String = "0 kg",
    val volumeHighestSessionValue: String = "—",
    val volumeHighestSessionSubtitle: String = "No eligible sessions",
    val volumeHighestSessionId: String? = null,
    val volumeSessionPoints: List<LineChartPoint> = emptyList(),
    val volumeYAxisMax: String? = null,
    val volumeYAxisMin: String? = null,
    val volumeTrendSummary: String? = null,
    val volumeExerciseBreakdown: List<ExerciseVolumeRankUi> = emptyList(),

    // Personal Records tab
    val prGroups: List<PersonalRecordGroupUi> = emptyList(),
    val selectedPrDetail: PersonalRecordRowUi? = null,
)

fun AnalyticsTab.displayLabel(language: AppLanguage = AppLanguage.ENGLISH): String = when (this) {
    AnalyticsTab.OVERALL -> AppLocaleManager.pick(language, "Umum", "Overall")
    AnalyticsTab.PROGRESS -> AppLocaleManager.pick(language, "Progres", "Progress")
    AnalyticsTab.VOLUME -> "Volume"
    AnalyticsTab.RECORDS -> AppLocaleManager.pick(language, "Rekor", "Records")
}

fun AnalyticsDateRangePreset.shortLabel(language: AppLanguage = AppLanguage.ENGLISH): String = when (this) {
    AnalyticsDateRangePreset.D7 -> AppLocaleManager.pick(language, "7 Hari", "7 Days")
    AnalyticsDateRangePreset.D30 -> AppLocaleManager.pick(language, "30 Hari", "30 Days")
    AnalyticsDateRangePreset.M3 -> AppLocaleManager.pick(language, "3 Bulan", "3 Months")
    AnalyticsDateRangePreset.M6 -> AppLocaleManager.pick(language, "6 Bulan", "6 Months")
    AnalyticsDateRangePreset.Y1 -> AppLocaleManager.pick(language, "1 Tahun", "1 Year")
    AnalyticsDateRangePreset.ALL_TIME -> AppLocaleManager.pick(language, "Semua", "All")
    AnalyticsDateRangePreset.CUSTOM -> AppLocaleManager.pick(language, "Kustom", "Custom")
}

fun AnalyticsDateFilter.rangeSubtitle(language: AppLanguage = AppLanguage.ENGLISH): String = when (preset) {
    AnalyticsDateRangePreset.D7 -> AppLocaleManager.pick(language, "7 hari", "7 days")
    AnalyticsDateRangePreset.D30 -> AppLocaleManager.pick(language, "30 hari", "30 days")
    AnalyticsDateRangePreset.M3 -> AppLocaleManager.pick(language, "3 bulan", "3 months")
    AnalyticsDateRangePreset.M6 -> AppLocaleManager.pick(language, "6 bulan", "6 months")
    AnalyticsDateRangePreset.Y1 -> AppLocaleManager.pick(language, "1 tahun", "1 year")
    AnalyticsDateRangePreset.ALL_TIME -> AppLocaleManager.pick(language, "Semua waktu", "All time")
    AnalyticsDateRangePreset.CUSTOM -> {
        val locale = AppLocaleManager.javaLocale(language)
        val fmt = DateTimeFormatter.ofPattern("d MMM", locale)
        val s = customStart?.format(fmt)
        val e = customEnd?.format(fmt)
        when {
            s != null && e != null && s != e -> "$s – $e"
            s != null -> s
            else -> AppLocaleManager.pick(language, "Kustom", "Custom")
        }
    }
}

fun ExerciseProgressMetric.displayLabel(language: AppLanguage = AppLanguage.ENGLISH): String = when (this) {
    ExerciseProgressMetric.WEIGHT -> AppLocaleManager.pick(language, "Beban", "Weight")
    ExerciseProgressMetric.REPS -> "Reps"
    ExerciseProgressMetric.VOLUME -> "Volume"
    ExerciseProgressMetric.DURATION -> AppLocaleManager.pick(language, "Durasi", "Duration")
}
