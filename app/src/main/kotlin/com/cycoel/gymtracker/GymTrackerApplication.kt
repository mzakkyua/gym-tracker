package com.cycoel.gymtracker

import android.app.Application
import com.cycoel.gymtracker.platform.notification.RestTimerNotificationHelper
import dagger.hilt.android.HiltAndroidApp

// ─────────────────────────────────────────────────────────────────────────────
// GymTrackerApplication
//
// @HiltAndroidApp triggers Hilt's code generation and sets up the application
// component. All Hilt-injected dependencies are rooted here.
// ─────────────────────────────────────────────────────────────────────────────
@HiltAndroidApp
class GymTrackerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        RestTimerNotificationHelper.ensureChannels(this)
    }
}
