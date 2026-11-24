package com.cycoel.gymtracker.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.cycoel.gymtracker.data.local.dao.ActiveDraftDao
import com.cycoel.gymtracker.data.local.dao.CategoryDao
import com.cycoel.gymtracker.data.local.dao.DataManagementDao
import com.cycoel.gymtracker.data.local.dao.ExerciseDao
import com.cycoel.gymtracker.data.local.dao.PersonalRecordDao
import com.cycoel.gymtracker.data.local.dao.WorkoutPlanDao
import com.cycoel.gymtracker.data.local.dao.WorkoutSessionDao
import com.cycoel.gymtracker.data.local.entity.ActiveDraftExerciseEntity
import com.cycoel.gymtracker.data.local.entity.ActiveDraftSetEntity
import com.cycoel.gymtracker.data.local.entity.ActiveWorkoutDraftEntity
import com.cycoel.gymtracker.data.local.entity.CategoryEntity
import com.cycoel.gymtracker.data.local.entity.ExerciseCategoryCrossRef
import com.cycoel.gymtracker.data.local.entity.ExerciseEntity
import com.cycoel.gymtracker.data.local.entity.PersonalRecordProjectionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutPlanExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSessionExerciseEntity
import com.cycoel.gymtracker.data.local.entity.WorkoutSetEntity

@Database(
    entities = [
        ExerciseEntity::class,
        CategoryEntity::class,
        ExerciseCategoryCrossRef::class,
        WorkoutPlanEntity::class,
        WorkoutPlanExerciseEntity::class,
        WorkoutSessionEntity::class,
        WorkoutSessionExerciseEntity::class,
        WorkoutSetEntity::class,
        ActiveWorkoutDraftEntity::class,
        ActiveDraftExerciseEntity::class,
        ActiveDraftSetEntity::class,
        PersonalRecordProjectionEntity::class,
    ],
    version = GymTrackerDatabase.SCHEMA_VERSION,
    exportSchema = true,
)
@TypeConverters(GymTrackerTypeConverters::class)
abstract class GymTrackerDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun categoryDao(): CategoryDao
    abstract fun workoutPlanDao(): WorkoutPlanDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun activeDraftDao(): ActiveDraftDao
    abstract fun personalRecordDao(): PersonalRecordDao
    abstract fun dataManagementDao(): DataManagementDao

    companion object {
        const val DATABASE_NAME = "gym_tracker.db"
        const val SCHEMA_VERSION = 1
    }
}
