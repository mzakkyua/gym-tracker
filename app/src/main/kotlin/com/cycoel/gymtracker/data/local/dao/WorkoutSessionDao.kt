package com.cycoel.gymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseWithSets
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionWithDetails
import com.cycoel.gymtracker.data.local.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSessionDao {

    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY started_at_epoch_ms DESC")
    fun observeAllWithDetails(): Flow<List<WorkoutSessionWithDetails>>

    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY started_at_epoch_ms ASC, saved_at_epoch_ms ASC, id ASC")
    suspend fun getAllWithDetails(): List<WorkoutSessionWithDetails>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    fun observeWithDetailsById(sessionId: String): Flow<WorkoutSessionWithDetails?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getWithDetailsById(sessionId: String): WorkoutSessionWithDetails?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(entity: WorkoutSessionEntity)

    @Update
    suspend fun updateSession(entity: WorkoutSessionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSessionExercises(entities: List<WorkoutSessionExerciseEntity>)

    @Update
    suspend fun updateSessionExercise(entity: WorkoutSessionExerciseEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSets(entities: List<WorkoutSetEntity>)

    @Query("DELETE FROM workout_sets WHERE session_exercise_id = :sessionExerciseId")
    suspend fun deleteSetsForSessionExercise(sessionExerciseId: String)

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: String)

    @Transaction
    @Query(
        """
        SELECT wse.* FROM workout_session_exercises wse
        INNER JOIN workout_sessions ws ON ws.id = wse.session_id
        WHERE wse.exercise_id IN (:exerciseIds)
          AND wse.status = 'COMPLETED'
        ORDER BY ws.started_at_epoch_ms DESC, ws.saved_at_epoch_ms DESC
        """,
    )
    suspend fun getCompletedExerciseHistoryByExerciseIds(
        exerciseIds: List<String>,
    ): List<WorkoutSessionExerciseWithSets>
}
