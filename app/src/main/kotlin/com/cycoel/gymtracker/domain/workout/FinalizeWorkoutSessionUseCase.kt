package com.cycoel.gymtracker.domain.workout

import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.local.dao.DataManagementDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.pr.NewPersonalRecord
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import javax.inject.Inject

data class FinalizedWorkoutResult(
    val session: WorkoutSession,
    val newRecords: List<NewPersonalRecord>,
)

/**
 * Atomically converts the persisted [com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft] into
 * a permanent [WorkoutSession], updates affected [PersonalRecordProjection] rows, and clears
 * the active draft inside a single database transaction (PRD §5.4, §5.8, §5.13; TA §5, §6).
 *
 * Also defends against post-Restore dangling draft FKs (M6 Decision #4): if a preserved draft
 * references a planId or exerciseId no longer present in the restored database, those nullable FK
 * columns are safely cleared while preserving all snapshot names/types intact.
 */
class FinalizeWorkoutSessionUseCase {
    private val transactionRunner: DatabaseTransactionRunner
    private val activeDraftRepository: ActiveDraftRepository
    private val workoutSessionRepository: WorkoutSessionRepository
    private val personalRecordRepository: PersonalRecordRepository
    private val idGenerator: IdGenerator
    private val clockProvider: ClockProvider
    private val dataManagementDao: DataManagementDao?

    @Inject
    constructor(
        transactionRunner: DatabaseTransactionRunner,
        activeDraftRepository: ActiveDraftRepository,
        workoutSessionRepository: WorkoutSessionRepository,
        personalRecordRepository: PersonalRecordRepository,
        idGenerator: IdGenerator,
        clockProvider: ClockProvider,
        dataManagementDao: DataManagementDao,
    ) {
        this.transactionRunner = transactionRunner
        this.activeDraftRepository = activeDraftRepository
        this.workoutSessionRepository = workoutSessionRepository
        this.personalRecordRepository = personalRecordRepository
        this.idGenerator = idGenerator
        this.clockProvider = clockProvider
        this.dataManagementDao = dataManagementDao
    }

    /** Test-only convenience constructor when FK sanitization DAO is not needed. */
    constructor(
        transactionRunner: DatabaseTransactionRunner,
        activeDraftRepository: ActiveDraftRepository,
        workoutSessionRepository: WorkoutSessionRepository,
        personalRecordRepository: PersonalRecordRepository,
        idGenerator: IdGenerator,
        clockProvider: ClockProvider,
    ) {
        this.transactionRunner = transactionRunner
        this.activeDraftRepository = activeDraftRepository
        this.workoutSessionRepository = workoutSessionRepository
        this.personalRecordRepository = personalRecordRepository
        this.idGenerator = idGenerator
        this.clockProvider = clockProvider
        this.dataManagementDao = null
    }
    suspend operator fun invoke(
        includeUncompletedValidSets: Boolean = true,
    ): EngineResult<FinalizedWorkoutResult> {
        return transactionRunner.runInTransaction {
            val draft = activeDraftRepository.getActiveDraft()
                ?: return@runInTransaction EngineResult.Error("No active workout draft found to save.")

            val now = clockProvider.nowEpochMs()
            val built = WorkoutSessionEngine.buildFinalSession(
                draft = draft,
                nowEpochMs = now,
                schemaVersion = GymTrackerDatabase.SCHEMA_VERSION,
                idGenerator = idGenerator,
                includeUncompletedValidSets = includeUncompletedValidSets,
            )

            val rawSession = when (built) {
                is EngineResult.Error -> return@runInTransaction built
                is EngineResult.Success -> built.value
            }

            // Guard nullable FKs if a preserved ActiveWorkoutDraft outlived a Restore (Decision #4)
            val session = sanitizeForeignKeysForRestoredDatabase(rawSession)

            val exerciseIds = session.exercises.mapNotNull { it.exerciseId }.distinct()
            val existingByExerciseId = exerciseIds.associateWith { exId ->
                personalRecordRepository.getForExercise(exId)
            }

            val prEvaluation = PersonalRecordCalculator.evaluateSession(
                session = session,
                existingByExerciseId = existingByExerciseId,
                idGenerator = idGenerator,
            )

            workoutSessionRepository.saveSession(session)

            // Merge updated PR projections with unchanged record types per affected exercise.
            val updatedByExercise = prEvaluation.updatedProjections.groupBy { it.exerciseId }
            updatedByExercise.forEach { (exerciseId, updatedList) ->
                val mergedByType = existingByExerciseId[exerciseId]
                    .orEmpty()
                    .associateBy { it.recordType }
                    .toMutableMap()
                updatedList.forEach { proj ->
                    mergedByType[proj.recordType] = proj
                }
                personalRecordRepository.replaceForExercise(
                    exerciseId = exerciseId,
                    projections = mergedByType.values.toList(),
                )
            }

            activeDraftRepository.clearDraft()

            EngineResult.Success(
                FinalizedWorkoutResult(
                    session = session,
                    newRecords = prEvaluation.newRecords,
                ),
            )
        }
    }

    private suspend fun sanitizeForeignKeysForRestoredDatabase(session: WorkoutSession): WorkoutSession {
        val dao = dataManagementDao ?: return session
        val resolvedPlanId = session.planId?.takeIf { dao.planExists(it) }
        val candidateExIds = session.exercises.mapNotNull { it.exerciseId }.distinct()
        val existingExIds = if (candidateExIds.isEmpty()) {
            emptySet()
        } else {
            dao.existingExerciseIds(candidateExIds).toSet()
        }
        val sanitizedExercises = session.exercises.map { ex ->
            if (ex.exerciseId != null && ex.exerciseId !in existingExIds) {
                ex.copy(exerciseId = null)
            } else {
                ex
            }
        }
        return session.copy(
            planId = resolvedPlanId,
            exercises = sanitizedExercises,
        )
    }
}
