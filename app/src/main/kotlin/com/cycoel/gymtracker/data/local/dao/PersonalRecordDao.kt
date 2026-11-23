package com.cycoel.gymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalRecordDao {

    @Query("SELECT * FROM personal_record_projections ORDER BY achieved_at_epoch_ms DESC")
    fun observeAll(): Flow<List<PersonalRecordProjectionEntity>>

    @Query("SELECT * FROM personal_record_projections WHERE exercise_id = :exerciseId ORDER BY record_type ASC")
    fun observeForExercise(exerciseId: String): Flow<List<PersonalRecordProjectionEntity>>

    @Query("SELECT * FROM personal_record_projections WHERE exercise_id = :exerciseId ORDER BY record_type ASC")
    suspend fun getForExercise(exerciseId: String): List<PersonalRecordProjectionEntity>

    @Query(
        """
        SELECT * FROM personal_record_projections
        WHERE exercise_id = :exerciseId AND record_type = :recordType
        LIMIT 1
        """,
    )
    suspend fun getByExerciseAndType(
        exerciseId: String,
        recordType: PersonalRecordType,
    ): PersonalRecordProjectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PersonalRecordProjectionEntity>)

    @Query("DELETE FROM personal_record_projections WHERE exercise_id = :exerciseId")
    suspend fun deleteForExercise(exerciseId: String)

    @Query("DELETE FROM personal_record_projections")
    suspend fun deleteAll()
}
