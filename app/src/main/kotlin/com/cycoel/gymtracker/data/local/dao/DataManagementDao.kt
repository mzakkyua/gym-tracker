package com.cycoel.gymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSetEntity

/**
 * Raw persistence DAO dedicated to Milestone 6 Data Management operations:
 * full permanent-table snapshot reads (including archived & DELETED tombstones),
 * FK-ordered atomic Replace All restore, Reset All Data, and post-restore draft FK safety checks.
 */
@Dao
interface DataManagementDao {

    // ── Full Raw Table Reads (9 permanent tables; excludes active_draft_*) ───

    @Query("SELECT * FROM categories ORDER BY sort_order ASC, id ASC")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Query("SELECT * FROM exercises ORDER BY created_at_epoch_ms ASC, id ASC")
    suspend fun getAllExercises(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise_categories ORDER BY exercise_id ASC, category_id ASC")
    suspend fun getAllExerciseCategories(): List<ExerciseCategoryCrossRef>

    @Query("SELECT * FROM workout_plans ORDER BY created_at_epoch_ms ASC, id ASC")
    suspend fun getAllWorkoutPlans(): List<WorkoutPlanEntity>

    @Query("SELECT * FROM workout_plan_exercises ORDER BY plan_id ASC, position ASC, id ASC")
    suspend fun getAllWorkoutPlanExercises(): List<WorkoutPlanExerciseEntity>

    @Query("SELECT * FROM workout_sessions ORDER BY started_at_epoch_ms ASC, id ASC")
    suspend fun getAllWorkoutSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_session_exercises ORDER BY session_id ASC, position ASC, id ASC")
    suspend fun getAllWorkoutSessionExercises(): List<WorkoutSessionExerciseEntity>

    @Query("SELECT * FROM workout_sets ORDER BY session_exercise_id ASC, position ASC, id ASC")
    suspend fun getAllWorkoutSets(): List<WorkoutSetEntity>

    @Query("SELECT * FROM personal_record_projections ORDER BY exercise_id ASC, record_type ASC, id ASC")
    suspend fun getAllPersonalRecords(): List<PersonalRecordProjectionEntity>

    // ── Post-Restore Draft FK Safety Checks ──────────────────────────────────

    @Query("SELECT EXISTS(SELECT 1 FROM workout_plans WHERE id = :planId)")
    suspend fun planExists(planId: String): Boolean

    @Query("SELECT id FROM exercises WHERE id IN (:exerciseIds)")
    suspend fun existingExerciseIds(exerciseIds: List<String>): List<String>

    // ── Bulk Deletes (call strictly child -> parent inside a transaction!) ───

    @Query("DELETE FROM personal_record_projections")
    suspend fun deleteAllPersonalRecords()

    @Query("DELETE FROM workout_sets")
    suspend fun deleteAllWorkoutSets()

    @Query("DELETE FROM workout_session_exercises")
    suspend fun deleteAllWorkoutSessionExercises()

    @Query("DELETE FROM workout_sessions")
    suspend fun deleteAllWorkoutSessions()

    @Query("DELETE FROM workout_plan_exercises")
    suspend fun deleteAllWorkoutPlanExercises()

    @Query("DELETE FROM workout_plans")
    suspend fun deleteAllWorkoutPlans()

    @Query("DELETE FROM exercise_categories")
    suspend fun deleteAllExerciseCategories()

    @Query("DELETE FROM exercises")
    suspend fun deleteAllExercises()

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()

    @Query("DELETE FROM active_workout_draft")
    suspend fun deleteAllActiveDrafts()

    // ── Bulk Inserts (call strictly parent -> child inside a transaction!) ───

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategories(items: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExercises(items: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExerciseCategories(items: List<ExerciseCategoryCrossRef>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkoutPlans(items: List<WorkoutPlanEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkoutPlanExercises(items: List<WorkoutPlanExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkoutSessions(items: List<WorkoutSessionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkoutSessionExercises(items: List<WorkoutSessionExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkoutSets(items: List<WorkoutSetEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPersonalRecords(items: List<PersonalRecordProjectionEntity>)
}
