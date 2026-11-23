package com.cycoel.gymtracker.data.di

import com.cycoel.gymtracker.data.preferences.DataStorePreferencesRepository
import com.cycoel.gymtracker.data.repository.RoomActiveDraftRepository
import com.cycoel.gymtracker.data.repository.RoomCategoryRepository
import com.cycoel.gymtracker.data.repository.RoomExerciseRepository
import com.cycoel.gymtracker.data.repository.RoomPersonalRecordRepository
import com.cycoel.gymtracker.data.repository.RoomWorkoutPlanRepository
import com.cycoel.gymtracker.data.repository.RoomWorkoutSessionRepository
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.CategoryRepository
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PersonalRecordRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutPlanRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindExerciseRepository(impl: RoomExerciseRepository): ExerciseRepository

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(impl: RoomCategoryRepository): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindWorkoutPlanRepository(impl: RoomWorkoutPlanRepository): WorkoutPlanRepository

    @Binds
    @Singleton
    abstract fun bindWorkoutSessionRepository(
        impl: RoomWorkoutSessionRepository,
    ): WorkoutSessionRepository

    @Binds
    @Singleton
    abstract fun bindActiveDraftRepository(impl: RoomActiveDraftRepository): ActiveDraftRepository

    @Binds
    @Singleton
    abstract fun bindPersonalRecordRepository(
        impl: RoomPersonalRecordRepository,
    ): PersonalRecordRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(
        impl: DataStorePreferencesRepository,
    ): PreferencesRepository
}
