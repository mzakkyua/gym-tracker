package com.cycoel.gymtracker.data.repository

import com.cycoel.gymtracker.data.local.entity.ActiveDraftExerciseEntity
import com.cycoel.gymtracker.data.local.entity.ActiveDraftExerciseWithSets
import com.cycoel.gymtracker.data.local.entity.ActiveDraftSetEntity
import com.cycoel.gymtracker.data.local.entity.ActiveDraftWithDetails
import com.cycoel.gymtracker.data.local.entity.ActiveWorkoutDraftEntity
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseWithCategories
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseWithMaster
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanWithExercises
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseWithSets
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionWithDetails
import com.cycoel.gymtracker.data.local.entity.WorkoutSetEntity
import com.cycoel.gymtracker.domain.model.ActiveDraftExercise
import com.cycoel.gymtracker.domain.model.ActiveDraftSet
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.Category
import com.cycoel.gymtracker.domain.model.Exercise
import com.cycoel.gymtracker.domain.model.PersonalRecordProjection
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.domain.model.WorkoutPlanExercise
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.model.WorkoutSet

internal fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    normalizedName = normalizedName,
    sortOrder = sortOrder,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

internal fun ExerciseWithCategories.toDomain(): Exercise = Exercise(
    id = exercise.id,
    name = exercise.name,
    normalizedName = exercise.normalizedName,
    type = exercise.type,
    lifecycle = exercise.lifecycle,
    createdAtEpochMs = exercise.createdAtEpochMs,
    updatedAtEpochMs = exercise.updatedAtEpochMs,
    deletedAtEpochMs = exercise.deletedAtEpochMs,
    categoryIds = categories.sortedBy { it.sortOrder }.map { it.id },
)

internal fun WorkoutPlanExerciseWithMaster.toDomain(): WorkoutPlanExercise = WorkoutPlanExercise(
    id = planExercise.id,
    planId = planExercise.planId,
    exerciseId = planExercise.exerciseId,
    position = planExercise.position,
    createdAtEpochMs = planExercise.createdAtEpochMs,
    exercise = exercise?.toDomain(),
)

internal fun WorkoutPlanWithExercises.toDomain(): WorkoutPlan = WorkoutPlan(
    id = plan.id,
    name = plan.name,
    lifecycle = plan.lifecycle,
    createdAtEpochMs = plan.createdAtEpochMs,
    updatedAtEpochMs = plan.updatedAtEpochMs,
    deletedAtEpochMs = plan.deletedAtEpochMs,
    exercises = items.sortedBy { it.planExercise.position }.map { it.toDomain() },
)

internal fun WorkoutSetEntity.toDomain(): WorkoutSet = WorkoutSet(
    id = id,
    sessionExerciseId = sessionExerciseId,
    position = position,
    status = status,
    bodyweightMode = bodyweightMode,
    weightMg = weightMg,
    reps = reps,
    durationSeconds = durationSeconds,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

internal fun WorkoutSet.toEntity(): WorkoutSetEntity = WorkoutSetEntity(
    id = id,
    sessionExerciseId = sessionExerciseId,
    position = position,
    status = status,
    bodyweightMode = bodyweightMode,
    weightMg = weightMg,
    reps = reps,
    durationSeconds = durationSeconds,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

internal fun WorkoutSessionExerciseWithSets.toDomain(): WorkoutSessionExercise =
    WorkoutSessionExercise(
        id = sessionExercise.id,
        sessionId = sessionExercise.sessionId,
        exerciseId = sessionExercise.exerciseId,
        exerciseNameSnapshot = sessionExercise.exerciseNameSnapshot,
        exerciseTypeSnapshot = sessionExercise.exerciseTypeSnapshot,
        position = sessionExercise.position,
        status = sessionExercise.status,
        sets = sets.sortedBy { it.position }.map { it.toDomain() },
    )

internal fun WorkoutSessionExercise.toEntity(): WorkoutSessionExerciseEntity =
    WorkoutSessionExerciseEntity(
        id = id,
        sessionId = sessionId,
        exerciseId = exerciseId,
        exerciseNameSnapshot = exerciseNameSnapshot,
        exerciseTypeSnapshot = exerciseTypeSnapshot,
        position = position,
        status = status,
    )

internal fun WorkoutSessionWithDetails.toDomain(): WorkoutSession = WorkoutSession(
    id = session.id,
    planId = session.planId,
    planNameSnapshot = session.planNameSnapshot,
    startedAtEpochMs = session.startedAtEpochMs,
    endedAtEpochMs = session.endedAtEpochMs,
    activeDurationSeconds = session.activeDurationSeconds,
    timezoneId = session.timezoneId,
    utcOffsetSeconds = session.utcOffsetSeconds,
    note = session.note,
    savedAtEpochMs = session.savedAtEpochMs,
    schemaVersion = session.schemaVersion,
    exercises = exercises.sortedBy { it.sessionExercise.position }.map { it.toDomain() },
)

internal fun WorkoutSession.toEntity(): WorkoutSessionEntity = WorkoutSessionEntity(
    id = id,
    planId = planId,
    planNameSnapshot = planNameSnapshot,
    startedAtEpochMs = startedAtEpochMs,
    endedAtEpochMs = endedAtEpochMs,
    activeDurationSeconds = activeDurationSeconds,
    timezoneId = timezoneId,
    utcOffsetSeconds = utcOffsetSeconds,
    note = note,
    savedAtEpochMs = savedAtEpochMs,
    schemaVersion = schemaVersion,
)

internal fun ActiveDraftSetEntity.toDomain(): ActiveDraftSet = ActiveDraftSet(
    id = id,
    draftExerciseId = draftExerciseId,
    position = position,
    isCompleted = isCompleted,
    bodyweightMode = bodyweightMode,
    weightMg = weightMg,
    reps = reps,
    durationSeconds = durationSeconds,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

internal fun ActiveDraftSet.toEntity(): ActiveDraftSetEntity = ActiveDraftSetEntity(
    id = id,
    draftExerciseId = draftExerciseId,
    position = position,
    isCompleted = isCompleted,
    bodyweightMode = bodyweightMode,
    weightMg = weightMg,
    reps = reps,
    durationSeconds = durationSeconds,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

internal fun ActiveDraftExerciseWithSets.toDomain(): ActiveDraftExercise = ActiveDraftExercise(
    id = draftExercise.id,
    exerciseId = draftExercise.exerciseId,
    exerciseNameSnapshot = draftExercise.exerciseNameSnapshot,
    exerciseTypeSnapshot = draftExercise.exerciseTypeSnapshot,
    position = draftExercise.position,
    sets = sets.sortedBy { it.position }.map { it.toDomain() },
)

internal fun ActiveDraftExercise.toEntity(): ActiveDraftExerciseEntity = ActiveDraftExerciseEntity(
    id = id,
    draftSingletonId = ActiveWorkoutDraftEntity.SINGLETON_ID,
    exerciseId = exerciseId,
    exerciseNameSnapshot = exerciseNameSnapshot,
    exerciseTypeSnapshot = exerciseTypeSnapshot,
    position = position,
)

internal fun ActiveDraftWithDetails.toDomain(): ActiveWorkoutDraft = ActiveWorkoutDraft(
    draftUuid = draft.draftUuid,
    planId = draft.planId,
    planNameSnapshot = draft.planNameSnapshot,
    startedAtEpochMs = draft.startedAtEpochMs,
    timezoneId = draft.timezoneId,
    utcOffsetSeconds = draft.utcOffsetSeconds,
    activeDurationSeconds = draft.activeDurationSeconds,
    activeSegmentStartedAtEpochMs = draft.activeSegmentStartedAtEpochMs,
    note = draft.note,
    workoutState = draft.workoutState,
    timerStatus = draft.timerStatus,
    timerDurationSeconds = draft.timerDurationSeconds,
    timerStartedAtEpochMs = draft.timerStartedAtEpochMs,
    timerDueAtEpochMs = draft.timerDueAtEpochMs,
    timerRemainingSecondsAtPause = draft.timerRemainingSecondsAtPause,
    updatedAtEpochMs = draft.updatedAtEpochMs,
    exercises = exercises.sortedBy { it.draftExercise.position }.map { it.toDomain() },
)

internal fun ActiveWorkoutDraft.toEntity(): ActiveWorkoutDraftEntity = ActiveWorkoutDraftEntity(
    singletonId = ActiveWorkoutDraftEntity.SINGLETON_ID,
    draftUuid = draftUuid,
    planId = planId,
    planNameSnapshot = planNameSnapshot,
    startedAtEpochMs = startedAtEpochMs,
    timezoneId = timezoneId,
    utcOffsetSeconds = utcOffsetSeconds,
    activeDurationSeconds = activeDurationSeconds,
    activeSegmentStartedAtEpochMs = activeSegmentStartedAtEpochMs,
    note = note,
    workoutState = workoutState,
    timerStatus = timerStatus,
    timerDurationSeconds = timerDurationSeconds,
    timerStartedAtEpochMs = timerStartedAtEpochMs,
    timerDueAtEpochMs = timerDueAtEpochMs,
    timerRemainingSecondsAtPause = timerRemainingSecondsAtPause,
    updatedAtEpochMs = updatedAtEpochMs,
)

internal fun PersonalRecordProjectionEntity.toDomain(): PersonalRecordProjection =
    PersonalRecordProjection(
        id = id,
        exerciseId = exerciseId,
        recordType = recordType,
        valueCanonical = valueCanonical,
        sourceSessionId = sourceSessionId,
        sourceSessionExerciseId = sourceSessionExerciseId,
        sourceSetId = sourceSetId,
        achievedAtEpochMs = achievedAtEpochMs,
    )

internal fun PersonalRecordProjection.toEntity(): PersonalRecordProjectionEntity =
    PersonalRecordProjectionEntity(
        id = id,
        exerciseId = exerciseId,
        recordType = recordType,
        valueCanonical = valueCanonical,
        sourceSessionId = sourceSessionId,
        sourceSessionExerciseId = sourceSessionExerciseId,
        sourceSetId = sourceSetId,
        achievedAtEpochMs = achievedAtEpochMs,
    )
