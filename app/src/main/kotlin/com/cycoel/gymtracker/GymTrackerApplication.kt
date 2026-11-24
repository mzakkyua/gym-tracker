package com.cycoel.gymtracker

import android.app.Application
import com.cycoel.gymtracker.data.backup.AutomaticBackupManager
import com.cycoel.gymtracker.platform.notification.RestTimerNotificationHelper
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
// GymTrackerApplication
//
// @HiltAndroidApp triggers Hilt's code generation and sets up the application
// component. All Hilt-injected dependencies are rooted here.
// ─────────────────────────────────────────────────────────────────────────────
@HiltAndroidApp
class GymTrackerApplication : Application() {

    @Inject
    lateinit var automaticBackupManager: AutomaticBackupManager

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        RestTimerNotificationHelper.ensureChannels(this)
        // PRD §5.15 & TA §8: clean orphan temp files and trigger daily automatic backup if not yet done today.
        if (::automaticBackupManager.isInitialized) {
            appScope.launch {
                runCatching {
                    automaticBackupManager.cleanupOrphanTempFiles()
                    automaticBackupManager.runDailyBackupIfNeeded()
                }
            }
        }
    }
}
