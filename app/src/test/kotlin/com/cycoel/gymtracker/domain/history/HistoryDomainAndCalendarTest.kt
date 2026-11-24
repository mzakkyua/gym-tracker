package com.cycoel.gymtracker.domain.history

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryDomainAndCalendarTest {

    private class SeqIds : IdGenerator {
        private var n = 0
        override fun nextId(): String = "id_${++n}"
    }

    private val utc = ZoneId.of("UTC")

    private fun epoch(date: LocalDate, time: LocalTime, zone: ZoneId = utc): Long =
        date.atTime(time).atZone(zone).toInstant().toEpochMilli()

    private fun sampleSession(
        id: String,
        planId: String? = "plan_push",
        planName: String = "Push Day A",
        date: LocalDate = LocalDate.of(2026, 11, 17),
        startTime: LocalTime = LocalTime.of(18, 0),
        endTime: LocalTime = LocalTime.of(19, 0),
        activeDurationSeconds: Long = 3_500L,
        exercises: List<WorkoutSessionExercise> = emptyList(),
    ): WorkoutSession {
        val startMs = epoch(date, startTime)
        val endMs = epoch(date, endTime)
        return WorkoutSession(
            id = id,
            planId = planId,
            planNameSnapshot = planName,
            startedAtEpochMs = startMs,
            endedAtEpochMs = endMs,
            activeDurationSeconds = activeDurationSeconds,
            timezoneId = utc.id,
            utcOffsetSeconds = 0,
            note = "",
            savedAtEpochMs = endMs,
            schemaVersion = 1,
            exercises = exercises,
        )
    }

    private fun weightedExercise(
        id: String,
        sessionId: String,
        exerciseId: String? = "ex_bench",
        nameSnapshot: String = "Bench Press",
        sets: List<Pair<Double, Int>>,
    ): WorkoutSessionExercise = WorkoutSessionExercise(
        id = id,
        sessionId = sessionId,
        exerciseId = exerciseId,
        exerciseNameSnapshot = nameSnapshot,
        exerciseTypeSnapshot = ExerciseType.WEIGHTED,
        position = 0,
        status = if (sets.isNotEmpty()) SessionExerciseStatus.COMPLETED else SessionExerciseStatus.SKIPPED,
        sets = sets.mapIndexed { idx, (kg, reps) ->
            WorkoutSet(
                id = "${id}_set_$idx",
                sessionExerciseId = id,
                position = idx,
                weightMg = WeightConverter.kgToMg(kg),
                reps = reps,
                createdAtEpochMs = 1_000L,
                updatedAtEpochMs = 1_000L,
            )
        },
    )

    @Test
    fun dateTimeValidator_rejectsFutureDate_andEndBeforeStart_andAllowsMidnightCrossing() {
        val nowMs = epoch(LocalDate.of(2026, 11, 18), LocalTime.of(12, 0))

        // Future date rejected
        val future = HistoryDateTimeValidator.validateAndBuild(
            date = LocalDate.of(2026, 11, 19),
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 0),
            endsNextDay = false,
            zoneId = utc,
            nowEpochMs = nowMs,
        )
        assertTrue(future is DateTimeValidationResult.Invalid)

        // End before Start on same day rejected
        val inverted = HistoryDateTimeValidator.validateAndBuild(
            date = LocalDate.of(2026, 11, 17),
            startTime = LocalTime.of(18, 2),
            endTime = LocalTime.of(17, 50),
            endsNextDay = false,
            zoneId = utc,
            nowEpochMs = nowMs,
        )
        assertTrue(inverted is DateTimeValidationResult.Invalid)

        // Midnight crossing allowed when endsNextDay = true
        val midnight = HistoryDateTimeValidator.validateAndBuild(
            date = LocalDate.of(2026, 11, 17),
            startTime = LocalTime.of(23, 30),
            endTime = LocalTime.of(0, 30),
            endsNextDay = true,
            zoneId = utc,
            nowEpochMs = nowMs,
        )
        assertTrue(midnight is DateTimeValidationResult.Valid)
        val valid = midnight as DateTimeValidationResult.Valid
        assertEquals(3_600_000L, valid.endedAtEpochMs - valid.startedAtEpochMs)
    }

    @Test
    fun historyFilterEngine_supportsPlanAndCrossSessionExerciseSearch_combinedFilters_globalRename_andSorting() {
        val s1 = sampleSession(
            id = "s1",
            planId = "p1",
            planName = "Push Day A",
            date = LocalDate.of(2026, 11, 11),
            activeDurationSeconds = 3_600L,
            exercises = listOf(weightedExercise("se1", "s1", "ex_bench", "Bench Press", listOf(80.0 to 8))),
        )
        val s2 = sampleSession(
            id = "s2",
            planId = "p2",
            planName = "Pull Day",
            date = LocalDate.of(2026, 11, 14),
            activeDurationSeconds = 2_400L,
            exercises = listOf(weightedExercise("se2", "s2", "ex_row", "Barbell Row", listOf(70.0 to 10))),
        )
        val s3 = sampleSession(
            id = "s3",
            planId = "p1",
            planName = "Push Day A",
            date = LocalDate.of(2026, 11, 17),
            activeDurationSeconds = 3_000L,
            exercises = listOf(weightedExercise("se3", "s3", "ex_bench", "Bench Press", listOf(90.0 to 10))),
        )

        // Global Rename: Bench Press renamed to Flat Barbell Press
        val liveNames = mapOf("ex_bench" to "Flat Barbell Press", "ex_row" to "Barbell Row")

        // Cross-session Exercise search using renamed name
        val byRenamedExercise = HistoryFilterEngine.filterAndSort(
            sessions = listOf(s1, s2, s3),
            criteria = HistoryFilterCriteria(searchQuery = "flat barbell"),
            liveExerciseNamesById = liveNames,
        )
        assertEquals(listOf("s3", "s1"), byRenamedExercise.map { it.id })

        // Combined Date Range + Plan filter
        val combined = HistoryFilterEngine.filterAndSort(
            sessions = listOf(s1, s2, s3),
            criteria = HistoryFilterCriteria(
                startDate = LocalDate.of(2026, 11, 12),
                endDate = LocalDate.of(2026, 11, 18),
                selectedPlanKey = HistoryFilterEngine.planFilterKey(s3),
            ),
            liveExerciseNamesById = liveNames,
        )
        assertEquals(listOf("s3"), combined.map { it.id })

        // Sort orders: Oldest, Duration, Total Volume
        val oldest = HistoryFilterEngine.filterAndSort(
            listOf(s1, s2, s3),
            HistoryFilterCriteria(sortOrder = HistorySortOrder.OLDEST_FIRST),
            liveNames,
        )
        assertEquals(listOf("s1", "s2", "s3"), oldest.map { it.id })

        val byDuration = HistoryFilterEngine.filterAndSort(
            listOf(s1, s2, s3),
            HistoryFilterCriteria(sortOrder = HistorySortOrder.DURATION),
            liveNames,
        )
        assertEquals(listOf("s1", "s3", "s2"), byDuration.map { it.id })

        val byVolume = HistoryFilterEngine.filterAndSort(
            listOf(s1, s2, s3),
            HistoryFilterCriteria(sortOrder = HistorySortOrder.TOTAL_VOLUME),
            liveNames,
        )
        // s3: 90*10=900, s2: 70*10=700, s1: 80*8=640
        assertEquals(listOf("s3", "s2", "s1"), byVolume.map { it.id })
    }

    @Test
    fun prRebuild_handlesChronologicalTieBreaking_andFallbackWhenLatestDeleted() {
        val ids = SeqIds()
        val s1 = sampleSession(
            id = "s1",
            date = LocalDate.of(2026, 11, 10),
            exercises = listOf(weightedExercise("se1", "s1", "ex_bench", "Bench Press", listOf(80.0 to 8))),
        )
        val s2Tie = sampleSession(
            id = "s2",
            date = LocalDate.of(2026, 11, 12),
            exercises = listOf(weightedExercise("se2", "s2", "ex_bench", "Bench Press", listOf(80.0 to 8))),
        )
        val s3NewPr = sampleSession(
            id = "s3",
            date = LocalDate.of(2026, 11, 17),
            exercises = listOf(weightedExercise("se3", "s3", "ex_bench", "Bench Press", listOf(85.0 to 6))),
        )

        // All 3 sessions: s1 broke 3 PRs, s2 was a tie (0 PRs), s3 broke Max Weight only (85 > 80)
        val rebuiltAll = PersonalRecordCalculator.rebuildAll(listOf(s3NewPr, s1, s2Tie), ids)
        val benchPrs = rebuiltAll.projectionsByExercise["ex_bench"]!!.associateBy { it.recordType }
        assertEquals("s3", benchPrs[PersonalRecordType.MAX_WEIGHT]!!.sourceSessionId)
        assertEquals("s1", benchPrs[PersonalRecordType.MAX_REPS]!!.sourceSessionId) // oldest tie wins
        assertEquals("s1", benchPrs[PersonalRecordType.MAX_VOLUME]!!.sourceSessionId) // 640 > 510

        assertEquals(3, rebuiltAll.highlightsBySession["s1"]?.size)
        assertTrue(rebuiltAll.highlightsBySession["s2"].isNullOrEmpty())
        assertEquals(1, rebuiltAll.highlightsBySession["s3"]?.size)

        // Delete s1 (oldest 80x8) -> tie fallback promotes s2 for Max Reps & Max Volume
        val afterDeleteS1 = PersonalRecordCalculator.rebuildAll(listOf(s2Tie, s3NewPr), ids)
        val benchAfter = afterDeleteS1.projectionsByExercise["ex_bench"]!!.associateBy { it.recordType }
        assertEquals("s2", benchAfter[PersonalRecordType.MAX_REPS]!!.sourceSessionId)
        assertEquals("s2", benchAfter[PersonalRecordType.MAX_VOLUME]!!.sourceSessionId)
        assertEquals("s3", benchAfter[PersonalRecordType.MAX_WEIGHT]!!.sourceSessionId)
    }

    @Test
    fun prRebuild_bodyweightAssistedWeightNeverCountsAsMaxWeightOrVolume() {
        val bwExercise = WorkoutSessionExercise(
            id = "se_bw",
            sessionId = "s_bw",
            exerciseId = "ex_pullup",
            exerciseNameSnapshot = "Pull Up",
            exerciseTypeSnapshot = ExerciseType.BODYWEIGHT,
            position = 0,
            status = SessionExerciseStatus.COMPLETED,
            sets = listOf(
                WorkoutSet(
                    id = "set_assist",
                    sessionExerciseId = "se_bw",
                    position = 0,
                    bodyweightMode = BodyweightMode.ASSISTED_WEIGHT,
                    weightMg = WeightConverter.kgToMg(20.0),
                    reps = 12,
                    createdAtEpochMs = 1L,
                    updatedAtEpochMs = 1L,
                ),
            ),
        )
        val session = sampleSession(id = "s_bw", exercises = listOf(bwExercise))
        val rebuilt = PersonalRecordCalculator.rebuildAll(listOf(session), SeqIds())
        val prs = rebuilt.projectionsByExercise["ex_pullup"]!!.associateBy { it.recordType }

        assertFalse(PersonalRecordType.MAX_WEIGHT in prs)
        assertFalse(PersonalRecordType.MAX_VOLUME in prs)
        assertEquals(12L, prs[PersonalRecordType.MAX_REPS]!!.valueCanonical)
    }

    @Test
    fun calendarAggregator_buildsMondayFirstMonthGrid_withMultiWorkoutCounts() {
        val s1 = sampleSession(id = "s1", date = LocalDate.of(2026, 11, 17), startTime = LocalTime.of(7, 10))
        val s2 = sampleSession(id = "s2", date = LocalDate.of(2026, 11, 17), startTime = LocalTime.of(18, 2))
        val s3 = sampleSession(id = "s3", date = LocalDate.of(2026, 11, 10), startTime = LocalTime.of(9, 0))

        val grid = CalendarAggregator.buildMonthGrid(
            yearMonth = YearMonth.of(2026, 11),
            sessions = listOf(s1, s2, s3),
            today = LocalDate.of(2026, 11, 18),
            selectedDate = LocalDate.of(2026, 11, 17),
        )

        assertEquals(DayOfWeek.MONDAY, grid.cells.first().date.dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, grid.cells.last().date.dayOfWeek)
        assertEquals(0, grid.cells.size % 7)

        val nov17 = grid.cells.first { it.date == LocalDate.of(2026, 11, 17) }
        assertEquals(2, nov17.sessionCount)
        assertTrue(nov17.isSelected)
        assertFalse(nov17.isToday)

        val nov18 = grid.cells.first { it.date == LocalDate.of(2026, 11, 18) }
        assertTrue(nov18.isToday)

        // Multi-session day sorted newest first (18:02 before 07:10)
        assertEquals(listOf("s2", "s1"), grid.sessionsByDate[LocalDate.of(2026, 11, 17)]!!.map { it.id })
    }
}
