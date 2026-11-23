package com.cycoel.gymtracker.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType

@Entity(
    tableName = "exercises",
    indices = [
        Index(value = ["normalized_name"]),
        Index(value = ["reserved_normalized_name"], unique = true),
        Index(value = ["lifecycle"]),
    ],
)
data class ExerciseEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "normalized_name")
    val normalizedName: String,
    /**
     * Enforces normalized uniqueness at the SQLite constraint level:
     * - Non-null (= normalizedName) for ACTIVE, ARCHIVED, and DELETED tombstones still referenced by any active/archived Plan.
     * - Null for DELETED tombstones no longer referenced by any active/archived Plan, allowing name reuse without reusing the old ID.
     */
    @ColumnInfo(name = "reserved_normalized_name")
    val reservedNormalizedName: String?,
    @ColumnInfo(name = "type")
    val type: ExerciseType,
    @ColumnInfo(name = "lifecycle")
    val lifecycle: EntityLifecycle,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
    @ColumnInfo(name = "deleted_at_epoch_ms")
    val deletedAtEpochMs: Long? = null,
)
