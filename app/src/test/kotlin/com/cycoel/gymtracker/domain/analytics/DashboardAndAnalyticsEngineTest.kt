package com.cycoel.gymtracker.domain.analytics

import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardAndAnalyticsEngineTest {

    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 24) // Tuesday

    private fun ms(date: LocalDate, hour: Int = 18): Long =
        date.atTime(LocalTime.of(hour, 0)).atZone(utc).toInstant().toEpochMilli()

    private fun session(
        id: String,
        date: LocalDate,
        planName: String = "Push Day A",
        activeDurationSeconds: Long = 3_600L,
        exercises: List<WorkoutSessionExercise>,
    ): WorkoutSession {
        val start = ms(date)
        return WorkoutSession(
            id = id,
            planId = "plan_1",
            planNameSnapshot = planName,
            startedAtEpochMs = start,
            endedAtEpochMs = start + activeDurationSeconds * 1000L,
            activeDurationSeconds = activeDurationSeconds,
            timezoneId = "UTC",
            utcOffsetSeconds = 0,
            note = "",
            savedAtEpochMs = start + activeDurationSeconds * 1000L,
            schemaVersion = 1,
            exercises = exercises,
        )
    }

    private fun ex(
        id: String,
        sessionId: String,
        exerciseId: String,
        name: String,
        type: ExerciseType,
        sets: List<WorkoutSet>,
    ): WorkoutSessionExercise = WorkoutSessionExercise(
        id = id,
        sessionId = sessionId,
        exerciseId = exerciseId,
        exerciseNameSnapshot = name,
        exerciseTypeSnapshot = type,
        position = 0,
        status = if (sets.isNotEmpty()) SessionExerciseStatus.COMPLETED else SessionExerciseStatus.SKIPPED,
        sets = sets,
    )

    private fun set(
        id: String,
        exId: String,
        pos: Int = 0,
        mode: BodyweightMode? = null,
        kg: Double? = null,
        reps: Int? = null,
        durSec: Int? = null,
    ): WorkoutSet = WorkoutSet(
        id = id,
        sessionExerciseId = exId,
        position = pos,
        bodyweightMode = mode,
        weightMg = kg?.let { WeightConverter.kgToMg(it) },
        reps = reps,
        durationSeconds = durSec,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )

    @Test
    fun dashboardAggregator_filtersPeriodsMondayFirst_andBuildsWeekStripAndRecentWorkout() {
        val lastYear = session(
            id = "s_2025",
            date = LocalDate.of(2025, 12, 20),
            exercises = listOf(ex("e0", "s_2025", "ex_b", "Bench", ExerciseType.WEIGHTED, listOf(set("st0", "e0", kg = 60.0, reps = 10)))),
        )
        val earlierThisYear = session(
            id = "s_oct",
            date = LocalDate.of(2026, 10, 5),
            exercises = listOf(ex("e1", "s_oct", "ex_b", "Bench", ExerciseType.WEIGHTED, listOf(set("st1", "e1", kg = 70.0, reps = 8)))),
        )
        val thisMonth = session(
            id = "s_nov10",
            date = LocalDate.of(2026, 11, 10),
            exercises = listOf(ex("e2", "s_nov10", "ex_b", "Bench", ExerciseType.WEIGHTED, listOf(set("st2", "e2", kg = 80.0, reps = 8)))),
        )
        val thisWeekMon = session(
            id = "s_nov23",
            date = LocalDate.of(2026, 11, 23), // Monday of today's week (Nov 24 is Tue)
            exercises = listOf(ex("e3", "s_nov23", "ex_b", "Bench", ExerciseType.WEIGHTED, listOf(set("st3", "e3", kg = 85.0, reps = 6)))),
        )
        val all = listOf(lastYear, earlierThisYear, thisMonth, thisWeekMon)

        assertEquals(4, DashboardAggregator.buildSummary(all, DashboardPeriod.ALL_TIME, today).workoutCount)
        assertEquals(3, DashboardAggregator.buildSummary(all, DashboardPeriod.THIS_YEAR, today).workoutCount)
        assertEquals(2, DashboardAggregator.buildSummary(all, DashboardPeriod.THIS_MONTH, today).workoutCount)

        val weekSummary = DashboardAggregator.buildSummary(all, DashboardPeriod.THIS_WEEK, today)
        assertEquals(1, weekSummary.workoutCount)
        assertEquals(7, weekSummary.weekDays.size)
        assertEquals(DayOfWeek.MONDAY, weekSummary.weekDays.first().date.dayOfWeek)
        assertTrue(weekSummary.weekDays[0].hasWorkout) // Mon Nov 23
        assertTrue(weekSummary.weekDays[1].isToday) // Tue Nov 24
        assertFalse(weekSummary.weekDays[1].hasWorkout)

        assertNotNull(weekSummary.recentWorkout)
        assertEquals("s_nov23", weekSummary.recentWorkout!!.sessionId)
        assertEquals(1, weekSummary.recentWorkout!!.prCount) // Max Weight 85 > 80
    }

    @Test
    fun exerciseProgress_bodyweightAndDurationRules_noFakeZeros_andRangeBestVsAllTime() {
        // Pull Up (Bodyweight) across 3 sessions with mixed modes:
        // Nov 1: Assisted Weight (-15 kg x 14 reps) -> eligible for REPS (14), NOT WEIGHT, NOT VOLUME!
        // Nov 10: Reps Only (12 reps) -> eligible for REPS (12), NOT WEIGHT, NOT VOLUME!
        // Nov 17: Added Weight (+10 kg x 8 reps) -> eligible for REPS (8), WEIGHT (10kg), VOLUME (80kg)!
        val s1 = session(
            id = "s1",
            date = LocalDate.of(2026, 11, 1),
            exercises = listOf(
                ex(
                    "e1", "s1", "ex_pull", "Pull Up", ExerciseType.BODYWEIGHT,
                    listOf(set("st1", "e1", mode = BodyweightMode.ASSISTED_WEIGHT, kg = 15.0, reps = 14)),
                ),
            ),
        )
        val s2 = session(
            id = "s2",
            date = LocalDate.of(2026, 11, 10),
            exercises = listOf(
                ex(
                    "e2", "s2", "ex_pull", "Pull Up", ExerciseType.BODYWEIGHT,
                    listOf(set("st2", "e2", mode = BodyweightMode.REPS_ONLY, reps = 12)),
                ),
            ),
        )
        val s3 = session(
            id = "s3",
            date = LocalDate.of(2026, 11, 17),
            exercises = listOf(
                ex(
                    "e3", "s3", "ex_pull", "Pull Up", ExerciseType.BODYWEIGHT,
                    listOf(
                        set("st3a", "e3", pos = 0, mode = BodyweightMode.ADDED_WEIGHT, kg = 10.0, reps = 8),
                        set("st3b", "e3", pos = 1, mode = BodyweightMode.ADDED_WEIGHT, kg = 12.5, reps = 6),
                    ),
                ),
            ),
        )
        val sessions = listOf(s1, s2, s3)
        val key = HistoryFilterEngine.exerciseFilterKey(s1.exercises.single())

        // 1. REPS combines all 3 bodyweight modes (1 point per session -> 3 points)
        val repsAll = AnalyticsEngine.computeExerciseProgress(
            allSessions = sessions,
            exerciseKey = key,
            exerciseDisplayName = "Pull Up",
            metric = ExerciseProgressMetric.REPS,
            filter = AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME),
            today = today,
        )
        assertEquals(listOf(14L, 12L, 8L), repsAll.points.map { it.valueCanonical })
        assertEquals("s2", repsAll.previousSessionPoint!!.sessionId) // prior to s3
        assertEquals(14L, repsAll.bestInRangePoint!!.valueCanonical)

        // 2. Active range 7d (Nov 18..24 has 0, 30d has all 3; Custom Nov 9..20 excludes Nov 1!)
        val repsCustom = AnalyticsEngine.computeExerciseProgress(
            allSessions = sessions,
            exerciseKey = key,
            exerciseDisplayName = "Pull Up",
            metric = ExerciseProgressMetric.REPS,
            filter = AnalyticsDateFilter(
                preset = AnalyticsDateRangePreset.CUSTOM,
                customStart = LocalDate.of(2026, 11, 9),
                customEnd = LocalDate.of(2026, 11, 20),
            ),
            today = today,
        )
        assertEquals(listOf(12L, 8L), repsCustom.points.map { it.valueCanonical })
        // Best in active range = 12 (NOT all-time PR 14!)
        assertEquals(12L, repsCustom.bestInRangePoint!!.valueCanonical)

        // 3. WEIGHT omits Assisted & Reps-Only sessions (no fake zeros -> only s3 with max 12.5 kg!)
        val weightProg = AnalyticsEngine.computeExerciseProgress(
            allSessions = sessions,
            exerciseKey = key,
            exerciseDisplayName = "Pull Up",
            metric = ExerciseProgressMetric.WEIGHT,
            filter = AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME),
            today = today,
        )
        assertEquals(1, weightProg.points.size)
        assertEquals(WeightConverter.kgToMg(12.5), weightProg.points.single().valueCanonical)
        assertNull(weightProg.previousSessionPoint)

        // 4. VOLUME omits Assisted & Reps-Only sessions -> only s3 (10*8 + 12.5*6 = 155 kg)
        val volProg = AnalyticsEngine.computeExerciseProgress(
            allSessions = sessions,
            exerciseKey = key,
            exerciseDisplayName = "Pull Up",
            metric = ExerciseProgressMetric.VOLUME,
            filter = AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME),
            today = today,
        )
        assertEquals(1, volProg.points.size)
        assertEquals(WeightConverter.kgToMg(155.0), volProg.points.single().valueCanonical)

        // 5. DURATION with optional Additional Weight: eligible for DURATION and WEIGHT, NEVER VOLUME!
        val plankSession = session(
            id = "s_plank",
            date = LocalDate.of(2026, 11, 20),
            exercises = listOf(
                ex(
                    "e_p", "s_plank", "ex_plank", "Plank", ExerciseType.DURATION,
                    listOf(set("st_p", "e_p", kg = 10.0, durSec = 120)),
                ),
            ),
        )
        val plankKey = HistoryFilterEngine.exerciseFilterKey(plankSession.exercises.single())
        assertEquals(
            120L,
            AnalyticsEngine.computeExerciseProgress(
                listOf(plankSession), plankKey, "Plank", ExerciseProgressMetric.DURATION,
                AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME), today,
            ).points.single().valueCanonical,
        )
        assertEquals(
            WeightConverter.kgToMg(10.0),
            AnalyticsEngine.computeExerciseProgress(
                listOf(plankSession), plankKey, "Plank", ExerciseProgressMetric.WEIGHT,
                AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME), today,
            ).points.single().valueCanonical,
        )
        assertTrue(
            AnalyticsEngine.computeExerciseProgress(
                listOf(plankSession), plankKey, "Plank", ExerciseProgressMetric.VOLUME,
                AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME), today,
            ).points.isEmpty(),
        )
    }

    @Test
    fun overallVolumeAndPrProgression_calculateCorrectly_withGlobalRenameAndDeltas() {
        val s1 = session(
            id = "s1",
            date = LocalDate.of(2026, 11, 10),
            activeDurationSeconds = 3_000L,
            exercises = listOf(
                ex("e1", "s1", "ex_bench", "Bench Press", ExerciseType.WEIGHTED, listOf(set("st1", "e1", kg = 80.0, reps = 8))),
            ),
        )
        val s2 = session(
            id = "s2",
            date = LocalDate.of(2026, 11, 17),
            activeDurationSeconds = 3_600L,
            exercises = listOf(
                ex("e2", "s2", "ex_bench", "Bench Press", ExerciseType.WEIGHTED, listOf(set("st2", "e2", kg = 85.0, reps = 6))),
            ),
        )
        val liveNames = mapOf("ex_bench" to "Flat Barbell Bench")

        val overall = AnalyticsEngine.computeOverall(
            listOf(s1, s2),
            AnalyticsDateFilter(AnalyticsDateRangePreset.M3),
            today,
        )
        assertEquals(2, overall.totalSessions)
        assertEquals(2, overall.totalCompletedExercises)
        assertEquals(2, overall.totalSets)
        assertEquals(14, overall.totalReps)
        assertEquals(3_300L, overall.averageDurationSeconds)

        val volume = AnalyticsEngine.computeVolumeAnalytics(
            listOf(s1, s2),
            AnalyticsDateFilter(AnalyticsDateRangePreset.M3),
            liveNames,
            today,
        )
        // s1: 640 kg, s2: 510 kg -> total 1150 kg, highest is s1
        assertEquals(WeightConverter.kgToMg(1_150.0), volume.totalVolumeMgReps)
        assertEquals("s1", volume.highestVolumeSession!!.sessionId)
        assertEquals("Flat Barbell Bench", volume.exerciseBreakdown.single().displayName)

        val prGroups = AnalyticsEngine.computePersonalRecordGroups(
            listOf(s1, s2),
            liveNames,
            formatSetContext = { _, _, _, _ -> "ctx" },
        )
        val benchGroup = prGroups.single()
        assertEquals("Flat Barbell Bench", benchGroup.exerciseDisplayName)
        val maxWeight = benchGroup.records.first { it.recordType == PersonalRecordType.MAX_WEIGHT }
        assertEquals(WeightConverter.kgToMg(85.0), maxWeight.valueCanonical)
        assertTrue(maxWeight.isFromLatestSession)
        // Progression history newest-first: [85kg (+5kg), 80kg (null delta)]
        assertEquals(2, maxWeight.progressionHistory.size)
        assertEquals(WeightConverter.kgToMg(5.0), maxWeight.progressionHistory[0].deltaCanonical)
        assertNull(maxWeight.progressionHistory[1].deltaCanonical)

        val maxReps = benchGroup.records.first { it.recordType == PersonalRecordType.MAX_REPS }
        assertEquals(8L, maxReps.valueCanonical)
        assertFalse(maxReps.isFromLatestSession) // achieved on s1, not latest s2
    }
}
