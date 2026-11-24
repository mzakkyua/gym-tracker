package com.cycoel.gymtracker

import android.Manifest
import android.app.NotificationManager
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.platform.notification.RestTimerNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device Release QA instrumented verification (HANDOFF §4 M8, §7; TA §14).
 */
@RunWith(AndroidJUnit4::class)
class GymTrackerInstrumentedTest {

    @Test
    fun appContext_hasCorrectPackageName_andNoInternetPermission_andAutoBackupDisabled() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(BuildConfig.APPLICATION_ID, appContext.packageName)

        // PRD §6 / HANDOFF §3: Android Auto Backup must be disabled
        val allowBackup = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("android:allowBackup must be false", allowBackup)

        // PRD §6 / HANDOFF §3: No INTERNET permission declared
        val pkgInfo = appContext.packageManager.getPackageInfo(
            appContext.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse("INTERNET permission must not be declared", Manifest.permission.INTERNET in requested)
    }

    @Test
    fun restTimerNotificationChannels_andBilingualResourcesWorkOnDevice() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext

        RestTimerNotificationHelper.ensureChannels(appContext)
        val nm = appContext.getSystemService(NotificationManager::class.java)
        val ids = nm.notificationChannels.map { it.id }.toSet()
        assertTrue("rest_timer_audio_vibrate" in ids)
        assertTrue("rest_timer_audio_only" in ids)
        assertTrue("rest_timer_vibrate_only" in ids)
        assertTrue("rest_timer_silent" in ids)

        // Verify Indonesian (values-in) and English (values) resource resolution directly on Android device
        assertEquals(
            "Pilih bahasa",
            AppLocaleManager.localizedContext(appContext, AppLanguage.INDONESIAN)
                .getString(R.string.onboarding_language_title),
        )
        assertEquals(
            "Choose language",
            AppLocaleManager.localizedContext(appContext, AppLanguage.ENGLISH)
                .getString(R.string.onboarding_language_title),
        )
    }
}
