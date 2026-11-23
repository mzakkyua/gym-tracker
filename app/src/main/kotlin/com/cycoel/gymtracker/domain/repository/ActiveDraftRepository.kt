package com.cycoel.gymtracker.domain.repository

import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for the single active local workout draft (PRD §5.7; TA §4.9).
 */
interface ActiveDraftRepository {
    fun observeActiveDraft(): Flow<ActiveWorkoutDraft?>
    suspend fun getActiveDraft(): ActiveWorkoutDraft?
    suspend fun saveDraft(draft: ActiveWorkoutDraft)
    suspend fun clearDraft()
}
