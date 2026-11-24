package com.cycoel.gymtracker.domain.repository

import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import kotlinx.coroutines.flow.Flow

interface WorkoutSessionRepository {
    fun observeAll(): Flow<List<WorkoutSession>>
    suspend fun getAll(): List<WorkoutSession>
    fun observeById(sessionId: String): Flow<WorkoutSession?>
    suspend fun getById(sessionId: String): WorkoutSession?

    /**
     * Returns the most recent saved [WorkoutSessionExercise] containing valid sets for each
     * requested exerciseId (PRD §5.4: Previous Performance).
     */
    suspend fun getPreviousPerformanceByExerciseIds(
        exerciseIds: List<String>,
    ): Map<String, WorkoutSessionExercise>

    /**
     * Persists a complete WorkoutSession (with exercise snapshots and valid sets) atomically.
     */
    suspend fun saveSession(session: WorkoutSession)

    /**
     * Replaces a session's editable fields and sets atomically (used for limited history editing).
     */
    suspend fun updateSession(session: WorkoutSession)

    /**
     * Permanently deletes a workout session and its child exercises/sets without touching master data.
     */
    suspend fun deleteSession(sessionId: String)
}
