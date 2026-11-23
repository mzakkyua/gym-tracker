package com.cycoel.gymtracker.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState

/**
 * Single-row local active workout draft (PRD §4.1, §5.7; TA §4.9).
 * Fixed primary key [SINGLETON_ID] enforces at most one active draft at the SQLite level.
 * Uses snapshot columns without FK constraints to master Plan/Exercise tables so edits or deletions
 * to master data cannot mutate or fail an active draft.
 */
@Entity(tableName = "active_workout_draft")
data class ActiveWorkoutDraftEntity(
    @PrimaryKey
    @ColumnInfo(name = "singleton_id")
    val singletonId: Int = SINGLETON_ID,
    @ColumnInfo(name = "draft_uuid")
    val draftUuid: String,
    @ColumnInfo(name = "plan_id")
    val planId: String?,
    @ColumnInfo(name = "plan_name_snapshot")
    val planNameSnapshot: String,
    @ColumnInfo(name = "started_at_epoch_ms")
    val startedAtEpochMs: Long,
    @ColumnInfo(name = "timezone_id")
    val timezoneId: String,
    @ColumnInfo(name = "utc_offset_seconds")
    val utcOffsetSeconds: Int,
    @ColumnInfo(name = "active_duration_seconds")
    val activeDurationSeconds: Long,
    @ColumnInfo(name = "active_segment_started_at_epoch_ms")
    val activeSegmentStartedAtEpochMs: Long?,
    @ColumnInfo(name = "note")
    val note: String,
    @ColumnInfo(name = "workout_state")
    val workoutState: WorkoutDraftState,
    @ColumnInfo(name = "timer_status")
    val timerStatus: RestTimerStatus,
    @ColumnInfo(name = "timer_duration_seconds")
    val timerDurationSeconds: Int,
    @ColumnInfo(name = "timer_started_at_epoch_ms")
    val timerStartedAtEpochMs: Long?,
    @ColumnInfo(name = "timer_due_at_epoch_ms")
    val timerDueAtEpochMs: Long?,
    @ColumnInfo(name = "timer_remaining_seconds_at_pause")
    val timerRemainingSecondsAtPause: Int?,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Entity(
    tableName = "active_draft_exercises",
    indices = [
        Index(value = ["draft_singleton_id"]),
        Index(value = ["draft_singleton_id", "position"], unique = true),
    ],
    foreignKeys = [
        ForeignKey(
            entity = ActiveWorkoutDraftEntity::class,
            parentColumns = ["singleton_id"],
            childColumns = ["draft_singleton_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ActiveDraftExerciseEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "draft_singleton_id")
    val draftSingletonId: Int = ActiveWorkoutDraftEntity.SINGLETON_ID,
    @ColumnInfo(name = "exercise_id")
    val exerciseId: String?,
    @ColumnInfo(name = "exercise_name_snapshot")
    val exerciseNameSnapshot: String,
    @ColumnInfo(name = "exercise_type_snapshot")
    val exerciseTypeSnapshot: ExerciseType,
    @ColumnInfo(name = "position")
    val position: Int,
)

@Entity(
    tableName = "active_draft_sets",
    indices = [
        Index(value = ["draft_exercise_id"]),
        Index(value = ["draft_exercise_id", "position"], unique = true),
    ],
    foreignKeys = [
        ForeignKey(
            entity = ActiveDraftExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["draft_exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ActiveDraftSetEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "draft_exercise_id")
    val draftExerciseId: String,
    @ColumnInfo(name = "position")
    val position: Int,
    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean,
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
