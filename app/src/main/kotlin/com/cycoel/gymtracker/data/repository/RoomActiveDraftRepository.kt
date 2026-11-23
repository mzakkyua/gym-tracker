package com.cycoel.gymtracker.data.repository

import com.cycoel.gymtracker.data.local.dao.ActiveDraftDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomActiveDraftRepository @Inject constructor(
    private val activeDraftDao: ActiveDraftDao,
    private val transactionRunner: DatabaseTransactionRunner,
) : ActiveDraftRepository {

    override fun observeActiveDraft(): Flow<ActiveWorkoutDraft?> =
        activeDraftDao.observeActiveDraft().map { it?.toDomain() }

    override suspend fun getActiveDraft(): ActiveWorkoutDraft? =
        activeDraftDao.getActiveDraft()?.toDomain()

    override suspend fun saveDraft(draft: ActiveWorkoutDraft) {
        transactionRunner.runInTransaction {
            activeDraftDao.clearAllDrafts()
            activeDraftDao.upsertDraft(draft.toEntity())
            val exerciseEntities = draft.exercises.map { it.toEntity() }
            if (exerciseEntities.isNotEmpty()) {
                activeDraftDao.insertDraftExercises(exerciseEntities)
            }
            val setEntities = draft.exercises.flatMap { exercise ->
                exercise.sets.map { it.toEntity() }
            }
            if (setEntities.isNotEmpty()) {
                activeDraftDao.insertDraftSets(setEntities)
            }
        }
    }

    override suspend fun clearDraft() {
        activeDraftDao.clearAllDrafts()
    }
}
