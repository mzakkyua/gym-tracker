package com.cycoel.gymtracker.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.core.ui.components.BarChartItem
import com.cycoel.gymtracker.core.ui.components.LineChartPoint
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateFilter
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateRangePreset
import com.cycoel.gymtracker.domain.analytics.AnalyticsEngine
import com.cycoel.gymtracker.domain.analytics.ExerciseProgressMetric
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    workoutSessionRepository: WorkoutSessionRepository,
    exerciseRepository: ExerciseRepository,
    preferencesRepository: PreferencesRepository,
    deletionCoordinator: PendingSessionDeletionCoordinator,
    private val clockProvider: ClockProvider,
) : ViewModel() {

    private data class AnalyticsControls(
        val selectedTab: AnalyticsTab = AnalyticsTab.OVERALL,
        val globalDateFilter: AnalyticsDateFilter = AnalyticsDateFilter(AnalyticsDateRangePreset.M3),
        val tabOverrides: Map<AnalyticsTab, AnalyticsDateFilter> = emptyMap(),
        val selectedExerciseKey: String? = null,
        val selectedMetric: ExerciseProgressMetric = ExerciseProgressMetric.WEIGHT,
        val showCustomDatePicker: Boolean = false,
        val customDateTargetGlobal: Boolean = false,
        val selectedPrId: String? = null,
    )

    private val controlsFlow = MutableStateFlow(AnalyticsControls())

    val uiState: StateFlow<AnalyticsUiState> = combine(
        workoutSessionRepository.observeAll(),
        exerciseRepository.observeActiveAndArchived(),
        preferencesRepository.preferences,
        deletionCoordinator.state,
        controlsFlow,
    ) { allSessions, masterExercises, prefs, deletionState, controls ->
        val visibleSessions = allSessions.filterNot { it.id in deletionState.pendingSessionIds }
        val liveNames = masterExercises.associate { it.id to it.name }
        val today = Instant.ofEpochMilli(clockProvider.nowEpochMs())
            .atZone(clockProvider.currentZoneId())
            .toLocalDate()
        val unit = prefs.weightUnit
        val lang = prefs.language
        val locale = AppLocaleManager.javaLocale(lang)
        val shortDateFmt = DateTimeFormatter.ofPattern("d MMM", locale)
        val fullDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        val unitLabel = SetInputValidator.unitLabel(unit)
        val intFmt = NumberFormat.getIntegerInstance(Locale.US)

        val activeFilter = controls.tabOverrides[controls.selectedTab] ?: controls.globalDateFilter
        val hasLocalOverride = controls.selectedTab in controls.tabOverrides

        // 1. Overall tab
        val overallFilter = controls.tabOverrides[AnalyticsTab.OVERALL] ?: controls.globalDateFilter
        val overall = AnalyticsEngine.computeOverall(visibleSessions, overallFilter, today)
        val freqSummary = String.format(
            Locale.US,
            AppLocaleManager.pick(lang, "%.1f / mgg · %.1f / bln", "%.1f / week · %.1f / month"),
            overall.frequencyPerWeek,
            overall.frequencyPerMonth,
        )
        val weeklyBars = overall.weeklyBuckets.map { bucket ->
            BarChartItem(
                id = bucket.weekStart.toString(),
                numericValue = bucket.sessionCount.toFloat(),
                valueLabel = bucket.sessionCount.toString(),
                axisLabel = bucket.weekStart.format(shortDateFmt),
                clickable = false,
            )
        }

        // 2. Exercise Progress tab
        val exerciseOptions = HistoryFilterEngine.extractExerciseOptions(visibleSessions, liveNames)
        val chosenOption = exerciseOptions.firstOrNull { it.key == controls.selectedExerciseKey }
            ?: exerciseOptions.firstOrNull()
        val progressFilter = controls.tabOverrides[AnalyticsTab.PROGRESS] ?: controls.globalDateFilter

        val progressData = if (chosenOption != null) {
            AnalyticsEngine.computeExerciseProgress(
                allSessions = visibleSessions,
                exerciseKey = chosenOption.key,
                exerciseDisplayName = chosenOption.label,
                metric = controls.selectedMetric,
                filter = progressFilter,
                today = today,
            )
        } else {
            null
        }

        val progressPoints = progressData?.points.orEmpty().map { pt ->
            LineChartPoint(
                id = pt.sessionId,
                numericValue = canonicalToPlotFloat(pt.valueCanonical, controls.selectedMetric, unit),
                valueLabel = formatMetricValue(pt.valueCanonical, controls.selectedMetric, unit),
                dateLabel = pt.date.format(shortDateFmt),
                subtitle = pt.planName,
            )
        }

        val progressTitle = when (controls.selectedMetric) {
            ExerciseProgressMetric.WEIGHT -> AppLocaleManager.pick(lang, "Berat Maks per sesi ($unitLabel)", "Max Weight per session ($unitLabel)")
            ExerciseProgressMetric.REPS -> AppLocaleManager.pick(lang, "Reps Maks per sesi", "Max Reps per session")
            ExerciseProgressMetric.VOLUME -> AppLocaleManager.pick(lang, "Volume per sesi ($unitLabel)", "Volume per session ($unitLabel)")
            ExerciseProgressMetric.DURATION -> AppLocaleManager.pick(lang, "Durasi Maks per sesi", "Max Duration per session")
        }

        val prevComparison = progressData?.previousSessionPoint?.let { pt ->
            ComparisonStatUi(
                valueText = formatMetricValue(pt.valueCanonical, controls.selectedMetric, unit),
                dateText = pt.date.format(shortDateFmt),
                sessionId = pt.sessionId,
            )
        } ?: ComparisonStatUi("—", AppLocaleManager.pick(lang, "Belum ada sesi sebelumnya", "No prior session"), null)

        val bestComparison = progressData?.bestInRangePoint?.let { pt ->
            ComparisonStatUi(
                valueText = formatMetricValue(pt.valueCanonical, controls.selectedMetric, unit),
                dateText = pt.date.format(shortDateFmt),
                sessionId = pt.sessionId,
            )
        } ?: ComparisonStatUi("—", AppLocaleManager.pick(lang, "Belum ada data di rentang ini", "No data in range"), null)

        // 3. Volume tab
        val volumeFilter = controls.tabOverrides[AnalyticsTab.VOLUME] ?: controls.globalDateFilter
        val volumeData = AnalyticsEngine.computeVolumeAnalytics(
            allSessions = visibleSessions,
            filter = volumeFilter,
            liveExerciseNamesById = liveNames,
            today = today,
        )
        val volumePoints = volumeData.sessionPoints.map { pt ->
            LineChartPoint(
                id = pt.sessionId,
                numericValue = WeightConverter.mgToDisplay(pt.totalVolumeMgReps, unit).toFloat(),
                valueLabel = WorkoutCalculations.formatVolume(pt.totalVolumeMgReps, unit),
                dateLabel = pt.date.format(shortDateFmt),
                subtitle = pt.planName,
            )
        }
        val volumeBreakdown = volumeData.exerciseBreakdown.map { rank ->
            val pct = (rank.shareFraction * 100f).toInt().coerceIn(0, 100)
            ExerciseVolumeRankUi(
                exerciseKey = rank.exerciseKey,
                displayName = rank.displayName,
                volumeFormatted = WorkoutCalculations.formatVolume(rank.totalVolumeMgReps, unit),
                sharePercentText = "$pct%",
                shareFraction = rank.shareFraction,
                sessionCountLabel = AppLocaleManager.pick(
                    lang,
                    "${rank.sessionCount} sesi",
                    if (rank.sessionCount == 1) "1 session" else "${rank.sessionCount} sessions",
                ),
            )
        }
        val highestVol = volumeData.highestVolumeSession

        // 4. Personal Records tab
        val prGroupsDomain = AnalyticsEngine.computePersonalRecordGroups(
            allSessions = visibleSessions,
            liveExerciseNamesById = liveNames,
            formatSetContext = { ex, type, setId, canonical ->
                buildPrContextSummary(ex, type, setId, canonical, unit, lang)
            },
        )
        val prGroupsUi = prGroupsDomain.map { group ->
            PersonalRecordGroupUi(
                exerciseId = group.exerciseId,
                exerciseDisplayName = group.exerciseDisplayName,
                records = group.records.map { item ->
                    val rowId = "${item.exerciseId}:${item.recordType.name}"
                    PersonalRecordRowUi(
                        id = rowId,
                        exerciseId = item.exerciseId,
                        exerciseDisplayName = item.exerciseDisplayName,
                        recordType = item.recordType,
                        recordLabel = formatPrRowLabel(item.recordType, item.exerciseType, unitLabel, lang),
                        valueText = formatPrValue(item.recordType, item.exerciseType, item.valueCanonical, unit),
                        dateText = item.achievedDate.format(shortDateFmt),
                        fullDateText = item.achievedDate.format(fullDateFmt),
                        sourceSessionId = item.sourceSessionId,
                        sourcePlanName = item.sourcePlanName,
                        contextSummary = item.contextSummary,
                        isNew = item.isFromLatestSession,
                        progressionHistory = item.progressionHistory.map { entry ->
                            PrProgressionRowUi(
                                sessionId = entry.sessionId,
                                valueText = formatPrValue(item.recordType, item.exerciseType, entry.valueCanonical, unit),
                                deltaText = entry.deltaCanonical?.let { d ->
                                    formatPrDelta(item.recordType, d, unit)
                                },
                                dateText = entry.date.format(fullDateFmt),
                                planName = entry.planName,
                                contextSummary = entry.contextSummary,
                            )
                        },
                    )
                },
            )
        }
        val selectedPr = controls.selectedPrId?.let { targetId ->
            prGroupsUi.asSequence().flatMap { it.records.asSequence() }.firstOrNull { it.id == targetId }
        }

        AnalyticsUiState(
            isLoading = false,
            totalSavedSessions = visibleSessions.size,
            weightUnit = unit,
            selectedTab = controls.selectedTab,
            globalDateFilter = controls.globalDateFilter,
            activeTabDateFilter = activeFilter,
            hasLocalDateOverride = hasLocalOverride,
            showCustomDatePicker = controls.showCustomDatePicker,
            overallSessions = overall.totalSessions,
            overallExercises = overall.totalCompletedExercises,
            overallSets = overall.totalSets,
            overallReps = intFmt.format(overall.totalReps),
            overallVolume = WorkoutCalculations.formatVolume(overall.totalVolumeMgReps, unit),
            overallAvgDuration = if (overall.totalSessions > 0) {
                AppLocaleManager.formatMinutesDuration(overall.averageDurationSeconds, lang)
            } else {
                AppLocaleManager.pick(lang, "0 mnt", "0 min")
            },
            overallFrequencySummary = freqSummary,
            weeklyFrequencyBars = weeklyBars,
            exerciseOptions = exerciseOptions,
            selectedExerciseKey = chosenOption?.key,
            selectedExerciseName = chosenOption?.label.orEmpty(),
            selectedMetric = controls.selectedMetric,
            progressChartTitle = progressTitle,
            progressPoints = progressPoints,
            previousSessionComparison = prevComparison,
            bestInRangeComparison = bestComparison,
            volumeTotalFormatted = WorkoutCalculations.formatVolume(volumeData.totalVolumeMgReps, unit),
            volumeAvgPerSessionFormatted = WorkoutCalculations.formatVolume(
                volumeData.averageVolumePerSessionMgReps,
                unit,
            ),
            volumeHighestSessionValue = highestVol?.let {
                WorkoutCalculations.formatVolume(it.totalVolumeMgReps, unit)
            } ?: "—",
            volumeHighestSessionSubtitle = highestVol?.let {
                "${it.planName} · ${it.date.format(shortDateFmt)}"
            } ?: AppLocaleManager.pick(lang, "Belum ada sesi memenuhi", "No eligible sessions"),
            volumeHighestSessionId = highestVol?.sessionId,
            volumeSessionPoints = volumePoints,
            volumeExerciseBreakdown = volumeBreakdown,
            prGroups = prGroupsUi,
            selectedPrDetail = selectedPr,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AnalyticsUiState(isLoading = true),
    )

    fun onSelectTab(tab: AnalyticsTab) {
        controlsFlow.update { it.copy(selectedTab = tab) }
    }

    fun onSelectGlobalDatePreset(preset: AnalyticsDateRangePreset) {
        if (preset == AnalyticsDateRangePreset.CUSTOM) {
            controlsFlow.update {
                it.copy(showCustomDatePicker = true, customDateTargetGlobal = true)
            }
        } else {
            controlsFlow.update {
                it.copy(
                    globalDateFilter = AnalyticsDateFilter(preset = preset),
                    // Clear overrides when user explicitly picks a new global range
                    tabOverrides = emptyMap(),
                )
            }
        }
    }

    fun onSelectTabDatePreset(preset: AnalyticsDateRangePreset) {
        if (preset == AnalyticsDateRangePreset.CUSTOM) {
            controlsFlow.update {
                it.copy(showCustomDatePicker = true, customDateTargetGlobal = false)
            }
        } else {
            controlsFlow.update { current ->
                val newFilter = AnalyticsDateFilter(preset = preset)
                if (newFilter == current.globalDateFilter) {
                    current.copy(tabOverrides = current.tabOverrides - current.selectedTab)
                } else {
                    current.copy(tabOverrides = current.tabOverrides + (current.selectedTab to newFilter))
                }
            }
        }
    }

    fun onApplyCustomDateRange(start: LocalDate?, end: LocalDate?) {
        if (start == null) {
            onDismissCustomDatePicker()
            return
        }
        val filter = AnalyticsDateFilter(
            preset = AnalyticsDateRangePreset.CUSTOM,
            customStart = start,
            customEnd = end ?: start,
        )
        controlsFlow.update { current ->
            if (current.customDateTargetGlobal) {
                current.copy(
                    globalDateFilter = filter,
                    tabOverrides = emptyMap(),
                    showCustomDatePicker = false,
                )
            } else {
                current.copy(
                    tabOverrides = current.tabOverrides + (current.selectedTab to filter),
                    showCustomDatePicker = false,
                )
            }
        }
    }

    fun onDismissCustomDatePicker() {
        controlsFlow.update { it.copy(showCustomDatePicker = false) }
    }

    fun onResetTabDateOverride() {
        controlsFlow.update { current ->
            current.copy(tabOverrides = current.tabOverrides - current.selectedTab)
        }
    }

    fun onSelectExercise(exerciseKey: String) {
        controlsFlow.update { it.copy(selectedExerciseKey = exerciseKey) }
    }

    fun onSelectMetric(metric: ExerciseProgressMetric) {
        controlsFlow.update { it.copy(selectedMetric = metric) }
    }

    fun onOpenPrDetail(prId: String) {
        controlsFlow.update { it.copy(selectedPrId = prId) }
    }

    fun onDismissPrDetail() {
        controlsFlow.update { it.copy(selectedPrId = null) }
    }

    private fun canonicalToPlotFloat(
        canonical: Long,
        metric: ExerciseProgressMetric,
        unit: WeightUnit,
    ): Float = when (metric) {
        ExerciseProgressMetric.WEIGHT,
        ExerciseProgressMetric.VOLUME,
        -> WeightConverter.mgToDisplay(canonical, unit).toFloat()
        ExerciseProgressMetric.REPS,
        ExerciseProgressMetric.DURATION,
        -> canonical.toFloat()
    }

    private fun formatMetricValue(
        canonical: Long,
        metric: ExerciseProgressMetric,
        unit: WeightUnit,
    ): String = when (metric) {
        ExerciseProgressMetric.WEIGHT -> WorkoutCalculations.formatDisplayWeightWithUnit(canonical, unit)
        ExerciseProgressMetric.REPS -> "$canonical reps"
        ExerciseProgressMetric.VOLUME -> WorkoutCalculations.formatVolume(canonical, unit)
        ExerciseProgressMetric.DURATION -> SetInputValidator.formatDurationMmSs(canonical.toInt())
    }

    private fun formatPrRowLabel(
        recordType: PersonalRecordType,
        exerciseType: ExerciseType,
        unitLabel: String,
        language: AppLanguage,
    ): String = when (recordType) {
        PersonalRecordType.MAX_WEIGHT -> when (exerciseType) {
            ExerciseType.BODYWEIGHT -> AppLocaleManager.pick(language, "Berat Maks (+$unitLabel)", "Max Weight (+$unitLabel)")
            ExerciseType.DURATION -> AppLocaleManager.pick(language, "Beban Tambahan Maks", "Max Additional Weight")
            ExerciseType.WEIGHTED -> AppLocaleManager.pick(language, "Berat Maks", "Max Weight")
        }
        PersonalRecordType.MAX_REPS -> AppLocaleManager.pick(language, "Reps Maks", "Max Reps")
        PersonalRecordType.MAX_VOLUME -> AppLocaleManager.pick(language, "Volume Maks", "Max Volume")
        PersonalRecordType.MAX_DURATION -> AppLocaleManager.pick(language, "Durasi Maks", "Max Duration")
    }

    private fun formatPrValue(
        recordType: PersonalRecordType,
        exerciseType: ExerciseType,
        valueCanonical: Long,
        unit: WeightUnit,
    ): String = when (recordType) {
        PersonalRecordType.MAX_WEIGHT -> {
            val formatted = WorkoutCalculations.formatDisplayWeightWithUnit(valueCanonical, unit)
            if (exerciseType == ExerciseType.BODYWEIGHT) "+$formatted" else formatted
        }
        PersonalRecordType.MAX_REPS -> "$valueCanonical reps"
        PersonalRecordType.MAX_VOLUME -> WorkoutCalculations.formatVolume(valueCanonical, unit)
        PersonalRecordType.MAX_DURATION -> SetInputValidator.formatDurationMmSs(valueCanonical.toInt())
    }

    private fun formatPrDelta(
        recordType: PersonalRecordType,
        deltaCanonical: Long,
        unit: WeightUnit,
    ): String {
        if (deltaCanonical <= 0L) return ""
        return when (recordType) {
            PersonalRecordType.MAX_WEIGHT -> "+${WorkoutCalculations.formatDisplayWeightWithUnit(deltaCanonical, unit)}"
            PersonalRecordType.MAX_REPS -> "+$deltaCanonical reps"
            PersonalRecordType.MAX_VOLUME -> "+${WorkoutCalculations.formatVolume(deltaCanonical, unit)}"
            PersonalRecordType.MAX_DURATION -> "+${SetInputValidator.formatDurationMmSs(deltaCanonical.toInt())}"
        }
    }

    private fun buildPrContextSummary(
        exercise: WorkoutSessionExercise,
        recordType: PersonalRecordType,
        sourceSetId: String?,
        valueCanonical: Long,
        unit: WeightUnit,
        language: AppLanguage,
    ): String {
        val sourceSet = sourceSetId?.let { id -> exercise.sets.firstOrNull { it.id == id } }
        return when (recordType) {
            PersonalRecordType.MAX_VOLUME -> {
                val validCount = exercise.sets.size
                val setLabel = AppLocaleManager.pick(
                    language,
                    "$validCount set",
                    if (validCount == 1) "1 set" else "$validCount sets",
                )
                val volSuffix = AppLocaleManager.pick(language, "total volume", "total volume")
                "$setLabel · ${WorkoutCalculations.formatVolume(valueCanonical, unit)} $volSuffix"
            }
            PersonalRecordType.MAX_WEIGHT,
            PersonalRecordType.MAX_REPS,
            PersonalRecordType.MAX_DURATION,
            -> {
                if (sourceSet != null) {
                    "Set ${sourceSet.position + 1} · ${WorkoutCalculations.formatSetSummary(exercise.exerciseTypeSnapshot, sourceSet, unit)}"
                } else {
                    AppLocaleManager.pick(language, "${exercise.sets.size} set", "${exercise.sets.size} sets")
                }
            }
        }
    }
}
