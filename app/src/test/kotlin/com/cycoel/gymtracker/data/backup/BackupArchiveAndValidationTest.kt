package com.cycoel.gymtracker.data.backup

import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BackupArchiveAndValidationTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("gym_backup_codec_test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun roundTrip_preservesAll9Tables_includingArchivedAndDeletedTombstones_andLongUnicodeNotes() {
        val longUnicodeNote = ("Latihan kuat 💪 — café, naïve, 日本語! ".repeat(35)).take(1000)
        val payload = samplePayload(sessionNote = longUnicodeNote)
        val archiveFile = File(tempDir, "full_roundtrip.gymbackup")

        BackupArchiveCodec.writeVerifiedArchiveAtomically(payload, archiveFile)

        assertTrue(archiveFile.exists())
        assertFalse(File(tempDir, "full_roundtrip.gymbackup.tmp").exists())

        // Verify all 11 required entries exist in the ZIP
        ZipFile(archiveFile).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertEquals(BackupFormatSpec.ALL_REQUIRED_ENTRIES, names)
        }

        val result = BackupArchiveCodec.readAndValidate(archiveFile)
        assertTrue("Expected Valid but got: $result", result is BackupArchiveReadResult.Valid)
        val validated = (result as BackupArchiveReadResult.Valid).entities

        assertEquals(2, validated.categories.size)
        assertEquals(3, validated.exercises.size)
        // Verify ACTIVE, ARCHIVED, and DELETED tombstone with reservedNormalizedName preserved
        assertEquals(EntityLifecycle.ACTIVE, validated.exercises.first { it.id == "ex_active" }.lifecycle)
        assertEquals(EntityLifecycle.ARCHIVED, validated.exercises.first { it.id == "ex_archived" }.lifecycle)
        val deletedEx = validated.exercises.first { it.id == "ex_deleted" }
        assertEquals(EntityLifecycle.DELETED, deletedEx.lifecycle)
        assertEquals("old deadlift", deletedEx.reservedNormalizedName)
        assertEquals(1_700_000_500_000L, deletedEx.deletedAtEpochMs)

        assertEquals(2, validated.workoutPlans.size)
        assertEquals(EntityLifecycle.DELETED, validated.workoutPlans.first { it.id == "plan_deleted" }.lifecycle)
        assertEquals(1, validated.planExercises.size)
        assertEquals(1, validated.workoutSessions.size)
        assertEquals(longUnicodeNote, validated.workoutSessions.first().note)
        assertEquals(2, validated.sessionExercises.size)
        assertEquals(2, validated.workoutSets.size)
        assertEquals(1, validated.personalRecords.size)
    }

    @Test
    fun readAndValidate_rejectsCorruptedZipBytesAndEmptyFile() {
        val corruptFile = File(tempDir, "corrupt.gymbackup").apply {
            writeBytes("not a zip archive at all!".toByteArray())
        }
        val corruptResult = BackupArchiveCodec.readAndValidate(corruptFile)
        assertTrue(corruptResult is BackupArchiveReadResult.Invalid)

        val emptyFile = File(tempDir, "empty.gymbackup").apply { writeBytes(ByteArray(0)) }
        val emptyResult = BackupArchiveCodec.readAndValidate(emptyFile)
        assertTrue(emptyResult is BackupArchiveReadResult.Invalid)
    }

    @Test
    fun readAndValidate_rejectsTamperedChecksum() {
        val validFile = File(tempDir, "valid.gymbackup")
        BackupArchiveCodec.writeVerifiedArchiveAtomically(samplePayload(), validFile)

        val tamperedFile = File(tempDir, "tampered.gymbackup")
        rewriteZipModifying(validFile, tamperedFile) { name, bytes ->
            if (name == BackupFormatSpec.ENTRY_CATEGORIES) {
                bytes.toString(Charsets.UTF_8).replace("Push", "Hacked").toByteArray(Charsets.UTF_8)
            } else {
                bytes
            }
        }

        val result = BackupArchiveCodec.readAndValidate(tamperedFile)
        assertTrue(result is BackupArchiveReadResult.Invalid)
        assertTrue((result as BackupArchiveReadResult.Invalid).reason.contains("Checksum", ignoreCase = true))
    }

    @Test
    fun readAndValidate_rejectsMissingRequiredEntry() {
        val validFile = File(tempDir, "valid.gymbackup")
        BackupArchiveCodec.writeVerifiedArchiveAtomically(samplePayload(), validFile)

        val missingEntryFile = File(tempDir, "missing_sets.gymbackup")
        rewriteZipFiltering(validFile, missingEntryFile) { name ->
            name != BackupFormatSpec.ENTRY_WORKOUT_SETS
        }

        val result = BackupArchiveCodec.readAndValidate(missingEntryFile)
        assertTrue(result is BackupArchiveReadResult.Invalid)
        assertTrue((result as BackupArchiveReadResult.Invalid).reason.contains("incomplete", ignoreCase = true))
    }

    @Test
    fun readAndValidate_rejectsZipSlipTraversalEntry() {
        val validFile = File(tempDir, "valid.gymbackup")
        BackupArchiveCodec.writeVerifiedArchiveAtomically(samplePayload(), validFile)

        val slipFile = File(tempDir, "zip_slip.gymbackup")
        ZipFile(validFile).use { src ->
            ZipOutputStream(FileOutputStream(slipFile)).use { dst ->
                src.entries().asSequence().forEach { entry ->
                    dst.putNextEntry(ZipEntry(entry.name))
                    src.getInputStream(entry).use { it.copyTo(dst) }
                    dst.closeEntry()
                }
                dst.putNextEntry(ZipEntry("../evil.txt"))
                dst.write("pwned".toByteArray())
                dst.closeEntry()
            }
        }

        val result = BackupArchiveCodec.readAndValidate(slipFile)
        assertTrue(result is BackupArchiveReadResult.Invalid)
        assertTrue((result as BackupArchiveReadResult.Invalid).reason.contains("unsafe", ignoreCase = true))
    }

    @Test
    fun readAndValidate_rejectsZipBombExceedingDecompressionBudget() {
        val bombFile = File(tempDir, "zip_bomb.gymbackup")
        ZipOutputStream(FileOutputStream(bombFile)).use { zos ->
            zos.putNextEntry(ZipEntry(BackupFormatSpec.ENTRY_MANIFEST))
            // Write 256 KB of zeroes (compresses to ~400 bytes)
            zos.write(ByteArray(256 * 1024))
            zos.closeEntry()
        }

        // Enforce a tight 64 KB uncompressed cap to prove bounded decompression aborts safely
        val result = BackupArchiveCodec.readAndValidate(
            archiveFile = bombFile,
            maxTotalUncompressedBytes = 64 * 1024L,
        )
        assertTrue(result is BackupArchiveReadResult.Invalid)
        assertTrue((result as BackupArchiveReadResult.Invalid).reason.contains("decompression", ignoreCase = true))
    }

    @Test
    fun readAndValidate_rejectsNewerBackupFormatVersion_andNewerRoomSchemaVersion() {
        val futureFormatPayload = samplePayload().let { p ->
            p.copy(manifest = p.manifest.copy(backupFormatVersion = BackupFormatSpec.BACKUP_FORMAT_VERSION + 1))
        }
        val futureFormatFile = File(tempDir, "future_format.gymbackup")
        BackupArchiveCodec.writeArchiveToFile(futureFormatPayload, futureFormatFile)
        val res1 = BackupArchiveCodec.readAndValidate(futureFormatFile)
        assertTrue(res1 is BackupArchiveReadResult.Invalid)
        assertTrue((res1 as BackupArchiveReadResult.Invalid).reason.contains("newer", ignoreCase = true))

        val futureSchemaPayload = samplePayload().let { p ->
            p.copy(manifest = p.manifest.copy(roomSchemaVersion = GymTrackerDatabase.SCHEMA_VERSION + 5))
        }
        val futureSchemaFile = File(tempDir, "future_schema.gymbackup")
        BackupArchiveCodec.writeArchiveToFile(futureSchemaPayload, futureSchemaFile)
        val res2 = BackupArchiveCodec.readAndValidate(futureSchemaFile)
        assertTrue(res2 is BackupArchiveReadResult.Invalid)
        assertTrue((res2 as BackupArchiveReadResult.Invalid).reason.contains("schema version", ignoreCase = true))
    }

    @Test
    fun validator_rejectsCountMismatch_invalidEnum_andBrokenForeignKey() {
        val badCount = samplePayload().let { p ->
            p.copy(manifest = p.manifest.copy(counts = p.manifest.counts.copy(categories = 99)))
        }
        assertTrue(BackupValidator.validate(badCount) is BackupValidationResult.Invalid)

        val badEnum = samplePayload().let { p ->
            p.copy(exercises = p.exercises.mapIndexed { idx, ex -> if (idx == 0) ex.copy(type = "UNKNOWN") else ex })
        }
        assertTrue(BackupValidator.validate(badEnum) is BackupValidationResult.Invalid)

        val brokenFk = samplePayload().let { p ->
            p.copy(
                planExercises = p.planExercises.map { it.copy(exerciseId = "non_existent_ex") },
            )
        }
        assertTrue(BackupValidator.validate(brokenFk) is BackupValidationResult.Invalid)
    }

    @Test
    fun simulatedInterruptedWrite_leavesValidBackupIntact_andOrphanTmpIsCleanedUp() {
        val autoDir = File(tempDir, "auto").apply { mkdirs() }
        val safetyDir = File(tempDir, "safety").apply { mkdirs() }
        val stagingDir = File(tempDir, "staging").apply { mkdirs() }

        val validExisting = File(autoDir, "auto_2026-01-01_100000_a1.gymbackup")
        BackupArchiveCodec.writeVerifiedArchiveAtomically(samplePayload(), validExisting)

        // Simulate OS process kill mid-write leaving truncated .tmp files behind
        val orphanAutoTmp = File(autoDir, "auto_2026-01-02_100000_b2.gymbackup.tmp").apply {
            writeBytes("partial_truncated_bytes".toByteArray())
        }
        val orphanSafetyTmp = File(safetyDir, "safety_123.gymbackup.tmp").apply {
            writeBytes("partial".toByteArray())
        }
        val orphanStagingTmp = File(stagingDir, "manual_123.gymbackup.tmp").apply {
            writeBytes("partial".toByteArray())
        }

        // Emulate startup cleanup logic from AutomaticBackupManager.cleanupOrphanTempFiles()
        listOf(autoDir, safetyDir, stagingDir).forEach { dir ->
            dir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }
        }

        assertFalse(orphanAutoTmp.exists())
        assertFalse(orphanSafetyTmp.exists())
        assertFalse(orphanStagingTmp.exists())
        assertTrue(validExisting.exists())
        assertTrue(BackupArchiveCodec.readAndValidate(validExisting) is BackupArchiveReadResult.Valid)
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun rewriteZipModifying(
        source: File,
        dest: File,
        transform: (String, ByteArray) -> ByteArray,
    ) {
        ZipFile(source).use { src ->
            ZipOutputStream(FileOutputStream(dest)).use { dst ->
                src.entries().asSequence().forEach { entry ->
                    val raw = src.getInputStream(entry).use { input ->
                        val out = ByteArrayOutputStream()
                        input.copyTo(out)
                        out.toByteArray()
                    }
                    dst.putNextEntry(ZipEntry(entry.name))
                    dst.write(transform(entry.name, raw))
                    dst.closeEntry()
                }
            }
        }
    }

    private fun rewriteZipFiltering(
        source: File,
        dest: File,
        keep: (String) -> Boolean,
    ) {
        ZipFile(source).use { src ->
            ZipOutputStream(FileOutputStream(dest)).use { dst ->
                src.entries().asSequence().filter { keep(it.name) }.forEach { entry ->
                    dst.putNextEntry(ZipEntry(entry.name))
                    src.getInputStream(entry).use { it.copyTo(dst) }
                    dst.closeEntry()
                }
            }
        }
    }

    private fun samplePayload(sessionNote: String = "Solid session"): BackupPayloadDto {
        val categories = listOf(
            BackupCategoryDto("cat_1", "Push", "push", 0, 1_700_000_000_000L, 1_700_000_000_000L),
            BackupCategoryDto("cat_2", "Legs", "legs", 1, 1_700_000_000_000L, 1_700_000_000_000L),
        )
        val exercises = listOf(
            BackupExerciseDto(
                id = "ex_active",
                name = "Bench Press",
                normalizedName = "bench press",
                reservedNormalizedName = null,
                type = ExerciseType.WEIGHTED.name,
                lifecycle = EntityLifecycle.ACTIVE.name,
                createdAtEpochMs = 1_700_000_000_000L,
                updatedAtEpochMs = 1_700_000_000_000L,
            ),
            BackupExerciseDto(
                id = "ex_archived",
                name = "Push-up",
                normalizedName = "push-up",
                reservedNormalizedName = null,
                type = ExerciseType.BODYWEIGHT.name,
                lifecycle = EntityLifecycle.ARCHIVED.name,
                createdAtEpochMs = 1_700_000_000_000L,
                updatedAtEpochMs = 1_700_000_000_000L,
            ),
            BackupExerciseDto(
                id = "ex_deleted",
                name = "Old Deadlift",
                normalizedName = "old deadlift",
                reservedNormalizedName = "old deadlift",
                type = ExerciseType.WEIGHTED.name,
                lifecycle = EntityLifecycle.DELETED.name,
                createdAtEpochMs = 1_700_000_000_000L,
                updatedAtEpochMs = 1_700_000_500_000L,
                deletedAtEpochMs = 1_700_000_500_000L,
            ),
        )
        val exerciseCategories = listOf(
            BackupExerciseCategoryDto("ex_active", "cat_1"),
            BackupExerciseCategoryDto("ex_archived", "cat_1"),
        )
        val plans = listOf(
            BackupWorkoutPlanDto("plan_1", "Push Day", EntityLifecycle.ACTIVE.name, 1_700_000_000_000L, 1_700_000_000_000L),
            BackupWorkoutPlanDto(
                id = "plan_deleted",
                name = "Retired Plan",
                lifecycle = EntityLifecycle.DELETED.name,
                createdAtEpochMs = 1_700_000_000_000L,
                updatedAtEpochMs = 1_700_000_600_000L,
                deletedAtEpochMs = 1_700_000_600_000L,
            ),
        )
        val planExercises = listOf(
            BackupWorkoutPlanExerciseDto("pe_1", "plan_1", "ex_active", 0, 1_700_000_000_000L),
        )
        val sessions = listOf(
            BackupWorkoutSessionDto(
                id = "sess_1",
                planId = "plan_1",
                planNameSnapshot = "Push Day",
                startedAtEpochMs = 1_700_001_000_000L,
                endedAtEpochMs = 1_700_004_600_000L,
                activeDurationSeconds = 3600L,
                timezoneId = "Asia/Jakarta",
                utcOffsetSeconds = 25200,
                note = sessionNote,
                savedAtEpochMs = 1_700_004_605_000L,
                schemaVersion = 1,
            ),
        )
        val sessionExercises = listOf(
            BackupWorkoutSessionExerciseDto(
                id = "se_1",
                sessionId = "sess_1",
                exerciseId = "ex_active",
                exerciseNameSnapshot = "Bench Press",
                exerciseTypeSnapshot = ExerciseType.WEIGHTED.name,
                position = 0,
                status = SessionExerciseStatus.COMPLETED.name,
            ),
            BackupWorkoutSessionExerciseDto(
                id = "se_2",
                sessionId = "sess_1",
                exerciseId = "ex_archived",
                exerciseNameSnapshot = "Push-up",
                exerciseTypeSnapshot = ExerciseType.BODYWEIGHT.name,
                position = 1,
                status = SessionExerciseStatus.COMPLETED.name,
            ),
        )
        val sets = listOf(
            BackupWorkoutSetDto(
                id = "set_1",
                sessionExerciseId = "se_1",
                position = 0,
                status = WorkoutSetStatus.COMPLETED.name,
                weightMg = 80_000_000L,
                reps = 8,
                createdAtEpochMs = 1_700_001_100_000L,
                updatedAtEpochMs = 1_700_001_200_000L,
            ),
            BackupWorkoutSetDto(
                id = "set_2",
                sessionExerciseId = "se_2",
                position = 0,
                status = WorkoutSetStatus.COMPLETED.name,
                bodyweightMode = BodyweightMode.REPS_ONLY.name,
                reps = 20,
                createdAtEpochMs = 1_700_002_100_000L,
                updatedAtEpochMs = 1_700_002_200_000L,
            ),
        )
        val prs = listOf(
            BackupPersonalRecordDto(
                id = "pr_1",
                exerciseId = "ex_active",
                recordType = PersonalRecordType.MAX_WEIGHT.name,
                valueCanonical = 80_000_000L,
                sourceSessionId = "sess_1",
                sourceSessionExerciseId = "se_1",
                sourceSetId = "set_1",
                achievedAtEpochMs = 1_700_001_000_000L,
            ),
        )
        val manifest = BackupManifestDto(
            format = BackupFormatSpec.FORMAT_IDENTIFIER,
            backupFormatVersion = BackupFormatSpec.BACKUP_FORMAT_VERSION,
            roomSchemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
            appVersionName = "1.0.0",
            appVersionCode = 1,
            createdAtEpochMs = 1_700_005_000_000L,
            createdAtIso = "2023-11-15T06:00:00+07:00",
            backupType = "MANUAL",
            counts = BackupCountsDto(
                categories = categories.size,
                exercises = exercises.size,
                exerciseCategories = exerciseCategories.size,
                workoutPlans = plans.size,
                planExercises = planExercises.size,
                workoutSessions = sessions.size,
                sessionExercises = sessionExercises.size,
                workoutSets = sets.size,
                personalRecords = prs.size,
            ),
        )
        return BackupPayloadDto(
            manifest = manifest,
            categories = categories,
            exercises = exercises,
            exerciseCategories = exerciseCategories,
            workoutPlans = plans,
            planExercises = planExercises,
            workoutSessions = sessions,
            sessionExercises = sessionExercises,
            workoutSets = sets,
            personalRecords = prs,
        )
    }
}
