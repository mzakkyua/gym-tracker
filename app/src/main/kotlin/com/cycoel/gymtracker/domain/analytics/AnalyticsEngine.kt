package com.cycoel.gymtracker.domain.analytics

import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class AnalyticsDateRangePreset {
    D7,
    D30,
    M3,
    M6,
    Y1,
    ALL_TIME,
    CUSTOM,
}

data class AnalyticsDateFilter(
    val preset: AnalyticsDateRangePreset = AnalyticsDateRangePreset.M3,
    val customStart: LocalDate? = null,
    val customEnd: LocalDate? = null,
) {
    fun resolveBounds(today: LocalDate): Pair<LocalDate?, LocalDate?> = when (preset) {
        AnalyticsDateRangePreset.D7 -> today.minusDays(6) to today
        AnalyticsDateRangePreset.D30 -> today.minusDays(29) to today
        AnalyticsDateRangePreset.M3 -> today.minusMonths(3) to today
        AnalyticsDateRangePreset.M6 -> today.minusMonths(6) to today
        AnalyticsDateRangePreset.Y1 -> today.minusYears(1) to today
        AnalyticsDateRangePreset.ALL_TIME -> null to null
        AnalyticsDateRangePreset.CUSTOM -> {
            val s = customStart
            val e = customEnd ?: s
            if (s != null && e != null && e.isBefore(s)) e to s else s to e
        }
    }
}

enum class ExerciseProgressMetric {
    WEIGHT,
    REPS,
    VOLUME,
    DURATION,
}

data class WeeklyFrequencyBucket(
    val weekStart: LocalDate,
    val sessionCount: Int,
)

data class OverallAnalyticsData(
    val totalSessions: Int,
    val totalCompletedExercises: Int,
    val totalSets: Int,
    val totalReps: Int,
    val totalVolumeMgReps: Long,
    val averageDurationSeconds: Long,
    val frequencyPerWeek: Double,
    val frequencyPerMonth: Double,
    val weeklyBuckets: List<WeeklyFrequencyBucket>,
)

data class ExerciseProgressPoint(
    val sessionId: String,
    val date: LocalDate,
    val startedAtEpochMs: Long,
    val planName: String,
    val valueCanonical: Long,
)

data class ExerciseProgressData(
    val exerciseKey: String,
    val exerciseDisplayName: String,
    val metric: ExerciseProgressMetric,
    val points: List<ExerciseProgressPoint>,
    val previousSessionPoint: ExerciseProgressPoint?,
    val bestInRangePoint: ExerciseProgressPoint?,
)

data class VolumeSessionPoint(
    val sessionId: String,
    val date: LocalDate,
    val startedAtEpochMs: Long,
    val planName: String,
    val totalVolumeMgReps: Long,
)

data class ExerciseVolumeRank(
    val exerciseKey: String,
    val displayName: String,
    val totalVolumeMgReps: Long,
    val shareFraction: Float,
    val sessionCount: Int,
)

data class VolumeAnalyticsData(
    val totalVolumeMgReps: Long,
    val averageVolumePerSessionMgReps: Long,
    val eligibleSessionCount: Int,
    val highestVolumeSession: VolumeSessionPoint?,
    val sessionPoints: List<VolumeSessionPoint>,
    val exerciseBreakdown: List<ExerciseVolumeRank>,
)

data class PrProgressionEntry(
    val sessionId: String,
    val planName: String,
    val date: LocalDate,
    val startedAtEpochMs: Long,
    val valueCanonical: Long,
    val deltaCanonical: Long?,
    val contextSummary: String,
)

data class PersonalRecordItem(
    val exerciseId: String,
    val exerciseDisplayName: String,
    val exerciseType: ExerciseType,
    val recordType: PersonalRecordType,
    val valueCanonical: Long,
    val achievedDate: LocalDate,
    val sourceSessionId: String,
    val sourcePlanName: String,
    val contextSummary: String,
    val isFromLatestSession: Boolean,
    val progressionHistory: List<PrProgressionEntry>,
)

data class ExercisePersonalRecordGroup(
    val exerciseId: String,
    val exerciseDisplayName: String,
    val records: List<PersonalRecordItem>,
)

/**
 * Pure domain Analytics & Personal Records engine (PRD §5.12, §5.13; TA §4.10, §6).
 *
 * Enforces:
 * - One chart point per session (never per set).
 * - Zero fake zeros: sessions without relevant metric data are omitted.
 * - Bodyweight Reps compares Reps Only, Added Weight, and Assisted Weight together.
 * - Bodyweight Weight & Volume use ONLY Added Weight (never Assisted Weight).
 * - Duration Weight uses optional Additional Weight only; Duration NEVER produces volume.
 * - PRs strictly > previous best; ties preserve the oldest valid source record.
 */
object AnalyticsEngine {

    fun filterSessionsByDateRange(
        sessions: List<WorkoutSession>,
        filter: AnalyticsDateFilter,
        today: LocalDate,
    ): List<WorkoutSession> {
        val (start, end) = filter.resolveBounds(today)
        if (start == null && end == null) return sessions
        return sessions.filter { session ->
            val date = HistoryDateTimeValidator.resolveSessionLocalDate(session)
            val afterStart = start == null || !date.isBefore(start)
            val beforeEnd = end == null || !date.isAfter(end)
            afterStart && beforeEnd
        }
    }

    fun computeOverall(
        allSessions: List<WorkoutSession>,
        filter: AnalyticsDateFilter,
        today: LocalDate,
    ): OverallAnalyticsData {
        val filtered = filterSessionsByDateRange(allSessions, filter, today)
        val totalSessions = filtered.size
        val totalCompletedExercises = filtered.sumOf { session ->
            session.exercises.count { it.status == SessionExerciseStatus.COMPLETED }
        }
        val totalSets = filtered.sumOf { WorkoutCalculations.calculateSessionTotalValidSets(it) }
        val totalReps = filtered.sumOf { WorkoutCalculations.calculateSessionTotalReps(it) }
        val totalVolume = filtered.sumOf { WorkoutCalculations.calculateSessionVolumeMgReps(it) }
        val totalDuration = filtered.sumOf { it.activeDurationSeconds.coerceAtLeast(0L) }
        val avgDuration = if (totalSessions > 0) totalDuration / totalSessions else 0L

        val (boundStart, boundEnd) = filter.resolveBounds(today)
        val effectiveEnd = boundEnd ?: today
        val effectiveStart = boundStart ?: filtered
            .map { HistoryDateTimeValidator.resolveSessionLocalDate(it) }
            .minOrNull()
            ?: effectiveEnd

        val spanDays = (ChronoUnit.DAYS.between(effectiveStart, effectiveEnd) + 1L).coerceAtLeast(7L)
        val weeks = (spanDays.toDouble() / 7.0).coerceAtLeast(1.0)
        val months = (spanDays.toDouble() / 30.4375).coerceAtLeast(1.0)

        val freqPerWeek = if (totalSessions > 0) totalSessions.toDouble() / weeks else 0.0
        val freqPerMonth = if (totalSessions > 0) totalSessions.toDouble() / months else 0.0

        // Up to 8 most recent Monday-start weeks in range for consistency bar chart
        val countByWeek = filtered
            .groupingBy {
                DashboardAggregator.startOfMondayWeek(
                    HistoryDateTimeValidator.resolveSessionLocalDate(it),
                )
            }
            .eachCount()

        val endWeek = DashboardAggregator.startOfMondayWeek(effectiveEnd)
        val startWeek = DashboardAggregator.startOfMondayWeek(effectiveStart)
        val rawWeeks = mutableListOf<LocalDate>()
        var cursor = startWeek
        while (!cursor.isAfter(endWeek)) {
            rawWeeks += cursor
            cursor = cursor.plusWeeks(1)
        }
        val displayWeeks = if (rawWeeks.size > 8) rawWeeks.takeLast(8) else rawWeeks
        val buckets = displayWeeks.map { wk ->
            WeeklyFrequencyBucket(
                weekStart = wk,
                sessionCount = countByWeek[wk] ?: 0,
            )
        }

        return OverallAnalyticsData(
            totalSessions = totalSessions,
            totalCompletedExercises = totalCompletedExercises,
            totalSets = totalSets,
            totalReps = totalReps,
            totalVolumeMgReps = totalVolume,
            averageDurationSeconds = avgDuration,
            frequencyPerWeek = freqPerWeek,
            frequencyPerMonth = freqPerMonth,
            weeklyBuckets = buckets,
        )
    }

    /**
     * Computes single-point-per-session Exercise Progress data (PRD §5.12).
     * Omits sessions that have no valid value for [metric] (never inserts fake zeros).
     */
    fun computeExerciseProgress(
        allSessions: List<WorkoutSession>,
        exerciseKey: String,
        exerciseDisplayName: String,
        metric: ExerciseProgressMetric,
        filter: AnalyticsDateFilter,
        today: LocalDate,
    ): ExerciseProgressData {
        // Compute all chronological valid points across ALL history so Previous Session
        // always finds the true prior saved session with relevant metric data (PRD §5.12).
        val allChronologicalPoints = extractPointsForExercise(allSessions, exerciseKey, metric)

        val (start, end) = filter.resolveBounds(today)
        val pointsInRange = allChronologicalPoints.filter { pt ->
            val afterStart = start == null || !pt.date.isBefore(start)
            val beforeEnd = end == null || !pt.date.isAfter(end)
            afterStart && beforeEnd
        }

        // Previous Session = most recent saved session with relevant data prior to the latest point
        // (matches PRD §5.12 & Figma Screen 5: chart latest 17 Nov 85 kg vs Previous 10 Nov 82.5 kg).
        val latestPoint = pointsInRange.lastOrNull()
        val previousPoint = if (latestPoint != null) {
            allChronologicalPoints
                .lastOrNull {
                    it.sessionId != latestPoint.sessionId &&
                        it.startedAtEpochMs <= latestPoint.startedAtEpochMs
                }
        } else {
            allChronologicalPoints.lastOrNull()
        }

        // Best Performance = highest value within the ACTIVE date range (distinct from all-time PR)
        val bestInRange = pointsInRange.maxWithOrNull(
            compareBy<ExerciseProgressPoint> { it.valueCanonical }
                .thenByDescending { it.startedAtEpochMs },
        )

        return ExerciseProgressData(
            exerciseKey = exerciseKey,
            exerciseDisplayName = exerciseDisplayName,
            metric = metric,
            points = pointsInRange,
            previousSessionPoint = previousPoint,
            bestInRangePoint = bestInRange,
        )
    }

    private fun extractPointsForExercise(
        sessions: List<WorkoutSession>,
        exerciseKey: String,
        metric: ExerciseProgressMetric,
    ): List<ExerciseProgressPoint> {
        val chronological = sessions.sortedWith(
            compareBy<WorkoutSession> { it.startedAtEpochMs }
                .thenBy { it.savedAtEpochMs }
                .thenBy { it.id },
        )

        val result = mutableListOf<ExerciseProgressPoint>()
        for (session in chronological) {
            val matchingEx = session.exercises.firstOrNull {
                HistoryFilterEngine.exerciseFilterKey(it) == exerciseKey
            } ?: continue
            val value = extractSessionMetricValue(matchingEx, metric) ?: continue
            result += ExerciseProgressPoint(
                sessionId = session.id,
                date = HistoryDateTimeValidator.resolveSessionLocalDate(session),
                startedAtEpochMs = session.startedAtEpochMs,
                planName = session.planNameSnapshot,
                valueCanonical = value,
            )
        }
        return result
    }

    /**
     * Extracts the single session-level metric value for an exercise, or `null` if not applicable
     * (never fabricates fake zeros — PRD §5.12).
     */
    fun extractSessionMetricValue(
        exercise: WorkoutSessionExercise,
        metric: ExerciseProgressMetric,
    ): Long? {
        if (exercise.sets.isEmpty()) return null
        return when (metric) {
            ExerciseProgressMetric.WEIGHT -> {
                val eligibleWeights = exercise.sets.mapNotNull { set ->
                    val w = set.weightMg ?: return@mapNotNull null
                    when (exercise.exerciseTypeSnapshot) {
                        ExerciseType.WEIGHTED -> w.takeIf { it >= 0L }
                        ExerciseType.BODYWEIGHT -> {
                            // PRD §5.12: ONLY Added Weight; Assisted Weight is not load lifted.
                            if (set.bodyweightMode == BodyweightMode.ADDED_WEIGHT && w > 0L) w else null
                        }
                        ExerciseType.DURATION -> {
                            // PRD §5.12: Duration Weight uses optional Additional Weight only if present (> 0).
                            w.takeIf { it > 0L }
                        }
                    }
                }
                eligibleWeights.maxOrNull()
            }

            ExerciseProgressMetric.REPS -> {
                if (exercise.exerciseTypeSnapshot == ExerciseType.DURATION) return null
                // PRD §5.12: Bodyweight Reps compares Reps Only, Added Weight, and Assisted Weight together.
                exercise.sets.mapNotNull { it.reps?.takeIf { r -> r > 0 }?.toLong() }.maxOrNull()
            }

            ExerciseProgressMetric.VOLUME -> {
                // PRD §5.12: Only WEIGHTED and BODYWEIGHT ADDED_WEIGHT generate volume.
                val hasEligibleSet = exercise.sets.any { set ->
                    when (exercise.exerciseTypeSnapshot) {
                        ExerciseType.WEIGHTED -> (set.weightMg ?: -1L) >= 0L && (set.reps ?: 0) > 0
                        ExerciseType.BODYWEIGHT -> set.bodyweightMode == BodyweightMode.ADDED_WEIGHT &&
                            (set.weightMg ?: 0L) > 0L && (set.reps ?: 0) > 0
                        ExerciseType.DURATION -> false
                    }
                }
                if (!hasEligibleSet) return null
                WorkoutCalculations.calculateExerciseVolumeMgReps(exercise)
            }

            ExerciseProgressMetric.DURATION -> {
                if (exercise.exerciseTypeSnapshot != ExerciseType.DURATION) return null
                exercise.sets.mapNotNull { it.durationSeconds?.takeIf { d -> d > 0 }?.toLong() }.maxOrNull()
            }
        }
    }

    fun computeVolumeAnalytics(
        allSessions: List<WorkoutSession>,
        filter: AnalyticsDateFilter,
        liveExerciseNamesById: Map<String, String>,
        today: LocalDate,
    ): VolumeAnalyticsData {
        val filtered = filterSessionsByDateRange(allSessions, filter, today)
            .sortedWith(
                compareBy<WorkoutSession> { it.startedAtEpochMs }
                    .thenBy { it.savedAtEpochMs },
            )

        val sessionPoints = mutableListOf<VolumeSessionPoint>()
        val volumeByExerciseKey = LinkedHashMap<String, Long>()
        val nameByExerciseKey = LinkedHashMap<String, String>()
        val sessionCountByExerciseKey = LinkedHashMap<String, Int>()

        for (session in filtered) {
            val sessionVol = WorkoutCalculations.calculateSessionVolumeMgReps(session)
            if (sessionVol > 0L) {
                sessionPoints += VolumeSessionPoint(
                    sessionId = session.id,
                    date = HistoryDateTimeValidator.resolveSessionLocalDate(session),
                    startedAtEpochMs = session.startedAtEpochMs,
                    planName = session.planNameSnapshot,
                    totalVolumeMgReps = sessionVol,
                )
            }
            for (ex in session.exercises) {
                val exVol = WorkoutCalculations.calculateExerciseVolumeMgReps(ex)
                if (exVol > 0L) {
                    val key = HistoryFilterEngine.exerciseFilterKey(ex)
                    volumeByExerciseKey[key] = (volumeByExerciseKey[key] ?: 0L) + exVol
                    nameByExerciseKey[key] = HistoryFilterEngine.resolveExerciseDisplayName(ex, liveExerciseNamesById)
                    sessionCountByExerciseKey[key] = (sessionCountByExerciseKey[key] ?: 0) + 1
                }
            }
        }

        val totalVolume = sessionPoints.sumOf { it.totalVolumeMgReps }
        val avgVolume = if (sessionPoints.isNotEmpty()) totalVolume / sessionPoints.size else 0L
        val highest = sessionPoints.maxWithOrNull(
            compareBy<VolumeSessionPoint> { it.totalVolumeMgReps }
                .thenByDescending { it.startedAtEpochMs },
        )

        val breakdown = volumeByExerciseKey.entries
            .sortedByDescending { it.value }
            .map { (key, vol) ->
                ExerciseVolumeRank(
                    exerciseKey = key,
                    displayName = nameByExerciseKey[key].orEmpty(),
                    totalVolumeMgReps = vol,
                    shareFraction = if (totalVolume > 0L) (vol.toDouble() / totalVolume.toDouble()).toFloat() else 0f,
                    sessionCount = sessionCountByExerciseKey[key] ?: 0,
                )
            }

        return VolumeAnalyticsData(
            totalVolumeMgReps = totalVolume,
            averageVolumePerSessionMgReps = avgVolume,
            eligibleSessionCount = sessionPoints.size,
            highestVolumeSession = highest,
            sessionPoints = sessionPoints,
            exerciseBreakdown = breakdown,
        )
    }

    /**
     * Computes grouped Personal Records with complete chronological progression history (PRD §5.13).
     * Always sweeps all saved sessions chronologically so all-time PRs and tie-breaking are exact,
     * and optionally filters displayed records when a non-All-Time date range is applied.
     */
    fun computePersonalRecordGroups(
        allSessions: List<WorkoutSession>,
        liveExerciseNamesById: Map<String, String>,
        formatSetContext: (WorkoutSessionExercise, PersonalRecordType, String?, Long) -> String,
    ): List<ExercisePersonalRecordGroup> {
        val chronological = allSessions.sortedWith(
            compareBy<WorkoutSession> { it.startedAtEpochMs }
                .thenBy { it.savedAtEpochMs }
                .thenBy { it.id },
        )
        val latestSessionId = chronological.lastOrNull()?.id

        val highlightsBySession = PersonalRecordCalculator.computeHighlightsBySession(chronological)
        val sessionById = chronological.associateBy { it.id }

        // Group chronological progression entries per (exerciseId, recordType)
        val progressionByKey = LinkedHashMap<Pair<String, PersonalRecordType>, MutableList<PrProgressionEntry>>()
        val exerciseTypeById = LinkedHashMap<String, ExerciseType>()
        val snapshotNameById = LinkedHashMap<String, String>()

        for (session in chronological) {
            val sessionHighlights = highlightsBySession[session.id].orEmpty()
            val sessionDate = HistoryDateTimeValidator.resolveSessionLocalDate(session)

            for (hl in sessionHighlights) {
                val sessionEx = session.exercises.firstOrNull { it.id == hl.sessionExerciseId } ?: continue
                exerciseTypeById[hl.exerciseId] = sessionEx.exerciseTypeSnapshot
                snapshotNameById[hl.exerciseId] = sessionEx.exerciseNameSnapshot

                val key = hl.exerciseId to hl.recordType
                val list = progressionByKey.getOrPut(key) { mutableListOf() }
                val previousVal = list.lastOrNull()?.valueCanonical
                val delta = previousVal?.let { hl.valueCanonical - it }

                list += PrProgressionEntry(
                    sessionId = session.id,
                    planName = session.planNameSnapshot,
                    date = sessionDate,
                    startedAtEpochMs = session.startedAtEpochMs,
                    valueCanonical = hl.valueCanonical,
                    deltaCanonical = delta,
                    contextSummary = formatSetContext(sessionEx, hl.recordType, hl.sourceSetId, hl.valueCanonical),
                )
            }
        }

        val itemsByExercise = LinkedHashMap<String, MutableList<PersonalRecordItem>>()
        for ((key, entries) in progressionByKey) {
            val (exerciseId, recordType) = key
            val best = entries.lastOrNull() ?: continue
            val displayName = liveExerciseNamesById[exerciseId]
                ?: snapshotNameById[exerciseId]
                ?: "Exercise"
            val exType = exerciseTypeById[exerciseId] ?: ExerciseType.WEIGHTED
            val bestSession = sessionById[best.sessionId]

            itemsByExercise.getOrPut(exerciseId) { mutableListOf() } += PersonalRecordItem(
                exerciseId = exerciseId,
                exerciseDisplayName = displayName,
                exerciseType = exType,
                recordType = recordType,
                valueCanonical = best.valueCanonical,
                achievedDate = best.date,
                sourceSessionId = best.sessionId,
                sourcePlanName = bestSession?.planNameSnapshot ?: best.planName,
                contextSummary = best.contextSummary,
                isFromLatestSession = best.sessionId == latestSessionId,
                progressionHistory = entries.reversed(), // newest first for timeline display
            )
        }

        val typeOrder = listOf(
            PersonalRecordType.MAX_WEIGHT,
            PersonalRecordType.MAX_REPS,
            PersonalRecordType.MAX_VOLUME,
            PersonalRecordType.MAX_DURATION,
        )

        return itemsByExercise.entries
            .map { (exerciseId, items) ->
                val displayName = liveExerciseNamesById[exerciseId]
                    ?: snapshotNameById[exerciseId]
                    ?: "Exercise"
                ExercisePersonalRecordGroup(
                    exerciseId = exerciseId,
                    exerciseDisplayName = displayName,
                    records = items.sortedBy { typeOrder.indexOf(it.recordType) },
                )
            }
            .sortedWith(
                compareByDescending<ExercisePersonalRecordGroup> { group ->
                    group.records.maxOfOrNull { it.achievedDate } ?: LocalDate.MIN
                }.thenBy { it.exerciseDisplayName.lowercase() },
            )
    }
}
