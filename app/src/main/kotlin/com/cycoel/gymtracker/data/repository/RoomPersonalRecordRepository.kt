package com.cycoel.gymtracker.data.repository

import com.cycoel.gymtracker.data.local.dao.PersonalRecordDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomPersonalRecordRepository @Inject constructor(
    private val personalRecordDao: PersonalRecordDao,
    private val transactionRunner: DatabaseTransactionRunner,
) : PersonalRecordRepository {

    override fun observeAll(): Flow<List<PersonalRecordProjection>> =
        personalRecordDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeForExercise(exerciseId: String): Flow<List<PersonalRecordProjection>> =
        personalRecordDao.observeForExercise(exerciseId).map { list -> list.map { it.toDomain() } }

    override suspend fun getForExercise(exerciseId: String): List<PersonalRecordProjection> =
        personalRecordDao.getForExercise(exerciseId).map { it.toDomain() }

    override suspend fun getByExerciseAndType(
        exerciseId: String,
        recordType: PersonalRecordType,
    ): PersonalRecordProjection? =
        personalRecordDao.getByExerciseAndType(exerciseId, recordType)?.toDomain()

    override suspend fun replaceForExercise(
        exerciseId: String,
        projections: List<PersonalRecordProjection>,
    ) {
        transactionRunner.runInTransaction {
            personalRecordDao.deleteForExercise(exerciseId)
            if (projections.isNotEmpty()) {
                personalRecordDao.upsertAll(projections.map { it.toEntity() })
            }
        }
    }

    override suspend fun replaceAll(projections: List<PersonalRecordProjection>) {
        transactionRunner.runInTransaction {
            personalRecordDao.deleteAll()
            if (projections.isNotEmpty()) {
                personalRecordDao.upsertAll(projections.map { it.toEntity() })
            }
        }
    }

    override suspend fun clearAll() {
        personalRecordDao.deleteAll()
    }
}
