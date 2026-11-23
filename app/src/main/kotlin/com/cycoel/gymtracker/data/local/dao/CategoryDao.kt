package com.cycoel.gymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories ORDER BY normalized_name ASC")
    fun observeAlphabetical(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sort_order ASC, normalized_name ASC")
    fun observeCustomOrder(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM categories")
    suspend fun getMaxSortOrder(): Int

    @Query(
        """
        SELECT COUNT(*) FROM categories
        WHERE normalized_name = :normalizedName
          AND (:excludeCategoryId IS NULL OR id != :excludeCategoryId)
        """,
    )
    suspend fun countByNormalizedName(normalizedName: String, excludeCategoryId: String?): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CategoryEntity)

    @Update
    suspend fun update(entity: CategoryEntity)

    @Query("UPDATE categories SET sort_order = :sortOrder, updated_at_epoch_ms = :updatedAtEpochMs WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int, updatedAtEpochMs: Long)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)
}
