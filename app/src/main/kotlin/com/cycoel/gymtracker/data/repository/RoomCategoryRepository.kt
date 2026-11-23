package com.cycoel.gymtracker.data.repository

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.validation.NameNormalizer
import com.cycoel.gymtracker.data.local.dao.CategoryDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.repository.CategoryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomCategoryRepository @Inject constructor(
    private val categoryDao: CategoryDao,
    private val transactionRunner: DatabaseTransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: ClockProvider,
) : CategoryRepository {

    override fun observeAll(sortMode: CategorySortMode): Flow<List<Category>> {
        val source = when (sortMode) {
            CategorySortMode.ALPHABETICAL -> categoryDao.observeAlphabetical()
            CategorySortMode.CUSTOM -> categoryDao.observeCustomOrder()
        }
        return source.map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getById(id: String): Category? = categoryDao.getById(id)?.toDomain()

    override suspend fun isNameTaken(
        normalizedName: String,
        excludeCategoryId: String?,
    ): Boolean = categoryDao.countByNormalizedName(normalizedName, excludeCategoryId) > 0

    override suspend fun create(name: String): Category {
        val displayName = NameNormalizer.sanitizeDisplayName(name)
        val normalizedName = NameNormalizer.normalizeForUniqueness(name)
        require(displayName.isNotEmpty()) { "Category name must not be blank." }

        return transactionRunner.runInTransaction {
            require(!isNameTaken(normalizedName)) {
                "A category with the normalized name '$normalizedName' already exists."
            }
            val now = clock.nowEpochMs()
            val nextSortOrder = categoryDao.getMaxSortOrder() + 1
            val entity = CategoryEntity(
                id = idGenerator.nextId(),
                name = displayName,
                normalizedName = normalizedName,
                sortOrder = nextSortOrder,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            categoryDao.insert(entity)
            entity.toDomain()
        }
    }

    override suspend fun rename(id: String, newName: String): Category {
        val displayName = NameNormalizer.sanitizeDisplayName(newName)
        val normalizedName = NameNormalizer.normalizeForUniqueness(newName)
        require(displayName.isNotEmpty()) { "Category name must not be blank." }

        return transactionRunner.runInTransaction {
            val existing = requireNotNull(categoryDao.getById(id)) {
                "Category '$id' does not exist."
            }
            require(!isNameTaken(normalizedName, excludeCategoryId = id)) {
                "A category with the normalized name '$normalizedName' already exists."
            }
            val updated = existing.copy(
                name = displayName,
                normalizedName = normalizedName,
                updatedAtEpochMs = clock.nowEpochMs(),
            )
            categoryDao.update(updated)
            updated.toDomain()
        }
    }

    override suspend fun updateCustomOrder(orderedCategoryIds: List<String>) {
        transactionRunner.runInTransaction {
            val now = clock.nowEpochMs()
            orderedCategoryIds.distinct().forEachIndexed { index, categoryId ->
                categoryDao.updateSortOrder(
                    id = categoryId,
                    sortOrder = index,
                    updatedAtEpochMs = now,
                )
            }
        }
    }

    override suspend fun delete(id: String) {
        categoryDao.deleteById(id)
    }
}
