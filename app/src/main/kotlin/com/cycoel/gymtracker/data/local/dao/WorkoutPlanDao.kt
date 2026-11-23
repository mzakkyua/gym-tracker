package com.cycoel.gymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanWithExercises
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutPlanDao {

    @Transaction
    @Query("SELECT * FROM workout_plans WHERE lifecycle = :lifecycle ORDER BY updated_at_epoch_ms DESC, created_at_epoch_ms DESC")
    fun observeByLifecycle(lifecycle: EntityLifecycle): Flow<List<WorkoutPlanWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_plans WHERE lifecycle != 'DELETED' ORDER BY updated_at_epoch_ms DESC, created_at_epoch_ms DESC")
    fun observeActiveAndArchived(): Flow<List<WorkoutPlanWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_plans WHERE id = :id LIMIT 1")
    suspend fun getWithExercisesById(id: String): WorkoutPlanWithExercises?

    @Query("SELECT * FROM workout_plans WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WorkoutPlanEntity?

    @Query("SELECT exercise_id FROM workout_plan_exercises WHERE plan_id = :planId ORDER BY position ASC")
    suspend fun getExerciseIdsForPlan(planId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlan(entity: WorkoutPlanEntity)

    @Update
    suspend fun updatePlan(entity: WorkoutPlanEntity)

    @Query("DELETE FROM workout_plans WHERE id = :id")
    suspend fun deletePlanById(id: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlanExercises(items: List<WorkoutPlanExerciseEntity>)

    @Query("DELETE FROM workout_plan_exercises WHERE plan_id = :planId")
    suspend fun clearPlanExercises(planId: String)
}
