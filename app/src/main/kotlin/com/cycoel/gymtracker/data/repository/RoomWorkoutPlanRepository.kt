package com.cycoel.gymtracker.data.repository

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.validation.NameNormalizer
import com.cycoel.gymtracker.data.local.dao.ExerciseDao
import com.cycoel.gymtracker.data.local.dao.WorkoutPlanDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.domain.repository.WorkoutPlanRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomWorkoutPlanRepository @Inject constructor(
    private val workoutPlanDao: WorkoutPlanDao,
    private val exerciseDao: ExerciseDao,
    private val transactionRunner: DatabaseTransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: ClockProvider,
) : WorkoutPlanRepository {

    override fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<WorkoutPlan>> =
        workoutPlanDao.observeByLifecycle(lifecycle).map { list -> list.map { it.toDomain() } }

    override fun observeActiveAndArchived(): Flow<List<WorkoutPlan>> =
        workoutPlanDao.observeActiveAndArchived().map { list -> list.map { it.toDomain() } }

    override suspend fun getById(id: String): WorkoutPlan? =
        workoutPlanDao.getWithExercisesById(id)?.toDomain()

    override suspend fun create(name: String, orderedExerciseIds: List<String>): WorkoutPlan {
        val displayName = NameNormalizer.sanitizeDisplayName(name)
        require(displayName.isNotEmpty()) { "Workout plan name must not be blank." }
        require(orderedExerciseIds.isNotEmpty()) { "Workout plan must contain at least one exercise." }
        require(orderedExerciseIds.distinct().size == orderedExerciseIds.size) {
            "An exercise cannot appear more than once in the same workout plan."
        }

        return transactionRunner.runInTransaction {
            val exercises = exerciseDao.getByIds(orderedExerciseIds).associateBy { it.id }
            orderedExerciseIds.forEach { exerciseId ->
                val exercise = requireNotNull(exercises[exerciseId]) {
                    "Exercise '$exerciseId' does not exist."
                }
                require(exercise.lifecycle == EntityLifecycle.ACTIVE) {
                    "Only active exercises can be added to a new workout plan (exercise '$exerciseId' is ${exercise.lifecycle})."
                }
            }

            val now = clock.nowEpochMs()
            val planId = idGenerator.nextId()
            workoutPlanDao.insertPlan(
                WorkoutPlanEntity(
                    id = planId,
                    name = displayName,
                    lifecycle = EntityLifecycle.ACTIVE,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    deletedAtEpochMs = null,
                ),
            )
            workoutPlanDao.insertPlanExercises(
                orderedExerciseIds.mapIndexed { index, exerciseId ->
                    WorkoutPlanExerciseEntity(
                        id = idGenerator.nextId(),
                        planId = planId,
                        exerciseId = exerciseId,
                        position = index,
                        createdAtEpochMs = now,
                    )
                },
            )

            requireNotNull(workoutPlanDao.getWithExercisesById(planId)).toDomain()
        }
    }

    override suspend fun update(
        id: String,
        name: String,
        orderedExerciseIds: List<String>,
    ): WorkoutPlan {
        val displayName = NameNormalizer.sanitizeDisplayName(name)
        require(displayName.isNotEmpty()) { "Workout plan name must not be blank." }
        require(orderedExerciseIds.isNotEmpty()) { "Workout plan must contain at least one exercise." }
        require(orderedExerciseIds.distinct().size == orderedExerciseIds.size) {
            "An exercise cannot appear more than once in the same workout plan."
        }

        return transactionRunner.runInTransaction {
            val existing = requireNotNull(workoutPlanDao.getById(id)) {
                "Workout plan '$id' does not exist."
            }
            require(existing.lifecycle != EntityLifecycle.DELETED) {
                "Deleted workout plans cannot be edited."
            }

            val previousExerciseIds = workoutPlanDao.getExerciseIdsForPlan(id).toSet()
            val exercises = exerciseDao.getByIds(orderedExerciseIds).associateBy { it.id }

            // PRD §5.1: archived/deleted exercises already in the plan may remain,
            // but cannot be newly added to a plan.
            orderedExerciseIds.forEach { exerciseId ->
                val exercise = requireNotNull(exercises[exerciseId]) {
                    "Exercise '$exerciseId' does not exist."
                }
                val isNewlyAdded = exerciseId !in previousExerciseIds
                if (isNewlyAdded) {
                    require(exercise.lifecycle == EntityLifecycle.ACTIVE) {
                        "Archived or deleted exercise '$exerciseId' cannot be added to a workout plan."
                    }
                }
            }

            val now = clock.nowEpochMs()
            workoutPlanDao.updatePlan(
                existing.copy(
                    name = displayName,
                    updatedAtEpochMs = now,
                ),
            )
            workoutPlanDao.clearPlanExercises(id)
            workoutPlanDao.insertPlanExercises(
                orderedExerciseIds.mapIndexed { index, exerciseId ->
                    WorkoutPlanExerciseEntity(
                        id = idGenerator.nextId(),
                        planId = id,
                        exerciseId = exerciseId,
                        position = index,
                        createdAtEpochMs = now,
                    )
                },
            )

            // Release reserved names on any deleted-exercise tombstones removed from this plan.
            val removedExerciseIds = previousExerciseIds - orderedExerciseIds.toSet()
            releaseTombstoneNamesIfUnreferenced(removedExerciseIds, now)

            requireNotNull(workoutPlanDao.getWithExercisesById(id)).toDomain()
        }
    }

    override suspend fun archive(id: String) {
        transactionRunner.runInTransaction {
            val existing = requireNotNull(workoutPlanDao.getById(id)) {
                "Workout plan '$id' does not exist."
            }
            require(existing.lifecycle != EntityLifecycle.DELETED) {
                "Deleted workout plans cannot be archived."
            }
            if (existing.lifecycle == EntityLifecycle.ARCHIVED) return@runInTransaction

            workoutPlanDao.updatePlan(
                existing.copy(
                    lifecycle = EntityLifecycle.ARCHIVED,
                    updatedAtEpochMs = clock.nowEpochMs(),
                ),
            )
        }
    }

    override suspend fun restore(id: String) {
        transactionRunner.runInTransaction {
            val existing = requireNotNull(workoutPlanDao.getById(id)) {
                "Workout plan '$id' does not exist."
            }
            require(existing.lifecycle == EntityLifecycle.ARCHIVED) {
                "Only archived workout plans can be restored."
            }
            workoutPlanDao.updatePlan(
                existing.copy(
                    lifecycle = EntityLifecycle.ACTIVE,
                    updatedAtEpochMs = clock.nowEpochMs(),
                ),
            )
        }
    }

    override suspend fun deletePermanently(id: String) {
        transactionRunner.runInTransaction {
            if (workoutPlanDao.getById(id) == null) return@runInTransaction

            val previouslyReferencedExerciseIds = workoutPlanDao.getExerciseIdsForPlan(id).toSet()
            // Deleting plan cascades workout_plan_exercises and sets workout_sessions.plan_id = NULL
            // while preserving plan_name_snapshot on all historical sessions (PRD §5.3).
            workoutPlanDao.deletePlanById(id)

            releaseTombstoneNamesIfUnreferenced(previouslyReferencedExerciseIds, clock.nowEpochMs())
        }
    }

    private suspend fun releaseTombstoneNamesIfUnreferenced(
        candidateExerciseIds: Set<String>,
        now: Long,
    ) {
        candidateExerciseIds.forEach { exerciseId ->
            val refs = exerciseDao.countActiveOrArchivedPlanReferences(exerciseId)
            if (refs == 0) {
                exerciseDao.clearReservedNameIfDeleted(
                    exerciseId = exerciseId,
                    updatedAtEpochMs = now,
                )
            }
        }
    }
}
