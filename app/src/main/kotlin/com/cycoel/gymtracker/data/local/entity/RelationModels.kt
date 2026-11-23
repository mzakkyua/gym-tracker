package com.cycoel.gymtracker.data.local.entity

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

data class ExerciseWithCategories(
    @Embedded val exercise: ExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ExerciseCategoryCrossRef::class,
            parentColumn = "exercise_id",
            entityColumn = "category_id",
        ),
    )
    val categories: List<CategoryEntity>,
)

data class WorkoutPlanExerciseWithMaster(
    @Embedded val planExercise: WorkoutPlanExerciseEntity,
    @Relation(
        entity = ExerciseEntity::class,
        parentColumn = "exercise_id",
        entityColumn = "id",
    )
    val exercise: ExerciseWithCategories?,
)

data class WorkoutPlanWithExercises(
    @Embedded val plan: WorkoutPlanEntity,
    @Relation(
        entity = WorkoutPlanExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "plan_id",
    )
    val items: List<WorkoutPlanExerciseWithMaster>,
)

data class WorkoutSessionExerciseWithSets(
    @Embedded val sessionExercise: WorkoutSessionExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "session_exercise_id",
    )
    val sets: List<WorkoutSetEntity>,
)

data class WorkoutSessionWithDetails(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(
        entity = WorkoutSessionExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "session_id",
    )
    val exercises: List<WorkoutSessionExerciseWithSets>,
)

data class ActiveDraftExerciseWithSets(
    @Embedded val draftExercise: ActiveDraftExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "draft_exercise_id",
    )
    val sets: List<ActiveDraftSetEntity>,
)

data class ActiveDraftWithDetails(
    @Embedded val draft: ActiveWorkoutDraftEntity,
    @Relation(
        entity = ActiveDraftExerciseEntity::class,
        parentColumn = "singleton_id",
        entityColumn = "draft_singleton_id",
    )
    val exercises: List<ActiveDraftExerciseWithSets>,
)
