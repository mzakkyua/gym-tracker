package com.cycoel.gymtracker.data.backup

import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSetEntity

sealed interface BackupValidationResult {
    data class Valid(val entities: ValidatedBackupEntities) : BackupValidationResult
    data class Invalid(val reason: String) : BackupValidationResult
}

/**
 * Pure semantic, schema, uniqueness, enum, and foreign-key validator for `.gymbackup` payloads.
 * Runs completely before touching the active Room database (PRD §5.15; TA §9).
 */
object BackupValidator {

    fun validate(payload: BackupPayloadDto): BackupValidationResult {
        val m = payload.manifest

        if (m.format != BackupFormatSpec.FORMAT_IDENTIFIER) {
            return BackupValidationResult.Invalid("Unrecognized backup format: '${m.format}'.")
        }
        if (m.backupFormatVersion < 1 || m.backupFormatVersion > BackupFormatSpec.BACKUP_FORMAT_VERSION) {
            return BackupValidationResult.Invalid(
                "Incompatible backup format version ${m.backupFormatVersion}. Update Gym Tracker before restoring.",
            )
        }
        if (m.roomSchemaVersion < 1 || m.roomSchemaVersion > BackupFormatSpec.MAX_SUPPORTED_ROOM_SCHEMA_VERSION) {
            return BackupValidationResult.Invalid(
                "Incompatible database schema version ${m.roomSchemaVersion}. Update Gym Tracker before restoring.",
            )
        }

        // Verify manifest counts match actual decoded lists
        val c = m.counts
        if (c.categories != payload.categories.size ||
            c.exercises != payload.exercises.size ||
            c.exerciseCategories != payload.exerciseCategories.size ||
            c.workoutPlans != payload.workoutPlans.size ||
            c.planExercises != payload.planExercises.size ||
            c.workoutSessions != payload.workoutSessions.size ||
            c.sessionExercises != payload.sessionExercises.size ||
            c.workoutSets != payload.workoutSets.size ||
            c.personalRecords != payload.personalRecords.size
        ) {
            return BackupValidationResult.Invalid("Backup manifest record counts do not match dataset contents.")
        }

        // 1. Categories
        val categoryIds = HashSet<String>()
        val categoryNormNames = HashSet<String>()
        val categories = ArrayList<CategoryEntity>(payload.categories.size)
        for (dto in payload.categories) {
            if (dto.id.isBlank() || dto.name.isBlank() || dto.normalizedName.isBlank()) {
                return BackupValidationResult.Invalid("Category contains blank id or name.")
            }
            if (!categoryIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate category id '${dto.id}'.")
            }
            if (!categoryNormNames.add(dto.normalizedName)) {
                return BackupValidationResult.Invalid("Duplicate normalized category name '${dto.normalizedName}'.")
            }
            categories += CategoryEntity(
                id = dto.id,
                name = dto.name,
                normalizedName = dto.normalizedName,
                sortOrder = dto.sortOrder,
                createdAtEpochMs = dto.createdAtEpochMs,
                updatedAtEpochMs = dto.updatedAtEpochMs,
            )
        }

        // 2. Exercises (including ARCHIVED and DELETED tombstones)
        val exerciseIds = HashSet<String>()
        val reservedNames = HashSet<String>()
        val exercises = ArrayList<ExerciseEntity>(payload.exercises.size)
        for (dto in payload.exercises) {
            if (dto.id.isBlank() || dto.name.isBlank() || dto.normalizedName.isBlank()) {
                return BackupValidationResult.Invalid("Exercise contains blank id or name.")
            }
            if (!exerciseIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate exercise id '${dto.id}'.")
            }
            val type = parseEnum<ExerciseType>(dto.type)
                ?: return BackupValidationResult.Invalid("Invalid exercise type '${dto.type}'.")
            val lifecycle = parseEnum<EntityLifecycle>(dto.lifecycle)
                ?: return BackupValidationResult.Invalid("Invalid exercise lifecycle '${dto.lifecycle}'.")
            dto.reservedNormalizedName?.let { reserved ->
                if (!reservedNames.add(reserved)) {
                    return BackupValidationResult.Invalid("Duplicate reserved exercise name '$reserved'.")
                }
            }
            exercises += ExerciseEntity(
                id = dto.id,
                name = dto.name,
                normalizedName = dto.normalizedName,
                reservedNormalizedName = dto.reservedNormalizedName,
                type = type,
                lifecycle = lifecycle,
                createdAtEpochMs = dto.createdAtEpochMs,
                updatedAtEpochMs = dto.updatedAtEpochMs,
                deletedAtEpochMs = dto.deletedAtEpochMs,
            )
        }

        // 3. ExerciseCategories
        val exCatPairs = HashSet<Pair<String, String>>()
        val exerciseCategories = ArrayList<ExerciseCategoryCrossRef>(payload.exerciseCategories.size)
        for (dto in payload.exerciseCategories) {
            if (dto.exerciseId !in exerciseIds) {
                return BackupValidationResult.Invalid("ExerciseCategory references missing exercise '${dto.exerciseId}'.")
            }
            if (dto.categoryId !in categoryIds) {
                return BackupValidationResult.Invalid("ExerciseCategory references missing category '${dto.categoryId}'.")
            }
            if (!exCatPairs.add(dto.exerciseId to dto.categoryId)) {
                return BackupValidationResult.Invalid("Duplicate ExerciseCategory pair (${dto.exerciseId}, ${dto.categoryId}).")
            }
            exerciseCategories += ExerciseCategoryCrossRef(
                exerciseId = dto.exerciseId,
                categoryId = dto.categoryId,
            )
        }

        // 4. WorkoutPlans
        val planIds = HashSet<String>()
        val workoutPlans = ArrayList<WorkoutPlanEntity>(payload.workoutPlans.size)
        for (dto in payload.workoutPlans) {
            if (dto.id.isBlank() || dto.name.isBlank()) {
                return BackupValidationResult.Invalid("WorkoutPlan contains blank id or name.")
            }
            if (!planIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate workout plan id '${dto.id}'.")
            }
            val lifecycle = parseEnum<EntityLifecycle>(dto.lifecycle)
                ?: return BackupValidationResult.Invalid("Invalid workout plan lifecycle '${dto.lifecycle}'.")
            workoutPlans += WorkoutPlanEntity(
                id = dto.id,
                name = dto.name,
                lifecycle = lifecycle,
                createdAtEpochMs = dto.createdAtEpochMs,
                updatedAtEpochMs = dto.updatedAtEpochMs,
                deletedAtEpochMs = dto.deletedAtEpochMs,
            )
        }

        // 5. WorkoutPlanExercises
        val planExIds = HashSet<String>()
        val planExPairs = HashSet<Pair<String, String>>()
        val planPositions = HashSet<Pair<String, Int>>()
        val planExercises = ArrayList<WorkoutPlanExerciseEntity>(payload.planExercises.size)
        for (dto in payload.planExercises) {
            if (dto.id.isBlank() || dto.position < 0) {
                return BackupValidationResult.Invalid("WorkoutPlanExercise contains invalid id or position.")
            }
            if (!planExIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate WorkoutPlanExercise id '${dto.id}'.")
            }
            if (dto.planId !in planIds) {
                return BackupValidationResult.Invalid("WorkoutPlanExercise references missing plan '${dto.planId}'.")
            }
            if (dto.exerciseId !in exerciseIds) {
                return BackupValidationResult.Invalid("WorkoutPlanExercise references missing exercise '${dto.exerciseId}'.")
            }
            if (!planExPairs.add(dto.planId to dto.exerciseId)) {
                return BackupValidationResult.Invalid("Duplicate exercise '${dto.exerciseId}' in plan '${dto.planId}'.")
            }
            if (!planPositions.add(dto.planId to dto.position)) {
                return BackupValidationResult.Invalid("Duplicate position ${dto.position} in plan '${dto.planId}'.")
            }
            planExercises += WorkoutPlanExerciseEntity(
                id = dto.id,
                planId = dto.planId,
                exerciseId = dto.exerciseId,
                position = dto.position,
                createdAtEpochMs = dto.createdAtEpochMs,
            )
        }

        // 6. WorkoutSessions
        val sessionIds = HashSet<String>()
        val workoutSessions = ArrayList<WorkoutSessionEntity>(payload.workoutSessions.size)
        for (dto in payload.workoutSessions) {
            if (dto.id.isBlank() || dto.planNameSnapshot.isBlank()) {
                return BackupValidationResult.Invalid("WorkoutSession contains blank id or plan snapshot.")
            }
            if (!sessionIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate workout session id '${dto.id}'.")
            }
            if (dto.planId != null && dto.planId !in planIds) {
                return BackupValidationResult.Invalid("WorkoutSession '${dto.id}' references missing plan '${dto.planId}'.")
            }
            if (dto.endedAtEpochMs < dto.startedAtEpochMs || dto.activeDurationSeconds < 0L) {
                return BackupValidationResult.Invalid("WorkoutSession '${dto.id}' contains invalid timestamps or duration.")
            }
            workoutSessions += WorkoutSessionEntity(
                id = dto.id,
                planId = dto.planId,
                planNameSnapshot = dto.planNameSnapshot,
                startedAtEpochMs = dto.startedAtEpochMs,
                endedAtEpochMs = dto.endedAtEpochMs,
                activeDurationSeconds = dto.activeDurationSeconds,
                timezoneId = dto.timezoneId,
                utcOffsetSeconds = dto.utcOffsetSeconds,
                note = dto.note,
                savedAtEpochMs = dto.savedAtEpochMs,
                schemaVersion = dto.schemaVersion,
            )
        }

        // 7. WorkoutSessionExercises
        val sessionExIds = HashSet<String>()
        val sessionPositions = HashSet<Pair<String, Int>>()
        val sessionExercises = ArrayList<WorkoutSessionExerciseEntity>(payload.sessionExercises.size)
        for (dto in payload.sessionExercises) {
            if (dto.id.isBlank() || dto.exerciseNameSnapshot.isBlank() || dto.position < 0) {
                return BackupValidationResult.Invalid("WorkoutSessionExercise contains invalid id, name, or position.")
            }
            if (!sessionExIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate WorkoutSessionExercise id '${dto.id}'.")
            }
            if (dto.sessionId !in sessionIds) {
                return BackupValidationResult.Invalid("WorkoutSessionExercise references missing session '${dto.sessionId}'.")
            }
            if (dto.exerciseId != null && dto.exerciseId !in exerciseIds) {
                return BackupValidationResult.Invalid("WorkoutSessionExercise references missing exercise '${dto.exerciseId}'.")
            }
            if (!sessionPositions.add(dto.sessionId to dto.position)) {
                return BackupValidationResult.Invalid("Duplicate position ${dto.position} in session '${dto.sessionId}'.")
            }
            val exType = parseEnum<ExerciseType>(dto.exerciseTypeSnapshot)
                ?: return BackupValidationResult.Invalid("Invalid exerciseTypeSnapshot '${dto.exerciseTypeSnapshot}'.")
            val status = parseEnum<SessionExerciseStatus>(dto.status)
                ?: return BackupValidationResult.Invalid("Invalid session exercise status '${dto.status}'.")
            sessionExercises += WorkoutSessionExerciseEntity(
                id = dto.id,
                sessionId = dto.sessionId,
                exerciseId = dto.exerciseId,
                exerciseNameSnapshot = dto.exerciseNameSnapshot,
                exerciseTypeSnapshot = exType,
                position = dto.position,
                status = status,
            )
        }

        // 8. WorkoutSets
        val setIds = HashSet<String>()
        val setPositions = HashSet<Pair<String, Int>>()
        val workoutSets = ArrayList<WorkoutSetEntity>(payload.workoutSets.size)
        for (dto in payload.workoutSets) {
            if (dto.id.isBlank() || dto.position < 0) {
                return BackupValidationResult.Invalid("WorkoutSet contains invalid id or position.")
            }
            if (!setIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate WorkoutSet id '${dto.id}'.")
            }
            if (dto.sessionExerciseId !in sessionExIds) {
                return BackupValidationResult.Invalid("WorkoutSet references missing session exercise '${dto.sessionExerciseId}'.")
            }
            if (!setPositions.add(dto.sessionExerciseId to dto.position)) {
                return BackupValidationResult.Invalid("Duplicate set position ${dto.position} in '${dto.sessionExerciseId}'.")
            }
            val status = parseEnum<WorkoutSetStatus>(dto.status)
                ?: return BackupValidationResult.Invalid("Invalid set status '${dto.status}'.")
            val bwMode = dto.bodyweightMode?.let { raw ->
                parseEnum<BodyweightMode>(raw)
                    ?: return BackupValidationResult.Invalid("Invalid bodyweightMode '$raw'.")
            }
            workoutSets += WorkoutSetEntity(
                id = dto.id,
                sessionExerciseId = dto.sessionExerciseId,
                position = dto.position,
                status = status,
                bodyweightMode = bwMode,
                weightMg = dto.weightMg,
                reps = dto.reps,
                durationSeconds = dto.durationSeconds,
                createdAtEpochMs = dto.createdAtEpochMs,
                updatedAtEpochMs = dto.updatedAtEpochMs,
            )
        }

        // 9. PersonalRecordProjections
        val prIds = HashSet<String>()
        val prUniqueKeys = HashSet<Pair<String, PersonalRecordType>>()
        val personalRecords = ArrayList<PersonalRecordProjectionEntity>(payload.personalRecords.size)
        for (dto in payload.personalRecords) {
            if (dto.id.isBlank()) {
                return BackupValidationResult.Invalid("PersonalRecord contains blank id.")
            }
            if (!prIds.add(dto.id)) {
                return BackupValidationResult.Invalid("Duplicate PersonalRecord id '${dto.id}'.")
            }
            if (dto.exerciseId !in exerciseIds) {
                return BackupValidationResult.Invalid("PersonalRecord references missing exercise '${dto.exerciseId}'.")
            }
            if (dto.sourceSessionId !in sessionIds) {
                return BackupValidationResult.Invalid("PersonalRecord references missing session '${dto.sourceSessionId}'.")
            }
            if (dto.sourceSessionExerciseId !in sessionExIds) {
                return BackupValidationResult.Invalid("PersonalRecord references missing session exercise '${dto.sourceSessionExerciseId}'.")
            }
            if (dto.sourceSetId != null && dto.sourceSetId !in setIds) {
                return BackupValidationResult.Invalid("PersonalRecord references missing set '${dto.sourceSetId}'.")
            }
            val recType = parseEnum<PersonalRecordType>(dto.recordType)
                ?: return BackupValidationResult.Invalid("Invalid recordType '${dto.recordType}'.")
            if (!prUniqueKeys.add(dto.exerciseId to recType)) {
                return BackupValidationResult.Invalid("Duplicate PR (${dto.exerciseId}, $recType).")
            }
            personalRecords += PersonalRecordProjectionEntity(
                id = dto.id,
                exerciseId = dto.exerciseId,
                recordType = recType,
                valueCanonical = dto.valueCanonical,
                sourceSessionId = dto.sourceSessionId,
                sourceSessionExerciseId = dto.sourceSessionExerciseId,
                sourceSetId = dto.sourceSetId,
                achievedAtEpochMs = dto.achievedAtEpochMs,
            )
        }

        return BackupValidationResult.Valid(
            ValidatedBackupEntities(
                manifest = m,
                categories = categories,
                exercises = exercises,
                exerciseCategories = exerciseCategories,
                workoutPlans = workoutPlans,
                planExercises = planExercises,
                workoutSessions = workoutSessions,
                sessionExercises = sessionExercises,
                workoutSets = workoutSets,
                personalRecords = personalRecords,
            ),
        )
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String): T? =
        runCatching { enumValueOf<T>(raw) }.getOrNull()
}
