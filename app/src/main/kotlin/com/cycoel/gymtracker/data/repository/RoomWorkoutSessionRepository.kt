package com.cycoel.gymtracker.data.repository

import com.cycoel.gymtracker.data.local.dao.WorkoutSessionDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomWorkoutSessionRepository @Inject constructor(
    private val workoutSessionDao: WorkoutSessionDao,
    private val transactionRunner: DatabaseTransactionRunner,
) : WorkoutSessionRepository {

    override fun observeAll(): Flow<List<WorkoutSession>> =
        workoutSessionDao.observeAllWithDetails().map { list -> list.map { it.toDomain() } }

    override suspend fun getAll(): List<WorkoutSession> =
        workoutSessionDao.getAllWithDetails().map { it.toDomain() }

    override fun observeById(sessionId: String): Flow<WorkoutSession?> =
        workoutSessionDao.observeWithDetailsById(sessionId).map { it?.toDomain() }

    override suspend fun getById(sessionId: String): WorkoutSession? =
        workoutSessionDao.getWithDetailsById(sessionId)?.toDomain()

    override suspend fun getPreviousPerformanceByExerciseIds(
        exerciseIds: List<String>,
    ): Map<String, WorkoutSessionExercise> {
        val distinctIds = exerciseIds.distinct()
        if (distinctIds.isEmpty()) return emptyMap()
        val history = workoutSessionDao.getCompletedExerciseHistoryByExerciseIds(distinctIds)
        val result = LinkedHashMap<String, WorkoutSessionExercise>()
        for (item in history) {
            val exId = item.sessionExercise.exerciseId ?: continue
            if (exId in result) continue
            if (item.sets.isNotEmpty()) {
                result[exId] = item.toDomain()
            }
        }
        return result
    }

    override suspend fun saveSession(session: WorkoutSession) {
        transactionRunner.runInTransaction {
            workoutSessionDao.insertSession(session.toEntity())
            val exerciseEntities = session.exercises.map { it.toEntity() }
            if (exerciseEntities.isNotEmpty()) {
                workoutSessionDao.insertSessionExercises(exerciseEntities)
            }
            val setEntities = session.exercises.flatMap { exercise ->
                exercise.sets.map { it.toEntity() }
            }
            if (setEntities.isNotEmpty()) {
                workoutSessionDao.insertSets(setEntities)
            }
        }
    }

    override suspend fun updateSession(session: WorkoutSession) {
        transactionRunner.runInTransaction {
            val existing = requireNotNull(workoutSessionDao.getWithDetailsById(session.id)) {
                "Workout session '${session.id}' does not exist."
            }
            // PRD §5.9 Limited History Editing: plan snapshot and exercise structure are immutable.
            val existingExerciseIds = existing.exercises.map { it.sessionExercise.id }.toSet()
            val updatedExerciseIds = session.exercises.map { it.id }.toSet()
            require(existingExerciseIds == updatedExerciseIds) {
                "Cannot add, remove, or replace exercises when editing a saved workout session."
            }

            workoutSessionDao.updateSession(
                existing.session.copy(
                    startedAtEpochMs = session.startedAtEpochMs,
                    endedAtEpochMs = session.endedAtEpochMs,
                    activeDurationSeconds = session.activeDurationSeconds,
                    timezoneId = session.timezoneId,
                    utcOffsetSeconds = session.utcOffsetSeconds,
                    note = session.note,
                ),
            )

            val existingById = existing.exercises.associateBy { it.sessionExercise.id }
            session.exercises.forEach { updatedExercise ->
                val existingExercise = requireNotNull(existingById[updatedExercise.id]).sessionExercise
                workoutSessionDao.updateSessionExercise(
                    existingExercise.copy(
                        status = updatedExercise.status,
                    ),
                )
                workoutSessionDao.deleteSetsForSessionExercise(updatedExercise.id)
                if (updatedExercise.sets.isNotEmpty()) {
                    workoutSessionDao.insertSets(updatedExercise.sets.map { it.toEntity() })
                }
            }
        }
    }

    override suspend fun deleteSession(sessionId: String) {
        workoutSessionDao.deleteSessionById(sessionId)
    }
}
