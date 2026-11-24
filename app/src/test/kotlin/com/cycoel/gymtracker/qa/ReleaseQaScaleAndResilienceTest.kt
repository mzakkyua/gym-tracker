package com.cycoel.gymtracker.qa

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.backup.BackupArchiveCodec
import com.cycoel.gymtracker.data.backup.BackupArchiveReadResult
import com.cycoel.gymtracker.data.backup.BackupCategoryDto
import com.cycoel.gymtracker.data.backup.BackupCountsDto
import com.cycoel.gymtracker.data.backup.BackupExerciseDto
import com.cycoel.gymtracker.data.backup.BackupFormatSpec
import com.cycoel.gymtracker.data.backup.BackupManifestDto
import com.cycoel.gymtracker.data.backup.BackupPayloadDto
import com.cycoel.gymtracker.data.backup.BackupWorkoutPlanDto
import com.cycoel.gymtracker.data.backup.BackupWorkoutSessionDto
import com.cycoel.gymtracker.data.backup.BackupWorkoutSessionExerciseDto
import com.cycoel.gymtracker.data.backup.BackupWorkoutSetDto
import com.cycoel.gymtracker.data.export.CsvZipExportWriter
import com.cycoel.gymtracker.data.export.ExportDatasetBuilder
import com.cycoel.gymtracker.data.export.ExportSelection
import com.cycoel.gymtracker.data.export.RawExportSource
import com.cycoel.gymtracker.data.export.XlsxExportWriter
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateFilter
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateRangePreset
import com.cycoel.gymtracker.domain.analytics.AnalyticsEngine
import com.cycoel.gymtracker.domain.analytics.DashboardAggregator
import com.cycoel.gymtracker.domain.analytics.DashboardPeriod
import com.cycoel.gymtracker.domain.analytics.ExerciseProgressMetric
import com.cycoel.gymtracker.domain.history.HistoryFilterCriteria
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.history.HistorySortOrder
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Milestone 8 Release QA — Large-dataset performance gate (1,000 sessions / 10,000 sets; PRD §6)
 * and low-storage I/O failure resilience verification.
 */
class ReleaseQaScaleAndResilienceTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("gym_m8_scale_qa").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun scaleGate_1000Sessions_10000Sets_analyticsHistoryBackupAndStreamingExportsStayFast() {
        val sessionCount = 1_000
        val setsPerSession = 10 // 10,000 total sets
        val baseDate = LocalDate.of(2023, 1, 1)

        val sessions = ArrayList<WorkoutSession>(sessionCount)
        val backupSessions = ArrayList<BackupWorkoutSessionDto>(sessionCount)
        val backupSessionExercises = ArrayList<BackupWorkoutSessionExerciseDto>(sessionCount * 2)
        val backupSets = ArrayList<BackupWorkoutSetDto>(sessionCount * setsPerSession)

        for (i in 0 until sessionCount) {
            val d = baseDate.plusDays(i.toLong())
            val startMs = d.atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            val endMs = startMs + 3_600_000L
            val sessId = "sess_$i"
            val seBenchId = "se_b_$i"
            val seSquatId = "se_s_$i"

            val benchSets = (0 until 5).map { s ->
                val wMg = WeightConverter.kgToMg(60.0 + (i % 60) * 0.5 + s * 2.5)
                WorkoutSet(
                    id = "set_b_${i}_$s",
                    sessionExerciseId = seBenchId,
                    position = s,
                    status = WorkoutSetStatus.COMPLETED,
                    weightMg = wMg,
                    reps = 8,
                    createdAtEpochMs = startMs,
                    updatedAtEpochMs = startMs,
                )
            }
            val squatSets = (0 until 5).map { s ->
                val wMg = WeightConverter.kgToMg(80.0 + (i % 80) * 0.5 + s * 2.5)
                WorkoutSet(
                    id = "set_s_${i}_$s",
                    sessionExerciseId = seSquatId,
                    position = s,
                    status = WorkoutSetStatus.COMPLETED,
                    weightMg = wMg,
                    reps = 6,
                    createdAtEpochMs = startMs,
                    updatedAtEpochMs = startMs,
                )
            }
            val session = WorkoutSession(
                id = sessId,
                planId = "plan_1",
                planNameSnapshot = "Full Body",
                startedAtEpochMs = startMs,
                endedAtEpochMs = endMs,
                activeDurationSeconds = 3600L,
                timezoneId = "UTC",
                utcOffsetSeconds = 0,
                note = "Session #$i note",
                savedAtEpochMs = endMs + 1000L,
                schemaVersion = 1,
                exercises = listOf(
                    WorkoutSessionExercise(
                        id = seBenchId,
                        sessionId = sessId,
                        exerciseId = "ex_bench",
                        exerciseNameSnapshot = "Bench Press",
                        exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                        position = 0,
                        status = SessionExerciseStatus.COMPLETED,
                        sets = benchSets,
                    ),
                    WorkoutSessionExercise(
                        id = seSquatId,
                        sessionId = sessId,
                        exerciseId = "ex_squat",
                        exerciseNameSnapshot = "Back Squat",
                        exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                        position = 1,
                        status = SessionExerciseStatus.COMPLETED,
                        sets = squatSets,
                    ),
                ),
            )
            sessions += session

            backupSessions += BackupWorkoutSessionDto(
                id = sessId,
                planId = "plan_1",
                planNameSnapshot = "Full Body",
                startedAtEpochMs = startMs,
                endedAtEpochMs = endMs,
                activeDurationSeconds = 3600L,
                timezoneId = "UTC",
                utcOffsetSeconds = 0,
                note = session.note,
                savedAtEpochMs = session.savedAtEpochMs,
                schemaVersion = 1,
            )
            session.exercises.forEach { se ->
                backupSessionExercises += BackupWorkoutSessionExerciseDto(
                    id = se.id,
                    sessionId = sessId,
                    exerciseId = se.exerciseId,
                    exerciseNameSnapshot = se.exerciseNameSnapshot,
                    exerciseTypeSnapshot = se.exerciseTypeSnapshot.name,
                    position = se.position,
                    status = se.status.name,
                )
                se.sets.forEach { st ->
                    backupSets += BackupWorkoutSetDto(
                        id = st.id,
                        sessionExerciseId = se.id,
                        position = st.position,
                        status = st.status.name,
                        weightMg = st.weightMg,
                        reps = st.reps,
                        createdAtEpochMs = st.createdAtEpochMs,
                        updatedAtEpochMs = st.updatedAtEpochMs,
                    )
                }
            }
        }

        val liveNames = mapOf("ex_bench" to "Bench Press", "ex_squat" to "Back Squat")
        val today = baseDate.plusDays(sessionCount.toLong())

        // 1. History search/filter/sort + Dashboard + Analytics + PR Sweep on 1,000 sessions / 10,000 sets
        val analyticsStartNs = System.nanoTime()
        val filtered = HistoryFilterEngine.filterAndSort(
            sessions = sessions,
            criteria = HistoryFilterCriteria(searchQuery = "Bench", sortOrder = HistorySortOrder.TOTAL_VOLUME),
            liveExerciseNamesById = liveNames,
        )
        assertEquals(sessionCount, filtered.size)

        val dash = DashboardAggregator.buildSummary(
            allSessions = sessions,
            period = DashboardPeriod.ALL_TIME,
            today = today,
        )
        assertEquals(sessionCount, dash.workoutCount)
        assertEquals(sessionCount * setsPerSession, dash.totalSets)

        val overall = AnalyticsEngine.computeOverall(
            allSessions = sessions,
            filter = AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME),
            today = today,
        )
        assertEquals(sessionCount, overall.totalSessions)

        val progress = AnalyticsEngine.computeExerciseProgress(
            allSessions = sessions,
            exerciseKey = "ex_id:ex_bench",
            exerciseDisplayName = "Bench Press",
            metric = ExerciseProgressMetric.WEIGHT,
            filter = AnalyticsDateFilter(AnalyticsDateRangePreset.ALL_TIME),
            today = today,
        )
        assertEquals(sessionCount, progress.points.size)

        val prRebuild = PersonalRecordCalculator.rebuildAll(
            sessions,
            object : IdGenerator {
                private var n = 0
                override fun nextId() = "pr_${++n}"
            },
        )
        assertTrue(prRebuild.projectionsByExercise.containsKey("ex_bench"))
        val analyticsMs = (System.nanoTime() - analyticsStartNs) / 1_000_000L
        assertTrue("Analytics + History + PR on 1,000 sessions took ${analyticsMs}ms (limit 5000ms)", analyticsMs < 5_000L)

        // 2. .gymbackup archive write + verify + read round-trip on 1,000 sessions / 10,000 sets
        val payload = BackupPayloadDto(
            manifest = BackupManifestDto(
                format = BackupFormatSpec.FORMAT_IDENTIFIER,
                backupFormatVersion = BackupFormatSpec.BACKUP_FORMAT_VERSION,
                roomSchemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
                appVersionName = "0.1.0",
                appVersionCode = 1,
                createdAtEpochMs = System.currentTimeMillis(),
                createdAtIso = "2026-11-25T00:00:00Z",
                backupType = "QA_SCALE",
                counts = BackupCountsDto(
                    categories = 1,
                    exercises = 2,
                    exerciseCategories = 0,
                    workoutPlans = 1,
                    planExercises = 0,
                    workoutSessions = backupSessions.size,
                    sessionExercises = backupSessionExercises.size,
                    workoutSets = backupSets.size,
                    personalRecords = 0,
                ),
            ),
            categories = listOf(BackupCategoryDto("c1", "Strength", "strength", 0, 1L, 1L)),
            exercises = listOf(
                BackupExerciseDto("ex_bench", "Bench Press", "bench press", null, "WEIGHTED", "ACTIVE", 1L, 1L),
                BackupExerciseDto("ex_squat", "Back Squat", "back squat", null, "WEIGHTED", "ACTIVE", 1L, 1L),
            ),
            exerciseCategories = emptyList(),
            workoutPlans = listOf(BackupWorkoutPlanDto("plan_1", "Full Body", "ACTIVE", 1L, 1L)),
            planExercises = emptyList(),
            workoutSessions = backupSessions,
            sessionExercises = backupSessionExercises,
            workoutSets = backupSets,
            personalRecords = emptyList(),
        )
        val backupFile = File(tempDir, "scale_1000.gymbackup")
        val backupStartNs = System.nanoTime()
        BackupArchiveCodec.writeVerifiedArchiveAtomically(payload, backupFile)
        val readBack = BackupArchiveCodec.readAndValidate(backupFile)
        val backupMs = (System.nanoTime() - backupStartNs) / 1_000_000L
        assertTrue(readBack is BackupArchiveReadResult.Valid)
        assertEquals(10_000, (readBack as BackupArchiveReadResult.Valid).entities.workoutSets.size)
        assertTrue("Backup write+verify+read on 10,000 sets took ${backupMs}ms (limit 10000ms)", backupMs < 10_000L)

        // 3. Streaming CSV ZIP & XLSX export on 1,000 sessions / 10,000 sets
        val rawSource = RawExportSource(
            categories = listOf(CategoryEntity("c1", "Strength", "strength", 0, 1L, 1L)),
            exercises = listOf(
                ExerciseEntity("ex_bench", "Bench Press", "bench press", null, ExerciseType.WEIGHTED, EntityLifecycle.ACTIVE, 1L, 1L),
                ExerciseEntity("ex_squat", "Back Squat", "back squat", null, ExerciseType.WEIGHTED, EntityLifecycle.ACTIVE, 1L, 1L),
            ),
            exerciseCategories = emptyList(),
            plans = listOf(WorkoutPlanEntity("plan_1", "Full Body", EntityLifecycle.ACTIVE, 1L, 1L, null)),
            planExercises = emptyList(),
            sessions = sessions,
            personalRecords = emptyList(),
        )
        val workbook = ExportDatasetBuilder.build(rawSource, ExportSelection.Full, WeightUnit.KG)
        assertEquals(1_000, workbook.sheets[0].rows.size)
        assertEquals(10_000, workbook.sheets[4].rows.size)

        val csvOut = ByteArrayOutputStream()
        CsvZipExportWriter.write(workbook, csvOut)
        assertTrue(csvOut.size() > 10_000)

        val xlsxStartNs = System.nanoTime()
        val xlsxOut = ByteArrayOutputStream()
        XlsxExportWriter.write(workbook, xlsxOut)
        val xlsxMs = (System.nanoTime() - xlsxStartNs) / 1_000_000L
        assertTrue(xlsxOut.size() > 50_000)
        assertTrue("Streaming XLSX write on 10,000 sets took ${xlsxMs}ms (limit 10000ms)", xlsxMs < 10_000L)
    }

    @Test
    fun lowStorageSimulation_failingOutputStreamDuringExportPropagatesCleanly() {
        val rawSource = RawExportSource(
            categories = emptyList(),
            exercises = emptyList(),
            exerciseCategories = emptyList(),
            plans = emptyList(),
            planExercises = emptyList(),
            sessions = emptyList(),
            personalRecords = emptyList(),
        )
        val workbook = ExportDatasetBuilder.build(rawSource, ExportSelection.Full, WeightUnit.KG)

        val failingStream = object : OutputStream() {
            private var written = 0
            override fun write(b: Int) {
                written++
                if (written > 128) throw IOException("ENOSPC: No space left on device")
            }
        }
        var caught: IOException? = null
        try {
            XlsxExportWriter.write(workbook, failingStream)
        } catch (e: IOException) {
            caught = e
        }
        assertTrue("Expected simulated ENOSPC IOException", caught?.message?.contains("ENOSPC") == true)
    }
}
