package com.cycoel.gymtracker.domain.history

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import javax.inject.Inject

/**
 * Permanently deletes a saved [com.cycoel.gymtracker.domain.model.WorkoutSession] and atomically
 * recalculates Personal Record projections for all affected exercises (PRD §5.9, §5.13; TA §5, §6).
 *
 * Master Plans, Exercises, and Categories are never deleted.
 */
class DeleteWorkoutSessionUseCase @Inject constructor(
    private val transactionRunner: DatabaseTransactionRunner,
    private val workoutSessionRepository: WorkoutSessionRepository,
    private val personalRecordRepository: PersonalRecordRepository,
    private val idGenerator: IdGenerator,
) {
    suspend operator fun invoke(sessionId: String): Boolean {
        return transactionRunner.runInTransaction {
            val existing = workoutSessionRepository.getById(sessionId) ?: return@runInTransaction false
            val affectedExerciseIds = existing.exercises.mapNotNull { it.exerciseId }.toSet()

            workoutSessionRepository.deleteSession(sessionId)

            if (affectedExerciseIds.isNotEmpty()) {
                val remainingSessions = workoutSessionRepository.getAll()
                val rebuilt = PersonalRecordCalculator.rebuildAll(
                    sessions = remainingSessions,
                    idGenerator = idGenerator,
                    targetExerciseIds = affectedExerciseIds,
                )
                affectedExerciseIds.forEach { exerciseId ->
                    personalRecordRepository.replaceForExercise(
                        exerciseId = exerciseId,
                        projections = rebuilt.projectionsByExercise[exerciseId].orEmpty(),
                    )
                }
            }
            true
        }
    }
}
