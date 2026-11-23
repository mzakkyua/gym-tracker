package com.cycoel.gymtracker.domain.repository

import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for Personal Record projections (PRD §5.13; TA §4.10).
 * Projections are derived caches rebuilt atomically when sessions are saved, edited, or deleted.
 */
interface PersonalRecordRepository {
    fun observeAll(): Flow<List<PersonalRecordProjection>>
    fun observeForExercise(exerciseId: String): Flow<List<PersonalRecordProjection>>
    suspend fun getForExercise(exerciseId: String): List<PersonalRecordProjection>
    suspend fun getByExerciseAndType(
        exerciseId: String,
        recordType: PersonalRecordType,
    ): PersonalRecordProjection?

    suspend fun replaceForExercise(
        exerciseId: String,
        projections: List<PersonalRecordProjection>,
    )

    suspend fun replaceAll(projections: List<PersonalRecordProjection>)
    suspend fun clearAll()
}
