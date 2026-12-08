package com.cycoel.gymtracker.platform.di

import com.cycoel.gymtracker.core.common.DefaultDispatcherProvider
import com.cycoel.gymtracker.core.common.DispatcherProvider
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.platform.alarm.AlarmManagerRestTimerScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlatformModule {

    @Binds
    @Singleton
    abstract fun bindRestTimerScheduler(
        impl: AlarmManagerRestTimerScheduler,
    ): RestTimerScheduler

    companion object {
        @Provides
        @Singleton
        fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider
    }
}
