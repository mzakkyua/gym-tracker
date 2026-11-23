package com.cycoel.gymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseWithCategories
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Transaction
    @Query("SELECT * FROM exercises WHERE lifecycle = :lifecycle ORDER BY normalized_name ASC")
    fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<ExerciseWithCategories>>

    @Transaction
    @Query("SELECT * FROM exercises WHERE lifecycle != 'DELETED' ORDER BY normalized_name ASC")
    fun observeActiveAndArchived(): Flow<List<ExerciseWithCategories>>

    @Transaction
    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun getWithCategoriesById(id: String): ExerciseWithCategories?

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<ExerciseEntity>

    @Query(
        """
        SELECT COUNT(*) FROM exercises
        WHERE reserved_normalized_name = :normalizedName
          AND (:excludeExerciseId IS NULL OR id != :excludeExerciseId)
        """,
    )
    suspend fun countReservedName(normalizedName: String, excludeExerciseId: String?): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ExerciseEntity)

    @Update
    suspend fun update(entity: ExerciseEntity)

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryCrossRefs(refs: List<ExerciseCategoryCrossRef>)

    @Query("DELETE FROM exercise_categories WHERE exercise_id = :exerciseId")
    suspend fun clearCategoriesForExercise(exerciseId: String)

    /**
     * Counts references to this exercise in non-deleted plans (ACTIVE or ARCHIVED).
     * Per PRD §5.1, references in both active and archived plans reserve the exercise name.
     */
    @Query(
        """
        SELECT COUNT(*) FROM workout_plan_exercises wpe
        INNER JOIN workout_plans wp ON wp.id = wpe.plan_id
        WHERE wpe.exercise_id = :exerciseId
          AND wp.lifecycle != 'DELETED'
        """,
    )
    suspend fun countActiveOrArchivedPlanReferences(exerciseId: String): Int

    @Query("SELECT COUNT(*) FROM workout_plan_exercises WHERE exercise_id = :exerciseId")
    suspend fun countAllPlanReferences(exerciseId: String): Int

    @Query("SELECT COUNT(*) FROM workout_session_exercises WHERE exercise_id = :exerciseId")
    suspend fun countSessionReferences(exerciseId: String): Int

    @Query("UPDATE exercises SET reserved_normalized_name = NULL, updated_at_epoch_ms = :updatedAtEpochMs WHERE id = :exerciseId AND lifecycle = 'DELETED'")
    suspend fun clearReservedNameIfDeleted(exerciseId: String, updatedAtEpochMs: Long)
}
