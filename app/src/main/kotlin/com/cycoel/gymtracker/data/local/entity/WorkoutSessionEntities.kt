package com.cycoel.gymtracker.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus

@Entity(
    tableName = "workout_sessions",
    indices = [
        Index(value = ["plan_id"]),
        Index(value = ["started_at_epoch_ms"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["plan_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class WorkoutSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "plan_id")
    val planId: String?,
    @ColumnInfo(name = "plan_name_snapshot")
    val planNameSnapshot: String,
    @ColumnInfo(name = "started_at_epoch_ms")
    val startedAtEpochMs: Long,
    @ColumnInfo(name = "ended_at_epoch_ms")
    val endedAtEpochMs: Long,
    @ColumnInfo(name = "active_duration_seconds")
    val activeDurationSeconds: Long,
    @ColumnInfo(name = "timezone_id")
    val timezoneId: String,
    @ColumnInfo(name = "utc_offset_seconds")
    val utcOffsetSeconds: Int,
    @ColumnInfo(name = "note")
    val note: String,
    @ColumnInfo(name = "saved_at_epoch_ms")
    val savedAtEpochMs: Long,
    @ColumnInfo(name = "schema_version")
    val schemaVersion: Int,
)

@Entity(
    tableName = "workout_session_exercises",
    indices = [
        Index(value = ["session_id"]),
        Index(value = ["session_id", "position"], unique = true),
        Index(value = ["exercise_id"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class WorkoutSessionExerciseEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "exercise_id")
    val exerciseId: String?,
    @ColumnInfo(name = "exercise_name_snapshot")
    val exerciseNameSnapshot: String,
    @ColumnInfo(name = "exercise_type_snapshot")
    val exerciseTypeSnapshot: ExerciseType,
    @ColumnInfo(name = "position")
    val position: Int,
    @ColumnInfo(name = "status")
    val status: SessionExerciseStatus,
)

@Entity(
    tableName = "workout_sets",
    indices = [
        Index(value = ["session_exercise_id"]),
        Index(value = ["session_exercise_id", "position"], unique = true),
    ],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class WorkoutSetEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "session_exercise_id")
    val sessionExerciseId: String,
    @ColumnInfo(name = "position")
    val position: Int,
    @ColumnInfo(name = "status")
    val status: WorkoutSetStatus,
    @ColumnInfo(name = "bodyweight_mode")
    val bodyweightMode: BodyweightMode?,
    @ColumnInfo(name = "weight_mg")
    val weightMg: Long?,
    @ColumnInfo(name = "reps")
    val reps: Int?,
    @ColumnInfo(name = "duration_seconds")
    val durationSeconds: Int?,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
)
