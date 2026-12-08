package com.cycoel.gymtracker.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.DispatcherProvider
import com.cycoel.gymtracker.core.common.flowOnIfNotNull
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@HiltViewModel
class AnalyticsViewModel private constructor(
    workoutSessionRepository: WorkoutSessionRepository,
    exerciseRepository: ExerciseRepository,
    preferencesRepository: PreferencesRepository,
    deletionCoordinator: PendingSessionDeletionCoordinator,
    private val clockProvider: ClockProvider,
    computeDispatcher: CoroutineDispatcher?,
) : ViewModel() {

    @Inject
    constructor(
        workoutSessionRepository: WorkoutSessionRepository,
        exerciseRepository: ExerciseRepository,
        preferencesRepository: PreferencesRepository,
        deletionCoordinator: PendingSessionDeletionCoordinator,
        clockProvider: ClockProvider,
        dispatchers: DispatcherProvider,
    ) : this(
        workoutSessionRepository = workoutSessionRepository,
        exerciseRepository = exerciseRepository,
        preferencesRepository = preferencesRepository,
        deletionCoordinator = deletionCoordinator,
        clockProvider = clockProvider,
        computeDispatcher = dispatchers.default,
    )

    constructor(
        workoutSessionRepository: WorkoutSessionRepository,
        exerciseRepository: ExerciseRepository,
        preferencesRepository: PreferencesRepository,
        deletionCoordinator: PendingSessionDeletionCoordinator,
        clockProvider: ClockProvider,
    ) : this(
        workoutSessionRepository = workoutSessionRepository,
        exerciseRepository = exerciseRepository,
        preferencesRepository = preferencesRepository,
        deletionCoordinator = deletionCoordinator,
        clockProvider = clockProvider,
        computeDispatcher = null,
    )

    private data class AnalyticsControls(
        val selectedTab: AnalyticsTab = AnalyticsTab.OVERALL,
        val globalDateFilter: AnalyticsDateFilter = AnalyticsDateFilter(AnalyticsDateRangePreset.M3),
        val tabOverrides: Map<AnalyticsTab, AnalyticsDateFilter> = emptyMap(),
        val selectedExerciseKey: String? = null,
        val selectedMetric: ExerciseProgressMetric = ExerciseProgressMetric.WEIGHT,
        val userPickedMetricManually: Boolean = false,
        val showCustomDatePicker: Boolean = false,
        val customDateTargetGlobal: Boolean = false,
        val selectedPrId: String? = null,
    )

    private data class OverallSlice(
        val sessions: Int = 0,
        val exercises: Int = 0,
        val sets: Int = 0,
        val reps: String = "0",
        val volume: String = "0 kg",
        val avgDuration: String = "0 min",
        val frequencySummary: String = "",
        val weeklyBars: List<BarChartItem> = emptyList(),
    )

    private data class ProgressSlice(
        val exerciseOptions: List<com.cycoel.gymtracker.domain.history.HistoryFilterOption> = emptyList(),
        val selectedExerciseKey: String? = null,
        val selectedExerciseName: String = "",
        val selectedMetric: ExerciseProgressMetric = ExerciseProgressMetric.WEIGHT,
        val chartTitle: String = "",
        val points: List<LineChartPoint> = emptyList(),
        val yAxisMax: String? = null,
        val yAxisMin: String? = null,
        val trendSummary: String? = null,
        val previousComparison: ComparisonStatUi = ComparisonStatUi("—", "No prior session", null),
        val bestComparison: ComparisonStatUi = ComparisonStatUi("—", "No data in range", null),
    )

    private data class VolumeSlice(
        val totalFormatted: String = "0 kg",
        val avgPerSessionFormatted: String = "0 kg",
        val highestSessionValue: String = "—",
        val highestSessionSubtitle: String = "No eligible sessions",
        val highestSessionId: String? = null,
        val sessionPoints: List<LineChartPoint> = emptyList(),
        val yAxisMax: String? = null,
        val yAxisMin: String? = null,
        val trendSummary: String? = null,
        val exerciseBreakdown: List<ExerciseVolumeRankUi> = emptyList(),
    )

    private var cachedOverallKey: Any? = null
    private var cachedOverallSlice: OverallSlice = OverallSlice()
    private var cachedProgressKey: Any? = null
    private var cachedProgressSlice: ProgressSlice = ProgressSlice()
    private var cachedVolumeKey: Any? = null
    private var cachedVolumeSlice: VolumeSlice = VolumeSlice()
    private var cachedRecordsKey: Any? = null
    private var cachedPrGroups: List<PersonalRecordGroupUi> = emptyList()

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
        val compactBarDateFmt = DateTimeFormatter.ofPattern("d\nMMM", locale)
        val fullDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        val unitLabel = SetInputValidator.unitLabel(unit)
        val intFmt = NumberFormat.getIntegerInstance(Locale.US)

        val activeFilter = controls.tabOverrides[controls.selectedTab] ?: controls.globalDateFilter
        val hasLocalOverride = controls.selectedTab in controls.tabOverrides

        // 1. Overall tab — compute lazily only when OVERALL is active (or never initialized)
        val overallFilter = controls.tabOverrides[AnalyticsTab.OVERALL] ?: controls.globalDateFilter
        val overallKey = listOf(visibleSessions, overallFilter, today, unit, lang)
        if (controls.selectedTab == AnalyticsTab.OVERALL && cachedOverallKey != overallKey) {
            val overall = AnalyticsEngine.computeOverall(visibleSessions, overallFilter, today)
            val freqSummary = String.format(
                Locale.US,
                AppLocaleManager.pick(lang, "%.1f sesi / minggu · %.1f / bulan", "%.1f / week · %.1f / month"),
                overall.frequencyPerWeek,
                overall.frequencyPerMonth,
            )
            val weeklyBars = overall.weeklyBuckets.map { bucket ->
                BarChartItem(
                    id = bucket.weekStart.toString(),
                    numericValue = bucket.sessionCount.toFloat(),
                    valueLabel = bucket.sessionCount.toString(),
                    axisLabel = bucket.weekStart.format(compactBarDateFmt),
                    clickable = false,
                )
            }
            cachedOverallSlice = OverallSlice(
                sessions = overall.totalSessions,
                exercises = overall.totalCompletedExercises,
                sets = overall.totalSets,
                reps = intFmt.format(overall.totalReps),
                volume = WorkoutCalculations.formatVolume(overall.totalVolumeMgReps, unit),
                avgDuration = if (overall.totalSessions > 0) {
                    formatReadableDuration(overall.averageDurationSeconds, lang)
                } else {
                    AppLocaleManager.pick(lang, "0 menit", "0 min")
                },
                frequencySummary = freqSummary,
                weeklyBars = weeklyBars,
            )
            cachedOverallKey = overallKey
        }

        // 2. Exercise Progress tab — compute lazily only when PROGRESS is active
        val progressFilter = controls.tabOverrides[AnalyticsTab.PROGRESS] ?: controls.globalDateFilter
        val progressKey = listOf(
            visibleSessions,
            liveNames,
            progressFilter,
            today,
            unit,
            lang,
            controls.selectedExerciseKey,
            controls.selectedMetric,
            controls.userPickedMetricManually,
        )
        if (controls.selectedTab == AnalyticsTab.PROGRESS && cachedProgressKey != progressKey) {
            val exerciseOptions = HistoryFilterEngine.extractExerciseOptions(visibleSessions, liveNames)
            val chosenOption = exerciseOptions.firstOrNull { it.key == controls.selectedExerciseKey }
                ?: exerciseOptions.firstOrNull()
            val effectiveMetric = if (controls.userPickedMetricManually || chosenOption == null) {
                controls.selectedMetric
            } else {
                recommendedMetricForExercise(visibleSessions, chosenOption.key)
            }
            val progressData = if (chosenOption != null) {
                AnalyticsEngine.computeExerciseProgress(
                    allSessions = visibleSessions,
                    exerciseKey = chosenOption.key,
                    exerciseDisplayName = chosenOption.label,
                    metric = effectiveMetric,
                    filter = progressFilter,
                    today = today,
                )
            } else {
                null
            }
            val progressPoints = progressData?.points.orEmpty().map { pt ->
                LineChartPoint(
                    id = pt.sessionId,
                    numericValue = canonicalToPlotFloat(pt.valueCanonical, effectiveMetric, unit),
                    valueLabel = formatMetricValue(pt.valueCanonical, effectiveMetric, unit),
                    dateLabel = pt.date.format(shortDateFmt),
                    subtitle = pt.planName,
                )
            }
            val progressYAxisMax = progressData?.points?.maxByOrNull { it.valueCanonical }?.let {
                formatMetricValue(it.valueCanonical, effectiveMetric, unit)
            }
            val progressYAxisMin = progressData?.points?.minByOrNull { it.valueCanonical }?.let {
                formatMetricValue(it.valueCanonical, effectiveMetric, unit)
            }
            val progressTrendSummary = progressData?.points?.takeIf { it.size >= 2 }?.let { pts ->
                val delta = pts.last().valueCanonical - pts.first().valueCanonical
                formatMetricTrend(delta, effectiveMetric, unit, lang)
            }
            val progressTitle = when (effectiveMetric) {
                ExerciseProgressMetric.WEIGHT -> AppLocaleManager.pick(lang, "Berat Maks per Sesi ($unitLabel)", "Max Weight per Session ($unitLabel)")
                ExerciseProgressMetric.REPS -> AppLocaleManager.pick(lang, "Reps Maks per Sesi", "Max Reps per Session")
                ExerciseProgressMetric.VOLUME -> AppLocaleManager.pick(lang, "Volume per Sesi ($unitLabel)", "Volume per Session ($unitLabel)")
                ExerciseProgressMetric.DURATION -> AppLocaleManager.pick(lang, "Durasi Maks per Sesi", "Max Duration per Session")
            }
            val prevComparison = progressData?.previousSessionPoint?.let { pt ->
                ComparisonStatUi(
                    valueText = formatMetricValue(pt.valueCanonical, effectiveMetric, unit),
                    dateText = pt.date.format(shortDateFmt),
                    sessionId = pt.sessionId,
                )
            } ?: ComparisonStatUi("—", AppLocaleManager.pick(lang, "Belum ada sesi sebelumnya", "No prior session"), null)
            val bestComparison = progressData?.bestInRangePoint?.let { pt ->
                ComparisonStatUi(
                    valueText = formatMetricValue(pt.valueCanonical, effectiveMetric, unit),
                    dateText = pt.date.format(shortDateFmt),
                    sessionId = pt.sessionId,
                )
            } ?: ComparisonStatUi("—", AppLocaleManager.pick(lang, "Belum ada data di rentang ini", "No data in range"), null)

            cachedProgressSlice = ProgressSlice(
                exerciseOptions = exerciseOptions,
                selectedExerciseKey = chosenOption?.key,
                selectedExerciseName = chosenOption?.label.orEmpty(),
                selectedMetric = effectiveMetric,
                chartTitle = progressTitle,
                points = progressPoints,
                yAxisMax = progressYAxisMax,
                yAxisMin = progressYAxisMin,
                trendSummary = progressTrendSummary,
                previousComparison = prevComparison,
                bestComparison = bestComparison,
            )
            cachedProgressKey = progressKey
        }

        // 3. Volume tab — compute lazily only when VOLUME is active
        val volumeFilter = controls.tabOverrides[AnalyticsTab.VOLUME] ?: controls.globalDateFilter
        val volumeKey = listOf(visibleSessions, liveNames, volumeFilter, today, unit, lang)
        if (controls.selectedTab == AnalyticsTab.VOLUME && cachedVolumeKey != volumeKey) {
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
            val volumeYAxisMax = volumeData.sessionPoints.maxByOrNull { it.totalVolumeMgReps }?.let {
                WorkoutCalculations.formatVolume(it.totalVolumeMgReps, unit)
            }
            val volumeYAxisMin = volumeData.sessionPoints.minByOrNull { it.totalVolumeMgReps }?.let {
                WorkoutCalculations.formatVolume(it.totalVolumeMgReps, unit)
            }
            val volumeTrendSummary = volumeData.sessionPoints.takeIf { it.size >= 2 }?.let { pts ->
                val delta = pts.last().totalVolumeMgReps - pts.first().totalVolumeMgReps
                formatMetricTrend(delta, ExerciseProgressMetric.VOLUME, unit, lang)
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
            cachedVolumeSlice = VolumeSlice(
                totalFormatted = WorkoutCalculations.formatVolume(volumeData.totalVolumeMgReps, unit),
                avgPerSessionFormatted = WorkoutCalculations.formatVolume(
                    volumeData.averageVolumePerSessionMgReps,
                    unit,
                ),
                highestSessionValue = highestVol?.let {
                    WorkoutCalculations.formatVolume(it.totalVolumeMgReps, unit)
                } ?: "—",
                highestSessionSubtitle = highestVol?.let {
                    "${it.planName} · ${it.date.format(shortDateFmt)}"
                } ?: AppLocaleManager.pick(lang, "Belum ada sesi memenuhi", "No eligible sessions"),
                highestSessionId = highestVol?.sessionId,
                sessionPoints = volumePoints,
                yAxisMax = volumeYAxisMax,
                yAxisMin = volumeYAxisMin,
                trendSummary = volumeTrendSummary,
                exerciseBreakdown = volumeBreakdown,
            )
            cachedVolumeKey = volumeKey
        }

        // 4. Personal Records tab — compute lazily only when RECORDS is active
        val recordsKey = listOf(visibleSessions, liveNames, unit, lang)
        if (controls.selectedTab == AnalyticsTab.RECORDS && cachedRecordsKey != recordsKey) {
            val prGroupsDomain = AnalyticsEngine.computePersonalRecordGroups(
                allSessions = visibleSessions,
                liveExerciseNamesById = liveNames,
                formatSetContext = { ex, type, setId, canonical ->
                    buildPrContextSummary(ex, type, setId, canonical, unit, lang)
                },
            )
            cachedPrGroups = prGroupsDomain.map { group ->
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
            cachedRecordsKey = recordsKey
        }
        val selectedPr = controls.selectedPrId?.let { targetId ->
            cachedPrGroups.asSequence().flatMap { it.records.asSequence() }.firstOrNull { it.id == targetId }
        }

        val overallSlice = cachedOverallSlice
        val progressSlice = cachedProgressSlice
        val volumeSlice = cachedVolumeSlice

        AnalyticsUiState(
            isLoading = false,
            totalSavedSessions = visibleSessions.size,
            weightUnit = unit,
            selectedTab = controls.selectedTab,
            globalDateFilter = controls.globalDateFilter,
            activeTabDateFilter = activeFilter,
            hasLocalDateOverride = hasLocalOverride,
            showCustomDatePicker = controls.showCustomDatePicker,
            overallSessions = overallSlice.sessions,
            overallExercises = overallSlice.exercises,
            overallSets = overallSlice.sets,
            overallReps = overallSlice.reps,
            overallVolume = overallSlice.volume,
            overallAvgDuration = overallSlice.avgDuration,
            overallFrequencySummary = overallSlice.frequencySummary,
            weeklyFrequencyBars = overallSlice.weeklyBars,
            exerciseOptions = progressSlice.exerciseOptions,
            selectedExerciseKey = progressSlice.selectedExerciseKey,
            selectedExerciseName = progressSlice.selectedExerciseName,
            selectedMetric = progressSlice.selectedMetric,
            progressChartTitle = progressSlice.chartTitle,
            progressPoints = progressSlice.points,
            progressYAxisMax = progressSlice.yAxisMax,
            progressYAxisMin = progressSlice.yAxisMin,
            progressTrendSummary = progressSlice.trendSummary,
            previousSessionComparison = progressSlice.previousComparison,
            bestInRangeComparison = progressSlice.bestComparison,
            volumeTotalFormatted = volumeSlice.totalFormatted,
            volumeAvgPerSessionFormatted = volumeSlice.avgPerSessionFormatted,
            volumeHighestSessionValue = volumeSlice.highestSessionValue,
            volumeHighestSessionSubtitle = volumeSlice.highestSessionSubtitle,
            volumeHighestSessionId = volumeSlice.highestSessionId,
            volumeSessionPoints = volumeSlice.sessionPoints,
            volumeYAxisMax = volumeSlice.yAxisMax,
            volumeYAxisMin = volumeSlice.yAxisMin,
            volumeTrendSummary = volumeSlice.trendSummary,
            volumeExerciseBreakdown = volumeSlice.exerciseBreakdown,
            prGroups = cachedPrGroups,
            selectedPrDetail = selectedPr,
        )
    }.flowOnIfNotNull(computeDispatcher).stateIn(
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
        controlsFlow.update {
            it.copy(
                selectedExerciseKey = exerciseKey,
                userPickedMetricManually = false,
            )
        }
    }

    fun onSelectMetric(metric: ExerciseProgressMetric) {
        controlsFlow.update {
            it.copy(
                selectedMetric = metric,
                userPickedMetricManually = true,
            )
        }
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

    private fun formatReadableDuration(durationSeconds: Long, language: AppLanguage): String {
        val totalMin = (durationSeconds / 60L).coerceAtLeast(0L)
        if (totalMin == 0L && durationSeconds > 0L) {
            return AppLocaleManager.pick(language, "< 1 menit", "< 1 min")
        }
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return if (hours > 0L) {
            if (mins > 0L) {
                AppLocaleManager.pick(language, "${hours} jam ${mins} menit", "${hours}h ${mins}m")
            } else {
                AppLocaleManager.pick(language, "${hours} jam", "${hours}h")
            }
        } else {
            AppLocaleManager.pick(language, "$totalMin menit", "$totalMin min")
        }
    }

    private fun formatMetricTrend(
        deltaCanonical: Long,
        metric: ExerciseProgressMetric,
        unit: WeightUnit,
        language: AppLanguage,
    ): String {
        if (deltaCanonical == 0L) {
            return AppLocaleManager.pick(language, "Stabil dari sesi awal", "Unchanged from first session")
        }
        val sign = if (deltaCanonical > 0L) "+" else "-"
        val absVal = kotlin.math.abs(deltaCanonical)
        val formattedAbs = when (metric) {
            ExerciseProgressMetric.WEIGHT -> WorkoutCalculations.formatDisplayWeightWithUnit(absVal, unit)
            ExerciseProgressMetric.REPS -> "$absVal reps"
            ExerciseProgressMetric.VOLUME -> WorkoutCalculations.formatVolume(absVal, unit)
            ExerciseProgressMetric.DURATION -> SetInputValidator.formatDurationMmSs(absVal.toInt())
        }
        return AppLocaleManager.pick(
            language,
            "$sign$formattedAbs dari sesi awal",
            "$sign$formattedAbs since first session",
        )
    }

    private fun recommendedMetricForExercise(
        sessions: List<com.cycoel.gymtracker.domain.model.WorkoutSession>,
        exerciseKey: String,
    ): ExerciseProgressMetric {
        val matchingExercises = sessions
            .sortedByDescending { it.startedAtEpochMs }
            .flatMap { it.exercises }
            .filter { HistoryFilterEngine.exerciseFilterKey(it) == exerciseKey }
        val latest = matchingExercises.firstOrNull() ?: return ExerciseProgressMetric.WEIGHT
        return when (latest.exerciseTypeSnapshot) {
            ExerciseType.WEIGHTED -> ExerciseProgressMetric.WEIGHT
            ExerciseType.DURATION -> ExerciseProgressMetric.DURATION
            ExerciseType.BODYWEIGHT -> {
                val hasAddedWeight = matchingExercises.any { ex ->
                    ex.sets.any { set ->
                        set.bodyweightMode == com.cycoel.gymtracker.domain.model.BodyweightMode.ADDED_WEIGHT &&
                            (set.weightMg ?: 0L) > 0L
                    }
                }
                if (hasAddedWeight) ExerciseProgressMetric.WEIGHT else ExerciseProgressMetric.REPS
            }
        }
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
