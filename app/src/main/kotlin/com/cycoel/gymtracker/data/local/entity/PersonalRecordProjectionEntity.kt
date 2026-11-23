package com.cycoel.gymtracker.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cycoel.gymtracker.domain.model.PersonalRecordType

@Entity(
    tableName = "personal_record_projections",
    indices = [
        Index(value = ["exercise_id", "record_type"], unique = true),
        Index(value = ["exercise_id"]),
        Index(value = ["source_session_id"]),
        Index(value = ["source_session_exercise_id"]),
        Index(value = ["source_set_id"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = WorkoutSessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_session_exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = WorkoutSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_set_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class PersonalRecordProjectionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "exercise_id")
    val exerciseId: String,
    @ColumnInfo(name = "record_type")
    val recordType: PersonalRecordType,
    @ColumnInfo(name = "value_canonical")
    val valueCanonical: Long,
    @ColumnInfo(name = "source_session_id")
    val sourceSessionId: String,
    @ColumnInfo(name = "source_session_exercise_id")
    val sourceSessionExerciseId: String,
    @ColumnInfo(name = "source_set_id")
    val sourceSetId: String?,
    @ColumnInfo(name = "achieved_at_epoch_ms")
    val achievedAtEpochMs: Long,
)
