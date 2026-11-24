package com.cycoel.gymtracker.data.backup

import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSetEntity
import kotlinx.serialization.Serializable

object BackupFormatSpec {
    const val FORMAT_IDENTIFIER = "gymtracker.backup"
    const val BACKUP_FORMAT_VERSION = 1
    const val MAX_SUPPORTED_ROOM_SCHEMA_VERSION = GymTrackerDatabase.SCHEMA_VERSION
    const val FILE_EXTENSION = ".gymbackup"

    const val ENTRY_MANIFEST = "manifest.json"
    const val ENTRY_CATEGORIES = "data/categories.json"
    const val ENTRY_EXERCISES = "data/exercises.json"
    const val ENTRY_EXERCISE_CATEGORIES = "data/exercise_categories.json"
    const val ENTRY_WORKOUT_PLANS = "data/workout_plans.json"
    const val ENTRY_PLAN_EXERCISES = "data/plan_exercises.json"
    const val ENTRY_WORKOUT_SESSIONS = "data/workout_sessions.json"
    const val ENTRY_SESSION_EXERCISES = "data/session_exercises.json"
    const val ENTRY_WORKOUT_SETS = "data/workout_sets.json"
    const val ENTRY_PERSONAL_RECORDS = "data/personal_records.json"
    const val ENTRY_CHECKSUMS = "checksums/sha256.txt"

    val CHECKSUMMED_ENTRIES: List<String> = listOf(
        ENTRY_MANIFEST,
        ENTRY_CATEGORIES,
        ENTRY_EXERCISES,
        ENTRY_EXERCISE_CATEGORIES,
        ENTRY_WORKOUT_PLANS,
        ENTRY_PLAN_EXERCISES,
        ENTRY_WORKOUT_SESSIONS,
        ENTRY_SESSION_EXERCISES,
        ENTRY_WORKOUT_SETS,
        ENTRY_PERSONAL_RECORDS,
    )

    val ALL_REQUIRED_ENTRIES: Set<String> = (CHECKSUMMED_ENTRIES + ENTRY_CHECKSUMS).toSet()

    const val MAX_COMPRESSED_BYTES: Long = 50L * 1024L * 1024L // 50 MB
    const val MAX_TOTAL_UNCOMPRESSED_BYTES: Long = 100L * 1024L * 1024L // 100 MB
    const val MAX_ENTRY_COUNT: Int = 50
}

@Serializable
data class BackupCountsDto(
    val categories: Int,
    val exercises: Int,
    val exerciseCategories: Int,
    val workoutPlans: Int,
    val planExercises: Int,
    val workoutSessions: Int,
    val sessionExercises: Int,
    val workoutSets: Int,
    val personalRecords: Int,
)

@Serializable
data class BackupManifestDto(
    val format: String,
    val backupFormatVersion: Int,
    val roomSchemaVersion: Int,
    val appVersionName: String,
    val appVersionCode: Int,
    val createdAtEpochMs: Long,
    val createdAtIso: String,
    val backupType: String,
    val counts: BackupCountsDto,
)

@Serializable
data class BackupCategoryDto(
    val id: String,
    val name: String,
    val normalizedName: String,
    val sortOrder: Int,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Serializable
data class BackupExerciseDto(
    val id: String,
    val name: String,
    val normalizedName: String,
    val reservedNormalizedName: String? = null,
    val type: String,
    val lifecycle: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
)

@Serializable
data class BackupExerciseCategoryDto(
    val exerciseId: String,
    val categoryId: String,
)

@Serializable
data class BackupWorkoutPlanDto(
    val id: String,
    val name: String,
    val lifecycle: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
)

@Serializable
data class BackupWorkoutPlanExerciseDto(
    val id: String,
    val planId: String,
    val exerciseId: String,
    val position: Int,
    val createdAtEpochMs: Long,
)

@Serializable
data class BackupWorkoutSessionDto(
    val id: String,
    val planId: String? = null,
    val planNameSnapshot: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val activeDurationSeconds: Long,
    val timezoneId: String,
    val utcOffsetSeconds: Int,
    val note: String,
    val savedAtEpochMs: Long,
    val schemaVersion: Int,
)

@Serializable
data class BackupWorkoutSessionExerciseDto(
    val id: String,
    val sessionId: String,
    val exerciseId: String? = null,
    val exerciseNameSnapshot: String,
    val exerciseTypeSnapshot: String,
    val position: Int,
    val status: String,
)

@Serializable
data class BackupWorkoutSetDto(
    val id: String,
    val sessionExerciseId: String,
    val position: Int,
    val status: String,
    val bodyweightMode: String? = null,
    val weightMg: Long? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Serializable
data class BackupPersonalRecordDto(
    val id: String,
    val exerciseId: String,
    val recordType: String,
    val valueCanonical: Long,
    val sourceSessionId: String,
    val sourceSessionExerciseId: String,
    val sourceSetId: String? = null,
    val achievedAtEpochMs: Long,
)

data class BackupPayloadDto(
    val manifest: BackupManifestDto,
    val categories: List<BackupCategoryDto>,
    val exercises: List<BackupExerciseDto>,
    val exerciseCategories: List<BackupExerciseCategoryDto>,
    val workoutPlans: List<BackupWorkoutPlanDto>,
    val planExercises: List<BackupWorkoutPlanExerciseDto>,
    val workoutSessions: List<BackupWorkoutSessionDto>,
    val sessionExercises: List<BackupWorkoutSessionExerciseDto>,
    val workoutSets: List<BackupWorkoutSetDto>,
    val personalRecords: List<BackupPersonalRecordDto>,
)

data class ValidatedBackupEntities(
    val manifest: BackupManifestDto,
    val categories: List<CategoryEntity>,
    val exercises: List<ExerciseEntity>,
    val exerciseCategories: List<ExerciseCategoryCrossRef>,
    val workoutPlans: List<WorkoutPlanEntity>,
    val planExercises: List<WorkoutPlanExerciseEntity>,
    val workoutSessions: List<WorkoutSessionEntity>,
    val sessionExercises: List<WorkoutSessionExerciseEntity>,
    val workoutSets: List<WorkoutSetEntity>,
    val personalRecords: List<PersonalRecordProjectionEntity>,
)

data class BackupPreview(
    val displayFileName: String,
    val createdAtEpochMs: Long,
    val createdAtIso: String,
    val appVersionName: String,
    val backupFormatVersion: Int,
    val roomSchemaVersion: Int,
    val sessionCount: Int,
    val planCount: Int,
    val exerciseCount: Int,
    val categoryCount: Int,
    val setCount: Int,
    val personalRecordCount: Int,
    val checksumValid: Boolean,
)

// ── Entity <-> DTO Mappers ───────────────────────────────────────────────────

fun CategoryEntity.toBackupDto() = BackupCategoryDto(
    id = id,
    name = name,
    normalizedName = normalizedName,
    sortOrder = sortOrder,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun ExerciseEntity.toBackupDto() = BackupExerciseDto(
    id = id,
    name = name,
    normalizedName = normalizedName,
    reservedNormalizedName = reservedNormalizedName,
    type = type.name,
    lifecycle = lifecycle.name,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    deletedAtEpochMs = deletedAtEpochMs,
)

fun ExerciseCategoryCrossRef.toBackupDto() = BackupExerciseCategoryDto(
    exerciseId = exerciseId,
    categoryId = categoryId,
)

fun WorkoutPlanEntity.toBackupDto() = BackupWorkoutPlanDto(
    id = id,
    name = name,
    lifecycle = lifecycle.name,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    deletedAtEpochMs = deletedAtEpochMs,
)

fun WorkoutPlanExerciseEntity.toBackupDto() = BackupWorkoutPlanExerciseDto(
    id = id,
    planId = planId,
    exerciseId = exerciseId,
    position = position,
    createdAtEpochMs = createdAtEpochMs,
)

fun WorkoutSessionEntity.toBackupDto() = BackupWorkoutSessionDto(
    id = id,
    planId = planId,
    planNameSnapshot = planNameSnapshot,
    startedAtEpochMs = startedAtEpochMs,
    endedAtEpochMs = endedAtEpochMs,
    activeDurationSeconds = activeDurationSeconds,
    timezoneId = timezoneId,
    utcOffsetSeconds = utcOffsetSeconds,
    note = note,
    savedAtEpochMs = savedAtEpochMs,
    schemaVersion = schemaVersion,
)

fun WorkoutSessionExerciseEntity.toBackupDto() = BackupWorkoutSessionExerciseDto(
    id = id,
    sessionId = sessionId,
    exerciseId = exerciseId,
    exerciseNameSnapshot = exerciseNameSnapshot,
    exerciseTypeSnapshot = exerciseTypeSnapshot.name,
    position = position,
    status = status.name,
)

fun WorkoutSetEntity.toBackupDto() = BackupWorkoutSetDto(
    id = id,
    sessionExerciseId = sessionExerciseId,
    position = position,
    status = status.name,
    bodyweightMode = bodyweightMode?.name,
    weightMg = weightMg,
    reps = reps,
    durationSeconds = durationSeconds,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun PersonalRecordProjectionEntity.toBackupDto() = BackupPersonalRecordDto(
    id = id,
    exerciseId = exerciseId,
    recordType = recordType.name,
    valueCanonical = valueCanonical,
    sourceSessionId = sourceSessionId,
    sourceSessionExerciseId = sourceSessionExerciseId,
    sourceSetId = sourceSetId,
    achievedAtEpochMs = achievedAtEpochMs,
)
