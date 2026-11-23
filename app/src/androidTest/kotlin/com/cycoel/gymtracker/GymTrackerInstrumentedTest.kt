package com.cycoel.gymtracker

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.*

/**
 * Milestone 0 placeholder instrumented test.
 * Instrumented tests (Room, SAF, timer, permissions) will be added in Milestone 1+.
 */
@RunWith(AndroidJUnit4::class)
class GymTrackerInstrumentedTest {
    @Test
    fun appContext_hasCorrectPackageName() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(BuildConfig.APPLICATION_ID, appContext.packageName)
    }
}
