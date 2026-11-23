package com.cycoel.gymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.cycoel.gymtracker.data.local.entity.ActiveDraftExerciseEntity
import com.cycoel.gymtracker.data.local.entity.ActiveDraftSetEntity
import com.cycoel.gymtracker.data.local.entity.ActiveDraftWithDetails
import com.cycoel.gymtracker.data.local.entity.ActiveWorkoutDraftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ActiveDraftDao {

    @Transaction
    @Query("SELECT * FROM active_workout_draft WHERE singleton_id = :singletonId LIMIT 1")
    fun observeActiveDraft(singletonId: Int = ActiveWorkoutDraftEntity.SINGLETON_ID): Flow<ActiveDraftWithDetails?>

    @Transaction
    @Query("SELECT * FROM active_workout_draft WHERE singleton_id = :singletonId LIMIT 1")
    suspend fun getActiveDraft(singletonId: Int = ActiveWorkoutDraftEntity.SINGLETON_ID): ActiveDraftWithDetails?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(entity: ActiveWorkoutDraftEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDraftExercises(entities: List<ActiveDraftExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDraftSets(entities: List<ActiveDraftSetEntity>)

    @Query("DELETE FROM active_workout_draft")
    suspend fun clearAllDrafts()
}
