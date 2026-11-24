package com.cycoel.gymtracker.data.export

import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class ExportDatasetAndWritersTest {

    @Test
    fun fullExport_builds6Sheets_includesArchivedAndReferencedTombstones_excludesUnreferencedDeleted() {
        val workbook = ExportDatasetBuilder.build(
            source = sampleSource(),
            selection = ExportSelection.Full,
            weightUnit = WeightUnit.KG,
        )

        assertEquals(
            listOf(
                "Workout History",
                "Workout Plans",
                "Exercises",
                "Categories",
                "Set Details",
                "Personal Records",
            ),
            workbook.sheets.map { it.sheetName },
        )

        val history = workbook.sheets[0]
        val plans = workbook.sheets[1]
        val exercises = workbook.sheets[2]
        val categories = workbook.sheets[3]
        val setDetails = workbook.sheets[4]
        val prs = workbook.sheets[5]

        assertEquals(2, history.rows.size)
        // plan_1 (active) + plan_2 (archived); plan_del_unref excluded
        assertEquals(2, plans.rows.size)
        // ex_bench (active) + ex_squat (archived) + ex_del_ref (referenced by session 2); ex_del_unref excluded
        assertEquals(3, exercises.rows.size)
        assertEquals(2, categories.rows.size)
        assertEquals(3, setDetails.rows.size)
        assertEquals(2, prs.rows.size)
    }

    @Test
    fun selectiveExport_supportsSingleFilter_dateRange_plan_andExercise_withMinimalRelations() {
        val source = sampleSource()

        // 1. Date range filter (only session 1 on 2026-03-01)
        val byDate = ExportDatasetBuilder.build(
            source = source,
            selection = ExportSelection.ByDateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 5)),
            weightUnit = WeightUnit.KG,
        )
        assertEquals(1, byDate.sheets[0].rows.size) // sess_1 only
        assertEquals(1, byDate.sheets[1].rows.size) // plan_1 only
        assertEquals(1, byDate.sheets[2].rows.size) // ex_bench only
        assertEquals(1, byDate.sheets[3].rows.size) // cat_push only
        assertEquals(1, byDate.sheets[4].rows.size) // set_1 only
        assertEquals(1, byDate.sheets[5].rows.size) // pr_1 only

        // 2. Plan filter (plan_2 -> sess_2)
        val byPlan = ExportDatasetBuilder.build(
            source = source,
            selection = ExportSelection.ByPlan("plan_id:plan_2"),
            weightUnit = WeightUnit.KG,
        )
        assertEquals(1, byPlan.sheets[0].rows.size)
        assertEquals("sess_2", (byPlan.sheets[0].rows[0][0] as ExportCell.Text).value)
        assertEquals(1, byPlan.sheets[1].rows.size)

        // 3. Exercise filter (ex_squat -> sess_2, only squat sets)
        val byEx = ExportDatasetBuilder.build(
            source = source,
            selection = ExportSelection.ByExercise("ex_id:ex_squat"),
            weightUnit = WeightUnit.KG,
        )
        assertEquals(1, byEx.sheets[0].rows.size)
        assertEquals(1, byEx.sheets[4].rows.size) // only squat set, not ex_del_ref set in sess_2
        assertEquals("ex_squat", (byEx.sheets[4].rows[0][3] as ExportCell.Text).value)
    }

    @Test
    fun csvZipWriter_produces6ValidRfc4180Files_withEscapingIsoDatesAndLbConversion() {
        val workbook = ExportDatasetBuilder.build(
            source = sampleSource(),
            selection = ExportSelection.Full,
            weightUnit = WeightUnit.LB,
        )

        val baos = ByteArrayOutputStream()
        CsvZipExportWriter.write(workbook, baos)
        val entries = readZipEntries(baos.toByteArray())

        assertEquals(
            setOf(
                "workout_history.csv",
                "workout_plans.csv",
                "exercises.csv",
                "categories.csv",
                "set_details.csv",
                "personal_records.csv",
            ),
            entries.keys,
        )

        val historyCsv = entries.getValue("workout_history.csv").toString(Charsets.UTF_8)
        // Verify RFC 4180 escaping of comma, double-quote, and newline inside session note
        assertTrue(historyCsv.contains("\"Felt \"\"strong\"\", PR day!\nNext: +2.5\""))
        // Verify ISO 8601 date and lb unit label
        assertTrue(historyCsv.contains("2026-03-01T10:00:00Z"))
        assertTrue(historyCsv.contains(",lb,"))

        val setsCsv = entries.getValue("set_details.csv").toString(Charsets.UTF_8)
        // 100 kg -> 220.46 lb
        assertTrue("Expected 220.46 lb in set_details.csv:\n$setsCsv", setsCsv.contains("220.46,lb"))
    }

    @Test
    fun xlsxWriter_producesValidOoxmlWith6Sheets_validXml_escaping_numericTypes_andUnitConversion() {
        val workbook = ExportDatasetBuilder.build(
            source = sampleSource(),
            selection = ExportSelection.Full,
            weightUnit = WeightUnit.LB,
        )

        val baos = ByteArrayOutputStream()
        XlsxExportWriter.write(workbook, baos)
        val entries = readZipEntries(baos.toByteArray())

        val requiredOoxmlParts = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels",
            "xl/styles.xml",
            "xl/worksheets/sheet1.xml",
            "xl/worksheets/sheet2.xml",
            "xl/worksheets/sheet3.xml",
            "xl/worksheets/sheet4.xml",
            "xl/worksheets/sheet5.xml",
            "xl/worksheets/sheet6.xml",
        )
        requiredOoxmlParts.forEach { part ->
            assertTrue("Missing OOXML part $part", part in entries)
        }

        // Parse EVERY XML part using JDK DOM parser to prove 100% well-formed XML
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val docs = entries.mapValues { (path, bytes) ->
            try {
                factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
            } catch (e: Exception) {
                throw AssertionError("Malformed XML in $path: ${e.message}", e)
            }
        }

        // Verify exact 6 sheet names in xl/workbook.xml
        val wbDoc = docs.getValue("xl/workbook.xml")
        val sheetNodes = wbDoc.getElementsByTagName("sheet")
        assertEquals(6, sheetNodes.length)
        val sheetNames = (0 until sheetNodes.length).map {
            (sheetNodes.item(it) as Element).getAttribute("name")
        }
        assertEquals(
            listOf(
                "Workout History",
                "Workout Plans",
                "Exercises",
                "Categories",
                "Set Details",
                "Personal Records",
            ),
            sheetNames,
        )

        // Verify XML special chars (&, <, >) escaped and parsed back intact in Exercises sheet (sheet3)
        val exSheetXml = entries.getValue("xl/worksheets/sheet3.xml").toString(Charsets.UTF_8)
        assertTrue("Expected escaped &amp; in XML", exSheetXml.contains("Bench &amp; Press &lt;Flat&gt;"))
        val exDoc = docs.getValue("xl/worksheets/sheet3.xml")
        val textElements = exDoc.getElementsByTagName("t")
        val parsedTexts = (0 until textElements.length).map { textElements.item(it).textContent }
        assertTrue(parsedTexts.contains("Bench & Press <Flat>"))

        // Verify true numeric <v> cells (without t="inlineStr") and LB conversion (220.46) in Set Details (sheet5)
        val setDoc = docs.getValue("xl/worksheets/sheet5.xml")
        val cells = setDoc.getElementsByTagName("c")
        var foundNumericWeightLb = false
        var foundNumericReps = false
        for (i in 0 until cells.length) {
            val c = cells.item(i) as Element
            val tAttr = c.getAttribute("t")
            val vNodes = c.getElementsByTagName("v")
            if (tAttr.isEmpty() && vNodes.length == 1) {
                val value = vNodes.item(0).textContent
                if (value == "220.46") foundNumericWeightLb = true
                if (value == "5") foundNumericReps = true
            }
        }
        assertTrue("Expected true numeric <v>220.46</v> cell in Set Details", foundNumericWeightLb)
        assertTrue("Expected true numeric <v>5</v> reps cell in Set Details", foundNumericReps)

        // Verify header row cells use bold style s="1"
        val firstHeaderCell = cells.item(0) as Element
        assertNotNull(firstHeaderCell)
        assertEquals("1", firstHeaderCell.getAttribute("s"))
        assertFalse(exSheetXml.contains("\u0000"))
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun readZipEntries(zipBytes: ByteArray): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = ByteArrayOutputStream()
                zis.copyTo(out)
                result[entry.name] = out.toByteArray()
                zis.closeEntry()
            }
        }
        return result
    }

    private fun sampleSource(): RawExportSource {
        val t1 = LocalDate.of(2026, 3, 1).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val t2 = LocalDate.of(2026, 3, 20).atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val categories = listOf(
            CategoryEntity("cat_push", "Push", "push", 0, t1, t1),
            CategoryEntity("cat_legs", "Legs", "legs", 1, t1, t1),
        )
        val exercises = listOf(
            ExerciseEntity(
                id = "ex_bench",
                name = "Bench & Press <Flat>",
                normalizedName = "bench & press <flat>",
                reservedNormalizedName = null,
                type = ExerciseType.WEIGHTED,
                lifecycle = EntityLifecycle.ACTIVE,
                createdAtEpochMs = t1,
                updatedAtEpochMs = t1,
            ),
            ExerciseEntity(
                id = "ex_squat",
                name = "Back Squat",
                normalizedName = "back squat",
                reservedNormalizedName = null,
                type = ExerciseType.WEIGHTED,
                lifecycle = EntityLifecycle.ARCHIVED,
                createdAtEpochMs = t1,
                updatedAtEpochMs = t1,
            ),
            ExerciseEntity(
                id = "ex_del_ref",
                name = "Deleted Referenced Curl",
                normalizedName = "deleted referenced curl",
                reservedNormalizedName = "deleted referenced curl",
                type = ExerciseType.WEIGHTED,
                lifecycle = EntityLifecycle.DELETED,
                createdAtEpochMs = t1,
                updatedAtEpochMs = t2,
                deletedAtEpochMs = t2,
            ),
            ExerciseEntity(
                id = "ex_del_unref",
                name = "Deleted Unreferenced",
                normalizedName = "deleted unreferenced",
                reservedNormalizedName = "deleted unreferenced",
                type = ExerciseType.WEIGHTED,
                lifecycle = EntityLifecycle.DELETED,
                createdAtEpochMs = t1,
                updatedAtEpochMs = t2,
                deletedAtEpochMs = t2,
            ),
        )
        val exCats = listOf(
            ExerciseCategoryCrossRef("ex_bench", "cat_push"),
            ExerciseCategoryCrossRef("ex_squat", "cat_legs"),
        )
        val plans = listOf(
            WorkoutPlanEntity("plan_1", "Push Day", EntityLifecycle.ACTIVE, t1, t1, null),
            WorkoutPlanEntity("plan_2", "Leg Day", EntityLifecycle.ARCHIVED, t1, t2, null),
            WorkoutPlanEntity("plan_del_unref", "Unused Deleted Plan", EntityLifecycle.DELETED, t1, t2, t2),
        )
        val planItems = listOf(
            WorkoutPlanExerciseEntity("pe_1", "plan_1", "ex_bench", 0, t1),
            WorkoutPlanExerciseEntity("pe_2", "plan_2", "ex_squat", 0, t1),
        )
        val sess1 = WorkoutSession(
            id = "sess_1",
            planId = "plan_1",
            planNameSnapshot = "Push Day",
            startedAtEpochMs = t1,
            endedAtEpochMs = t1 + 3_600_000L,
            activeDurationSeconds = 3600L,
            timezoneId = "UTC",
            utcOffsetSeconds = 0,
            note = "Felt \"strong\", PR day!\nNext: +2.5",
            savedAtEpochMs = t1 + 3_605_000L,
            schemaVersion = 1,
            exercises = listOf(
                WorkoutSessionExercise(
                    id = "se_1",
                    sessionId = "sess_1",
                    exerciseId = "ex_bench",
                    exerciseNameSnapshot = "Old Bench Name",
                    exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                    position = 0,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "set_1",
                            sessionExerciseId = "se_1",
                            position = 0,
                            status = WorkoutSetStatus.COMPLETED,
                            weightMg = WeightConverter.kgToMg(100.0),
                            reps = 5,
                            createdAtEpochMs = t1,
                            updatedAtEpochMs = t1,
                        ),
                    ),
                ),
            ),
        )
        val sess2 = WorkoutSession(
            id = "sess_2",
            planId = "plan_2",
            planNameSnapshot = "Leg Day",
            startedAtEpochMs = t2,
            endedAtEpochMs = t2 + 2_400_000L,
            activeDurationSeconds = 2400L,
            timezoneId = "UTC",
            utcOffsetSeconds = 0,
            note = "",
            savedAtEpochMs = t2 + 2_405_000L,
            schemaVersion = 1,
            exercises = listOf(
                WorkoutSessionExercise(
                    id = "se_2",
                    sessionId = "sess_2",
                    exerciseId = "ex_squat",
                    exerciseNameSnapshot = "Back Squat",
                    exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                    position = 0,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "set_2",
                            sessionExerciseId = "se_2",
                            position = 0,
                            status = WorkoutSetStatus.COMPLETED,
                            weightMg = WeightConverter.kgToMg(120.0),
                            reps = 5,
                            createdAtEpochMs = t2,
                            updatedAtEpochMs = t2,
                        ),
                    ),
                ),
                WorkoutSessionExercise(
                    id = "se_3",
                    sessionId = "sess_2",
                    exerciseId = "ex_del_ref",
                    exerciseNameSnapshot = "Deleted Referenced Curl",
                    exerciseTypeSnapshot = ExerciseType.WEIGHTED,
                    position = 1,
                    status = SessionExerciseStatus.COMPLETED,
                    sets = listOf(
                        WorkoutSet(
                            id = "set_3",
                            sessionExerciseId = "se_3",
                            position = 0,
                            status = WorkoutSetStatus.COMPLETED,
                            weightMg = WeightConverter.kgToMg(20.0),
                            reps = 10,
                            createdAtEpochMs = t2,
                            updatedAtEpochMs = t2,
                        ),
                    ),
                ),
            ),
        )
        val prs = listOf(
            PersonalRecordProjectionEntity(
                id = "pr_1",
                exerciseId = "ex_bench",
                recordType = PersonalRecordType.MAX_WEIGHT,
                valueCanonical = WeightConverter.kgToMg(100.0),
                sourceSessionId = "sess_1",
                sourceSessionExerciseId = "se_1",
                sourceSetId = "set_1",
                achievedAtEpochMs = t1,
            ),
            PersonalRecordProjectionEntity(
                id = "pr_2",
                exerciseId = "ex_squat",
                recordType = PersonalRecordType.MAX_WEIGHT,
                valueCanonical = WeightConverter.kgToMg(120.0),
                sourceSessionId = "sess_2",
                sourceSessionExerciseId = "se_2",
                sourceSetId = "set_2",
                achievedAtEpochMs = t2,
            ),
        )
        return RawExportSource(
            categories = categories,
            exercises = exercises,
            exerciseCategories = exCats,
            plans = plans,
            planExercises = planItems,
            sessions = listOf(sess1, sess2),
            personalRecords = prs,
        )
    }
}
