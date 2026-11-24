package com.cycoel.gymtracker.data.di

import com.cycoel.gymtracker.data.backup.AndroidBackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupDirectoryProvider
import com.cycoel.gymtracker.data.backup.BackupMetadataStore
import com.cycoel.gymtracker.data.backup.BackupRetryScheduler
import com.cycoel.gymtracker.data.backup.DataStoreBackupMetadataStore
import com.cycoel.gymtracker.data.backup.WorkManagerBackupRetryScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataManagementModule {

    @Binds
    @Singleton
    abstract fun bindBackupDirectoryProvider(
        impl: AndroidBackupDirectoryProvider,
    ): BackupDirectoryProvider

    @Binds
    @Singleton
    abstract fun bindBackupMetadataStore(
        impl: DataStoreBackupMetadataStore,
    ): BackupMetadataStore

    @Binds
    @Singleton
    abstract fun bindBackupRetryScheduler(
        impl: WorkManagerBackupRetryScheduler,
    ): BackupRetryScheduler
}
