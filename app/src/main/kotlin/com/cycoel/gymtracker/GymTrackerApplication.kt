package com.cycoel.gymtracker

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

// ─────────────────────────────────────────────────────────────────────────────
// GymTrackerApplication
//
// @HiltAndroidApp triggers Hilt's code generation and sets up the application
// component. All Hilt-injected dependencies are rooted here.
// ─────────────────────────────────────────────────────────────────────────────
@HiltAndroidApp
class GymTrackerApplication : Application()
