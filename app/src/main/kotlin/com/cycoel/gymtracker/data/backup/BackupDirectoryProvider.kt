package com.cycoel.gymtracker.data.backup

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex

/**
 * Provides isolated app-private directories for automatic backups, temporary safety backups,
 * and restore/export staging files (PRD §5.15; TA §9).
 */
interface BackupDirectoryProvider {
    fun autoBackupDir(): File
    fun safetyBackupDir(): File
    fun stagingDir(): File
}

@Singleton
class AndroidBackupDirectoryProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : BackupDirectoryProvider {
    private val root: File get() = File(context.filesDir, "backups")

    override fun autoBackupDir(): File = File(root, "auto").apply { mkdirs() }
    override fun safetyBackupDir(): File = File(root, "safety").apply { mkdirs() }
    override fun stagingDir(): File = File(root, "staging").apply { mkdirs() }
}

/**
 * Serializes backup, restore, and reset mutations so concurrent operations never race.
 */
@Singleton
class DataManagementOperationLock @Inject constructor() {
    val mutex: Mutex = Mutex()
}
