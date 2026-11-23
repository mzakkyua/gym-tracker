package com.cycoel.gymtracker.data.repository

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.validation.NameNormalizer
import com.cycoel.gymtracker.data.local.dao.ExerciseDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomExerciseRepository @Inject constructor(
    private val exerciseDao: ExerciseDao,
    private val transactionRunner: DatabaseTransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: ClockProvider,
) : ExerciseRepository {

    override fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<Exercise>> =
        exerciseDao.observeByLifecycle(lifecycle).map { list -> list.map { it.toDomain() } }

    override fun observeActiveAndArchived(): Flow<List<Exercise>> =
        exerciseDao.observeActiveAndArchived().map { list -> list.map { it.toDomain() } }

    override suspend fun getById(id: String): Exercise? =
        exerciseDao.getWithCategoriesById(id)?.toDomain()

    override suspend fun isNameReserved(
        normalizedName: String,
        excludeExerciseId: String?,
    ): Boolean = exerciseDao.countReservedName(normalizedName, excludeExerciseId) > 0

    override suspend fun create(
        name: String,
        type: ExerciseType,
        categoryIds: List<String>,
    ): Exercise {
        val displayName = NameNormalizer.sanitizeDisplayName(name)
        val normalizedName = NameNormalizer.normalizeForUniqueness(name)
        require(displayName.isNotEmpty()) { "Exercise name must not be blank." }

        return transactionRunner.runInTransaction {
            require(!isNameReserved(normalizedName)) {
                "An exercise with the normalized name '$normalizedName' already exists or is reserved."
            }

            val now = clock.nowEpochMs()
            val id = idGenerator.nextId()
            val entity = ExerciseEntity(
                id = id,
                name = displayName,
                normalizedName = normalizedName,
                reservedNormalizedName = normalizedName,
                type = type,
                lifecycle = EntityLifecycle.ACTIVE,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                deletedAtEpochMs = null,
            )
            exerciseDao.insert(entity)

            val distinctCategoryIds = categoryIds.distinct()
            if (distinctCategoryIds.isNotEmpty()) {
                exerciseDao.insertCategoryCrossRefs(
                    distinctCategoryIds.map { categoryId ->
                        ExerciseCategoryCrossRef(exerciseId = id, categoryId = categoryId)
                    },
                )
            }

            requireNotNull(exerciseDao.getWithCategoriesById(id)).toDomain()
        }
    }

    override suspend fun update(
        id: String,
        name: String,
        type: ExerciseType,
        categoryIds: List<String>,
    ): Exercise {
        val displayName = NameNormalizer.sanitizeDisplayName(name)
        val normalizedName = NameNormalizer.normalizeForUniqueness(name)
        require(displayName.isNotEmpty()) { "Exercise name must not be blank." }

        return transactionRunner.runInTransaction {
            val existing = requireNotNull(exerciseDao.getById(id)) {
                "Exercise '$id' does not exist."
            }
            require(existing.lifecycle != EntityLifecycle.DELETED) {
                "Deleted exercise tombstones cannot be edited."
            }
            require(!isNameReserved(normalizedName, excludeExerciseId = id)) {
                "An exercise with the normalized name '$normalizedName' already exists or is reserved."
            }

            val updated = existing.copy(
                name = displayName,
                normalizedName = normalizedName,
                reservedNormalizedName = normalizedName,
                type = type,
                updatedAtEpochMs = clock.nowEpochMs(),
            )
            exerciseDao.update(updated)

            exerciseDao.clearCategoriesForExercise(id)
            val distinctCategoryIds = categoryIds.distinct()
            if (distinctCategoryIds.isNotEmpty()) {
                exerciseDao.insertCategoryCrossRefs(
                    distinctCategoryIds.map { categoryId ->
                        ExerciseCategoryCrossRef(exerciseId = id, categoryId = categoryId)
                    },
                )
            }

            requireNotNull(exerciseDao.getWithCategoriesById(id)).toDomain()
        }
    }

    override suspend fun archive(id: String) {
        transactionRunner.runInTransaction {
            val existing = requireNotNull(exerciseDao.getById(id)) {
                "Exercise '$id' does not exist."
            }
            require(existing.lifecycle != EntityLifecycle.DELETED) {
                "Deleted exercise tombstones cannot be archived."
            }
            if (existing.lifecycle == EntityLifecycle.ARCHIVED) return@runInTransaction

            // Archived exercise retains its reserved normalized name (PRD §5.1).
            exerciseDao.update(
                existing.copy(
                    lifecycle = EntityLifecycle.ARCHIVED,
                    reservedNormalizedName = existing.normalizedName,
                    updatedAtEpochMs = clock.nowEpochMs(),
                ),
            )
        }
    }

    override suspend fun restore(id: String) {
        transactionRunner.runInTransaction {
            val existing = requireNotNull(exerciseDao.getById(id)) {
                "Exercise '$id' does not exist."
            }
            require(existing.lifecycle == EntityLifecycle.ARCHIVED) {
                "Only archived exercises can be restored."
            }
            exerciseDao.update(
                existing.copy(
                    lifecycle = EntityLifecycle.ACTIVE,
                    reservedNormalizedName = existing.normalizedName,
                    updatedAtEpochMs = clock.nowEpochMs(),
                ),
            )
        }
    }

    override suspend fun deletePermanently(id: String) {
        transactionRunner.runInTransaction {
            val existing = exerciseDao.getById(id) ?: return@runInTransaction

            // Remove category associations regardless of tombstone vs hard delete.
            exerciseDao.clearCategoriesForExercise(id)

            val activeOrArchivedPlanRefs = exerciseDao.countActiveOrArchivedPlanReferences(id)
            val allPlanRefs = exerciseDao.countAllPlanReferences(id)
            val sessionRefs = exerciseDao.countSessionReferences(id)

            if (allPlanRefs > 0 || sessionRefs > 0) {
                // Keep tombstone so Plan references and WorkoutSession history remain intact.
                // Reserve the name only while referenced by at least one active or archived Plan (PRD §5.1).
                val now = clock.nowEpochMs()
                exerciseDao.update(
                    existing.copy(
                        lifecycle = EntityLifecycle.DELETED,
                        reservedNormalizedName = if (activeOrArchivedPlanRefs > 0) existing.normalizedName else null,
                        updatedAtEpochMs = now,
                        deletedAtEpochMs = existing.deletedAtEpochMs ?: now,
                    ),
                )
            } else {
                // No Plan or History references exist; safe to remove row (UUID is never reused).
                exerciseDao.deleteById(id)
            }
        }
    }

    override suspend fun releaseUnreferencedTombstoneName(exerciseId: String) {
        transactionRunner.runInTransaction {
            val existing = exerciseDao.getById(exerciseId) ?: return@runInTransaction
            if (existing.lifecycle != EntityLifecycle.DELETED) return@runInTransaction

            val activeOrArchivedPlanRefs = exerciseDao.countActiveOrArchivedPlanReferences(exerciseId)
            if (activeOrArchivedPlanRefs == 0) {
                exerciseDao.clearReservedNameIfDeleted(
                    exerciseId = exerciseId,
                    updatedAtEpochMs = clock.nowEpochMs(),
                )
            }
        }
    }
}
