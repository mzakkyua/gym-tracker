package com.cycoel.gymtracker.data.export

import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

enum class ExportFormat {
    CSV_ZIP,
    XLSX,
}

/**
 * PRD §5.16: Full Export OR Selective Export with strictly ONE primary filter
 * (Date Range OR Workout Plan OR Exercise).
 */
sealed interface ExportSelection {
    data object Full : ExportSelection
    data class ByDateRange(val startDate: LocalDate, val endDate: LocalDate) : ExportSelection
    data class ByPlan(val planKey: String) : ExportSelection
    data class ByExercise(val exerciseKey: String) : ExportSelection
}

sealed interface ExportCell {
    data object Blank : ExportCell
    data class Text(val value: String) : ExportCell
    data class IntNum(val value: Long) : ExportCell
    data class DecimalNum(val value: Double) : ExportCell
}

data class ExportSheetData(
    val sheetName: String,
    val csvFileName: String,
    val headers: List<String>,
    val rows: List<List<ExportCell>>,
)

data class ExportWorkbookData(
    val sheets: List<ExportSheetData>,
) {
    val totalRowCount: Int get() = sheets.sumOf { it.rows.size }
}

data class RawExportSource(
    val categories: List<CategoryEntity>,
    val exercises: List<ExerciseEntity>,
    val exerciseCategories: List<ExerciseCategoryCrossRef>,
    val plans: List<WorkoutPlanEntity>,
    val planExercises: List<WorkoutPlanExerciseEntity>,
    val sessions: List<WorkoutSession>,
    val personalRecords: List<PersonalRecordProjectionEntity>,
)

/**
 * Pure domain/data export dataset builder (PRD §5.16; TA §10).
 *
 * Produces exactly 6 datasets:
 * 1. Workout History (`workout_history.csv`)
 * 2. Workout Plans (`workout_plans.csv`)
 * 3. Exercises (`exercises.csv`)
 * 4. Categories (`categories.csv`)
 * 5. Set Details (`set_details.csv`)
 * 6. Personal Records (`personal_records.csv`)
 */
object ExportDatasetBuilder {

    fun build(
        source: RawExportSource,
        selection: ExportSelection,
        weightUnit: WeightUnit,
    ): ExportWorkbookData {
        val unitLabel = SetInputValidator.unitLabel(weightUnit)
        val liveNamesById = source.exercises
            .filter { it.lifecycle != EntityLifecycle.DELETED }
            .associate { it.id to it.name }

        val categoriesById = source.categories.associateBy { it.id }
        val exercisesById = source.exercises.associateBy { it.id }
        val catIdsByExerciseId = source.exerciseCategories.groupBy({ it.exerciseId }, { it.categoryId })
        val planItemsByPlanId = source.planExercises.groupBy { it.planId }

        // 1. Filter sessions according to Full or single-filter Selective Export
        val filteredSessions: List<WorkoutSession> = when (selection) {
            ExportSelection.Full -> source.sessions
            is ExportSelection.ByDateRange -> {
                val (start, end) = if (selection.endDate.isBefore(selection.startDate)) {
                    selection.endDate to selection.startDate
                } else {
                    selection.startDate to selection.endDate
                }
                source.sessions.filter { session ->
                    val d = HistoryDateTimeValidator.resolveSessionLocalDate(session)
                    !d.isBefore(start) && !d.isAfter(end)
                }
            }
            is ExportSelection.ByPlan -> source.sessions.filter { session ->
                HistoryFilterEngine.planFilterKey(session) == selection.planKey
            }
            is ExportSelection.ByExercise -> source.sessions.filter { session ->
                session.exercises.any { HistoryFilterEngine.exerciseFilterKey(it) == selection.exerciseKey }
            }
        }.sortedByDescending { it.startedAtEpochMs }

        val includedSessionIds = filteredSessions.map { it.id }.toSet()

        // Determine referenced plan IDs & exercise IDs from included sessions
        val sessionPlanIds = filteredSessions.mapNotNull { it.planId }.toSet()
        val sessionExerciseMasterIds = filteredSessions.flatMap { s ->
            val relevantExercises = if (selection is ExportSelection.ByExercise) {
                s.exercises.filter { HistoryFilterEngine.exerciseFilterKey(it) == selection.exerciseKey }
            } else {
                s.exercises
            }
            relevantExercises.mapNotNull { it.exerciseId }
        }.toSet()

        // 2. Select Plans (Full keeps active + archived + referenced deleted; Selective keeps minimal context)
        val includedPlans: List<WorkoutPlanEntity> = when (selection) {
            ExportSelection.Full -> source.plans.filter { plan ->
                plan.lifecycle != EntityLifecycle.DELETED || plan.id in sessionPlanIds
            }
            is ExportSelection.ByPlan -> source.plans.filter { plan ->
                "plan_id:${plan.id}" == selection.planKey || plan.id in sessionPlanIds
            }
            is ExportSelection.ByDateRange,
            is ExportSelection.ByExercise,
            -> source.plans.filter { it.id in sessionPlanIds }
        }
        val includedPlanIds = includedPlans.map { it.id }.toSet()
        val planReferencedExerciseIds = source.planExercises
            .filter { it.planId in includedPlanIds }
            .map { it.exerciseId }
            .toSet()

        // 3. Select Exercises (Full keeps active + archived + tombstones still referenced by plans or history;
        //    Selective keeps minimal contextual exercises)
        val includedExercises: List<ExerciseEntity> = when (selection) {
            ExportSelection.Full -> source.exercises.filter { ex ->
                ex.lifecycle != EntityLifecycle.DELETED ||
                    ex.id in planReferencedExerciseIds ||
                    ex.id in sessionExerciseMasterIds
            }
            is ExportSelection.ByExercise -> source.exercises.filter { ex ->
                "ex_id:${ex.id}" == selection.exerciseKey || ex.id in sessionExerciseMasterIds
            }
            is ExportSelection.ByDateRange,
            is ExportSelection.ByPlan,
            -> source.exercises.filter { ex ->
                ex.id in sessionExerciseMasterIds || ex.id in planReferencedExerciseIds
            }
        }
        val includedExerciseIds = includedExercises.map { it.id }.toSet()

        // 4. Select Categories (Full keeps all; Selective keeps categories linked to included exercises)
        val referencedCategoryIds = source.exerciseCategories
            .filter { it.exerciseId in includedExerciseIds }
            .map { it.categoryId }
            .toSet()
        val includedCategories: List<CategoryEntity> = when (selection) {
            ExportSelection.Full -> source.categories
            else -> source.categories.filter { it.id in referencedCategoryIds }
        }

        // 5. Select Personal Records
        val includedPrs: List<PersonalRecordProjectionEntity> = when (selection) {
            ExportSelection.Full -> source.personalRecords
            is ExportSelection.ByExercise -> source.personalRecords.filter { it.exerciseId in includedExerciseIds }
            is ExportSelection.ByDateRange,
            is ExportSelection.ByPlan,
            -> source.personalRecords.filter { it.sourceSessionId in includedSessionIds }
        }

        // ── Build Sheet 1: Workout History ───────────────────────────────────
        val historyRows = filteredSessions.map { session ->
            val zone = HistoryDateTimeValidator.resolveSessionZoneId(session)
            val completedEx = session.exercises.count { it.status == SessionExerciseStatus.COMPLETED }
            val skippedEx = session.exercises.count { it.status == SessionExerciseStatus.SKIPPED }
            val totalSets = WorkoutCalculations.calculateSessionTotalValidSets(session)
            val totalReps = WorkoutCalculations.calculateSessionTotalReps(session)
            val totalVolMg = WorkoutCalculations.calculateSessionVolumeMgReps(session)
            listOf(
                ExportCell.Text(session.id),
                session.planId?.let { ExportCell.Text(it) } ?: ExportCell.Blank,
                ExportCell.Text(session.planNameSnapshot),
                ExportCell.Text(formatIsoOffset(session.startedAtEpochMs, zone)),
                ExportCell.Text(formatIsoOffset(session.endedAtEpochMs, zone)),
                ExportCell.IntNum(session.activeDurationSeconds),
                ExportCell.IntNum(completedEx.toLong()),
                ExportCell.IntNum(skippedEx.toLong()),
                ExportCell.IntNum(totalSets.toLong()),
                ExportCell.IntNum(totalReps.toLong()),
                ExportCell.DecimalNum(mgToDisplayDouble(totalVolMg, weightUnit)),
                ExportCell.Text(unitLabel),
                if (session.note.isNotEmpty()) ExportCell.Text(session.note) else ExportCell.Blank,
            )
        }

        // ── Build Sheet 2: Workout Plans ─────────────────────────────────────
        val planRows = includedPlans.map { plan ->
            val orderedItems = planItemsByPlanId[plan.id].orEmpty().sortedBy { it.position }
            val exIdsJoined = orderedItems.joinToString(";") { it.exerciseId }
            val exNamesJoined = orderedItems.joinToString("; ") { item ->
                exercisesById[item.exerciseId]?.name ?: "Deleted Exercise"
            }
            listOf(
                ExportCell.Text(plan.id),
                ExportCell.Text(plan.name),
                ExportCell.Text(plan.lifecycle.name),
                ExportCell.IntNum(orderedItems.size.toLong()),
                ExportCell.Text(exIdsJoined),
                ExportCell.Text(exNamesJoined),
                ExportCell.Text(formatIsoUtc(plan.createdAtEpochMs)),
                ExportCell.Text(formatIsoUtc(plan.updatedAtEpochMs)),
            )
        }

        // ── Build Sheet 3: Exercises ─────────────────────────────────────────
        val exerciseRows = includedExercises.map { ex ->
            val catIds = catIdsByExerciseId[ex.id].orEmpty()
            val catNames = catIds.mapNotNull { categoriesById[it]?.name }
            listOf(
                ExportCell.Text(ex.id),
                ExportCell.Text(ex.name),
                ExportCell.Text(ex.type.name),
                ExportCell.Text(ex.lifecycle.name),
                if (catIds.isNotEmpty()) ExportCell.Text(catIds.joinToString(";")) else ExportCell.Blank,
                if (catNames.isNotEmpty()) ExportCell.Text(catNames.joinToString("; ")) else ExportCell.Blank,
                ExportCell.Text(formatIsoUtc(ex.createdAtEpochMs)),
                ExportCell.Text(formatIsoUtc(ex.updatedAtEpochMs)),
                ex.deletedAtEpochMs?.let { ExportCell.Text(formatIsoUtc(it)) } ?: ExportCell.Blank,
            )
        }

        // ── Build Sheet 4: Categories ────────────────────────────────────────
        val categoryRows = includedCategories.map { cat ->
            listOf(
                ExportCell.Text(cat.id),
                ExportCell.Text(cat.name),
                ExportCell.IntNum(cat.sortOrder.toLong()),
                ExportCell.Text(formatIsoUtc(cat.createdAtEpochMs)),
                ExportCell.Text(formatIsoUtc(cat.updatedAtEpochMs)),
            )
        }

        // ── Build Sheet 5: Set Details ───────────────────────────────────────
        val setRows = mutableListOf<List<ExportCell>>()
        filteredSessions.forEach { session ->
            val targetExercises = if (selection is ExportSelection.ByExercise) {
                session.exercises.filter { HistoryFilterEngine.exerciseFilterKey(it) == selection.exerciseKey }
            } else {
                session.exercises
            }
            targetExercises.sortedBy { it.position }.forEach { sessionEx ->
                val resolvedName = HistoryFilterEngine.resolveExerciseDisplayName(sessionEx, liveNamesById)
                sessionEx.sets.sortedBy { it.position }.forEachIndexed { idx, set ->
                    val setVolMg = WorkoutCalculations.calculateSetVolumeMgReps(sessionEx.exerciseTypeSnapshot, set)
                    setRows += listOf(
                        ExportCell.Text(set.id),
                        ExportCell.Text(session.id),
                        ExportCell.Text(sessionEx.id),
                        sessionEx.exerciseId?.let { ExportCell.Text(it) } ?: ExportCell.Blank,
                        ExportCell.Text(resolvedName),
                        ExportCell.Text(sessionEx.exerciseTypeSnapshot.name),
                        ExportCell.IntNum((idx + 1).toLong()),
                        set.bodyweightMode?.let { ExportCell.Text(it.name) } ?: ExportCell.Blank,
                        set.weightMg?.let { ExportCell.DecimalNum(mgToDisplayDouble(it, weightUnit)) } ?: ExportCell.Blank,
                        ExportCell.Text(unitLabel),
                        set.reps?.let { ExportCell.IntNum(it.toLong()) } ?: ExportCell.Blank,
                        set.durationSeconds?.let { ExportCell.IntNum(it.toLong()) } ?: ExportCell.Blank,
                        if (setVolMg > 0L) ExportCell.DecimalNum(mgToDisplayDouble(setVolMg, weightUnit)) else ExportCell.Blank,
                    )
                }
            }
        }

        // ── Build Sheet 6: Personal Records ──────────────────────────────────
        val prRows = includedPrs.map { pr ->
            val exName = liveNamesById[pr.exerciseId]
                ?: exercisesById[pr.exerciseId]?.name
                ?: "Deleted Exercise"
            val (valueCell, prUnit) = when (pr.recordType) {
                PersonalRecordType.MAX_WEIGHT ->
                    ExportCell.DecimalNum(mgToDisplayDouble(pr.valueCanonical, weightUnit)) to unitLabel
                PersonalRecordType.MAX_VOLUME ->
                    ExportCell.DecimalNum(mgToDisplayDouble(pr.valueCanonical, weightUnit)) to unitLabel
                PersonalRecordType.MAX_REPS ->
                    ExportCell.IntNum(pr.valueCanonical) to "reps"
                PersonalRecordType.MAX_DURATION ->
                    ExportCell.IntNum(pr.valueCanonical) to "seconds"
            }
            listOf(
                ExportCell.Text(pr.id),
                ExportCell.Text(pr.exerciseId),
                ExportCell.Text(exName),
                ExportCell.Text(pr.recordType.name),
                valueCell,
                ExportCell.Text(prUnit),
                ExportCell.Text(formatIsoUtc(pr.achievedAtEpochMs)),
                ExportCell.Text(pr.sourceSessionId),
                ExportCell.Text(pr.sourceSessionExerciseId),
                pr.sourceSetId?.let { ExportCell.Text(it) } ?: ExportCell.Blank,
            )
        }

        return ExportWorkbookData(
            sheets = listOf(
                ExportSheetData(
                    sheetName = "Workout History",
                    csvFileName = "workout_history.csv",
                    headers = listOf(
                        "session_id", "plan_id", "plan_name", "started_at", "ended_at",
                        "active_duration_seconds", "completed_exercises", "skipped_exercises",
                        "total_sets", "total_reps", "total_volume", "weight_unit", "note",
                    ),
                    rows = historyRows,
                ),
                ExportSheetData(
                    sheetName = "Workout Plans",
                    csvFileName = "workout_plans.csv",
                    headers = listOf(
                        "plan_id", "plan_name", "lifecycle", "exercise_count",
                        "exercise_ids", "exercise_names", "created_at", "updated_at",
                    ),
                    rows = planRows,
                ),
                ExportSheetData(
                    sheetName = "Exercises",
                    csvFileName = "exercises.csv",
                    headers = listOf(
                        "exercise_id", "name", "type", "lifecycle",
                        "category_ids", "category_names", "created_at", "updated_at", "deleted_at",
                    ),
                    rows = exerciseRows,
                ),
                ExportSheetData(
                    sheetName = "Categories",
                    csvFileName = "categories.csv",
                    headers = listOf(
                        "category_id", "name", "sort_order", "created_at", "updated_at",
                    ),
                    rows = categoryRows,
                ),
                ExportSheetData(
                    sheetName = "Set Details",
                    csvFileName = "set_details.csv",
                    headers = listOf(
                        "set_id", "session_id", "session_exercise_id", "exercise_id",
                        "exercise_name", "exercise_type", "set_number", "bodyweight_mode",
                        "weight", "weight_unit", "reps", "duration_seconds", "volume",
                    ),
                    rows = setRows,
                ),
                ExportSheetData(
                    sheetName = "Personal Records",
                    csvFileName = "personal_records.csv",
                    headers = listOf(
                        "pr_id", "exercise_id", "exercise_name", "record_type",
                        "value", "unit", "achieved_at", "source_session_id",
                        "source_session_exercise_id", "source_set_id",
                    ),
                    rows = prRows,
                ),
            ),
        )
    }

    private fun mgToDisplayDouble(mg: Long, unit: WeightUnit): Double {
        val bd: BigDecimal = WeightConverter.mgToDisplay(mg, unit)
            .setScale(2, RoundingMode.HALF_UP)
        return bd.toDouble()
    }

    private fun formatIsoOffset(epochMs: Long, zone: java.time.ZoneId): String =
        DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    private fun formatIsoUtc(epochMs: Long): String =
        DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(epochMs).atOffset(ZoneOffset.UTC))
}
