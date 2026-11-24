package com.cycoel.gymtracker.data.di

import android.content.Context
import androidx.room.Room
import com.cycoel.gymtracker.core.common.IdGenerator
import com.cycoel.gymtracker.core.common.UuidGenerator
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.core.time.SystemClockProvider
import com.cycoel.gymtracker.data.local.dao.ActiveDraftDao
import com.cycoel.gymtracker.data.local.dao.CategoryDao
import com.cycoel.gymtracker.data.local.dao.DataManagementDao
import com.cycoel.gymtracker.data.local.dao.ExerciseDao
import com.cycoel.gymtracker.data.local.dao.PersonalRecordDao
import com.cycoel.gymtracker.data.local.dao.WorkoutPlanDao
import com.cycoel.gymtracker.data.local.dao.WorkoutSessionDao
import com.cycoel.gymtracker.data.local.database.DatabaseTransactionRunner
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.data.local.database.RoomDatabaseTransactionRunner
import com.cycoel.gymtracker.data.local.migration.DatabaseMigrations
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideGymTrackerDatabase(
        @ApplicationContext context: Context,
    ): GymTrackerDatabase =
        Room.databaseBuilder(
            context,
            GymTrackerDatabase::class.java,
            GymTrackerDatabase.DATABASE_NAME,
        )
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            // Intentionally NO fallbackToDestructiveMigration (PRD §6; TA §12; HANDOFF §5).
            .build()

    @Provides
    @Singleton
    fun provideTransactionRunner(database: GymTrackerDatabase): DatabaseTransactionRunner =
        RoomDatabaseTransactionRunner(database)

    @Provides
    @Singleton
    fun provideIdGenerator(): IdGenerator = UuidGenerator()

    @Provides
    @Singleton
    fun provideClockProvider(): ClockProvider = SystemClockProvider()

    @Provides
    fun provideExerciseDao(database: GymTrackerDatabase): ExerciseDao = database.exerciseDao()

    @Provides
    fun provideCategoryDao(database: GymTrackerDatabase): CategoryDao = database.categoryDao()

    @Provides
    fun provideWorkoutPlanDao(database: GymTrackerDatabase): WorkoutPlanDao = database.workoutPlanDao()

    @Provides
    fun provideWorkoutSessionDao(database: GymTrackerDatabase): WorkoutSessionDao =
        database.workoutSessionDao()

    @Provides
    fun provideActiveDraftDao(database: GymTrackerDatabase): ActiveDraftDao = database.activeDraftDao()

    @Provides
    fun providePersonalRecordDao(database: GymTrackerDatabase): PersonalRecordDao =
        database.personalRecordDao()

    @Provides
    fun provideDataManagementDao(database: GymTrackerDatabase): DataManagementDao =
        database.dataManagementDao()
}
