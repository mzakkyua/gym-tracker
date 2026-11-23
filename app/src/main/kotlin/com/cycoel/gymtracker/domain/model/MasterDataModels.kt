package com.cycoel.gymtracker.domain.model

data class Exercise(
    val id: String,
    val name: String,
    val normalizedName: String,
    val type: ExerciseType,
    val lifecycle: EntityLifecycle,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
    val categoryIds: List<String> = emptyList(),
)

data class Category(
    val id: String,
    val name: String,
    val normalizedName: String,
    val sortOrder: Int,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
