package com.cycoel.gymtracker.qa

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cycoel.gymtracker.R
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.time.ClockProvider
import com.cycoel.gymtracker.data.local.database.GymTrackerDatabase
import com.cycoel.gymtracker.domain.model.ActiveWorkoutDraft
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.UserPreferences
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.timer.RestTimerScheduleMode
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.platform.alarm.AlarmManagerRestTimerScheduler
import com.cycoel.gymtracker.platform.boot.RestTimerBootReceiver
import com.cycoel.gymtracker.platform.notification.RestTimerNotificationHelper
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Milestone 8 Release QA — Multi-SDK API compatibility, permissions, Auto Backup exclusion,
 * NotificationChannels, and Reboot Recovery verification (PRD §5.6, §6, §9; TA §11, §14).
 */
@RunWith(RobolectricTestRunner::class)
class ReleaseQaApiCompatibilityTest {

    @Test
    @Config(sdk = [26])
    fun api26Minimum_notificationChannelsLocaleDatabaseAndExactAlarmWorkCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Android 8 (API 26) requires no runtime POST_NOTIFICATIONS or SCHEDULE_EXACT_ALARM gate
        val scheduler = AlarmManagerRestTimerScheduler(context)
        assertTrue(scheduler.canScheduleExactAlarms())
        assertTrue(scheduler.hasNotificationPermission())
        assertEquals(RestTimerScheduleMode.EXACT, scheduler.schedule(System.currentTimeMillis() + 60_000L))
        scheduler.cancel()

        // 2. All 4 NotificationChannels created cleanly on API 26
        RestTimerNotificationHelper.ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        val channelIds = nm.notificationChannels.map { it.id }.toSet()
        assertTrue(
            setOf(
                "rest_timer_audio_vibrate",
                "rest_timer_audio_only",
                "rest_timer_vibrate_only",
                "rest_timer_silent",
            ).all { it in channelIds },
        )

        // 3. Localization resolves both Indonesian and English resources on API 26
        assertEquals(
            "Pilih bahasa",
            AppLocaleManager.localizedContext(context, AppLanguage.INDONESIAN)
                .getString(R.string.onboarding_language_title),
        )
        assertEquals(
            "Choose language",
            AppLocaleManager.localizedContext(context, AppLanguage.ENGLISH)
                .getString(R.string.onboarding_language_title),
        )

        // 4. Room database opens cleanly on API 26 SQLite
        val db = Room.inMemoryDatabaseBuilder(context, GymTrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                assertEquals(0, db.dataManagementDao().getAllExercises().size)
            }
        } finally {
            db.close()
        }
    }

    @Test
    @Config(sdk = [31])
    fun api31ExactAlarmDenied_gracefullyFallsBackToInexactAlarmWithoutCrashing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ShadowAlarmManager.setCanScheduleExactAlarms(false)

        val scheduler = AlarmManagerRestTimerScheduler(context)
        assertFalse(scheduler.canScheduleExactAlarms())
        val mode = scheduler.schedule(System.currentTimeMillis() + 120_000L)
        assertEquals(RestTimerScheduleMode.INEXACT_FALLBACK, mode)

        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertTrue(scheduler.canScheduleExactAlarms())
        val dueAt = System.currentTimeMillis() + 120_000L
        assertEquals(RestTimerScheduleMode.EXACT, scheduler.schedule(dueAt))
        val am = context.getSystemService(AlarmManager::class.java)
        val nextAlarmClock = am.nextAlarmClock
        assertNotNull("Expected AlarmClockInfo scheduled when exact alarms are allowed", nextAlarmClock)
        assertEquals(dueAt, nextAlarmClock!!.triggerTime)
        scheduler.cancel()
        assertEquals(null, am.nextAlarmClock)
    }

    @Test
    @Config(sdk = [33])
    fun api33NotificationPermission_denialIsGraceful_andGrantPostsToConfiguredChannel() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val nm = context.getSystemService(NotificationManager::class.java)

        // Denied: does not throw and does not post
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(RestTimerNotificationHelper.hasNotificationPermission(context))
        RestTimerNotificationHelper.showRestTimerFinishedNotification(
            context = context,
            planName = "Push Day",
            preferences = UserPreferences(),
        )
        assertTrue(shadowOf(nm).allNotifications.isEmpty())

        // Granted: posts notification to Audio-Only channel when vibration is disabled
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(RestTimerNotificationHelper.hasNotificationPermission(context))
        RestTimerNotificationHelper.showRestTimerFinishedNotification(
            context = context,
            planName = "Push Day",
            preferences = UserPreferences(
                language = AppLanguage.INDONESIAN,
                restTimerAudioEnabled = true,
                restTimerVisualEnabled = true,
                restTimerVibrationEnabled = false,
            ),
        )
        val posted = shadowOf(nm).getNotification(RestTimerNotificationHelper.NOTIFICATION_ID_REST_FINISHED)
        assertEquals("rest_timer_audio_only", posted.channelId)
    }

    @Test
    @Config(sdk = [34])
    fun androidAutoBackupAndDeviceTransfer_areExplicitlyDisabledInManifestAndXml() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val allowBackupEnabled = (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("android:allowBackup must be false (PRD §6, TA §11)", allowBackupEnabled)

        // Confirm XML resource files compile & exist cleanly
        val backupXml = context.resources.getXml(R.xml.backup_rules)
        val extractionXml = context.resources.getXml(R.xml.data_extraction_rules)
        var backupExcludes = 0
        while (backupXml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (backupXml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && backupXml.name == "exclude") {
                backupExcludes++
            }
        }
        var extractionExcludes = 0
        while (extractionXml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (extractionXml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && extractionXml.name == "exclude") {
                extractionExcludes++
            }
        }
        assertTrue("Expected >= 5 backup_rules excludes", backupExcludes >= 5)
        assertTrue("Expected >= 10 data_extraction_rules excludes (cloud + device-transfer)", extractionExcludes >= 10)
    }

    @Test
    @Config(sdk = [34])
    fun bootReceiver_reschedulesFutureTimer_andFinishesExpiredTimerAfterReboot() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        // Case 1: Future deadline after reboot -> re-schedules alarm
        val scheduledDueAts = mutableListOf<Long>()
        val futureDraft = makeRunningTimerDraft(dueAt = 2_000_000L)
        val futureRepo = SingleDraftRepo(futureDraft)
        RestTimerBootReceiver.recoverAfterBoot(
            appContext = context,
            activeDraftRepository = futureRepo,
            preferencesRepository = StaticPrefsRepo(UserPreferences()),
            restTimerScheduler = object : RestTimerScheduler {
                override fun schedule(dueAtEpochMs: Long): RestTimerScheduleMode {
                    scheduledDueAts += dueAtEpochMs
                    return RestTimerScheduleMode.EXACT
                }
                override fun cancel() = Unit
                override fun canScheduleExactAlarms() = true
                override fun hasNotificationPermission() = true
            },
            clockProvider = object : ClockProvider {
                override fun nowEpochMs() = 1_900_000L
                override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
            },
        )
        assertEquals(listOf(2_000_000L), scheduledDueAts)

        // Case 2: Deadline passed during reboot -> marks FINISHED without re-scheduling
        val expiredDraft = makeRunningTimerDraft(dueAt = 1_500_000L)
        val expiredRepo = SingleDraftRepo(expiredDraft)
        RestTimerBootReceiver.recoverAfterBoot(
            appContext = context,
            activeDraftRepository = expiredRepo,
            preferencesRepository = StaticPrefsRepo(UserPreferences()),
            restTimerScheduler = object : RestTimerScheduler {
                override fun schedule(dueAtEpochMs: Long) = error("Must not reschedule expired timer")
                override fun cancel() = Unit
                override fun canScheduleExactAlarms() = true
                override fun hasNotificationPermission() = true
            },
            clockProvider = object : ClockProvider {
                override fun nowEpochMs() = 1_900_000L
                override fun currentZoneId(): ZoneId = ZoneId.of("UTC")
            },
        )
        assertEquals(RestTimerStatus.FINISHED, expiredRepo.state.value?.timerStatus)
    }

    @Test
    @Config(sdk = [34])
    fun restTimerNotifications_ongoingCountdownAndSoundToggleChannels() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = context.getSystemService(NotificationManager::class.java)
        val shadowNm = shadowOf(nm)

        val now = 1_700_000_000_000L
        val dueAt = now + 90_000L
        RestTimerNotificationHelper.showOngoingRestTimerNotification(
            context = context,
            dueAtEpochMs = dueAt,
            planName = "Upper Body",
            language = com.cycoel.gymtracker.domain.model.AppLanguage.INDONESIAN,
            nowEpochMs = now,
        )

        val ongoing = shadowNm.getNotification(RestTimerNotificationHelper.NOTIFICATION_ID_REST_RUNNING)
        assertNotNull("Expected ongoing countdown notification", ongoing)
        assertEquals("rest_timer_ongoing", ongoing.channelId)
        assertEquals(dueAt, ongoing.`when`)
        assertEquals(90_000L - RestTimerNotificationHelper.ONGOING_TIMEOUT_LEAD_MS, ongoing.timeoutAfter)
        assertTrue((ongoing.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0)
        assertTrue(ongoing.extras.getBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(ongoing.extras.getBoolean(android.app.Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(1, ongoing.actions?.size ?: 0)

        // Sub-lead or expired deadline must never post a negative countdown notification; it cancels existing ongoing instead
        RestTimerNotificationHelper.showOngoingRestTimerNotification(
            context = context,
            dueAtEpochMs = now + 500L,
            planName = "Upper Body",
            language = com.cycoel.gymtracker.domain.model.AppLanguage.INDONESIAN,
            nowEpochMs = now,
        )
        assertEquals(null, shadowNm.getNotification(RestTimerNotificationHelper.NOTIFICATION_ID_REST_RUNNING))

        // Re-post active ongoing so we also verify finish notification cancels it
        RestTimerNotificationHelper.showOngoingRestTimerNotification(
            context = context,
            dueAtEpochMs = dueAt,
            planName = "Upper Body",
            language = com.cycoel.gymtracker.domain.model.AppLanguage.INDONESIAN,
            nowEpochMs = now,
        )

        // Finishing with sound ON cancels ongoing and uses audio+vibrate channel
        RestTimerNotificationHelper.showRestTimerFinishedNotification(
            context = context,
            planName = "Upper Body",
            preferences = UserPreferences(restTimerAudioEnabled = true, restTimerVibrationEnabled = true),
        )
        assertEquals(null, shadowNm.getNotification(RestTimerNotificationHelper.NOTIFICATION_ID_REST_RUNNING))
        val finishedSound = shadowNm.getNotification(RestTimerNotificationHelper.NOTIFICATION_ID_REST_FINISHED)
        assertNotNull(finishedSound)
        assertEquals("rest_timer_audio_vibrate", finishedSound.channelId)

        // Finishing with sound OFF and vibration OFF uses silent channel
        RestTimerNotificationHelper.showRestTimerFinishedNotification(
            context = context,
            planName = "Upper Body",
            preferences = UserPreferences(
                restTimerAudioEnabled = false,
                restTimerVibrationEnabled = false,
                restTimerVisualEnabled = true,
            ),
        )
        val finishedSilent = shadowNm.getNotification(RestTimerNotificationHelper.NOTIFICATION_ID_REST_FINISHED)
        assertNotNull(finishedSilent)
        assertEquals("rest_timer_silent", finishedSilent.channelId)
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
    }

    private fun makeRunningTimerDraft(dueAt: Long) = ActiveWorkoutDraft(
        draftUuid = "boot_draft_1",
        planId = "p1",
        planNameSnapshot = "Push Day",
        startedAtEpochMs = 1_000_000L,
        timezoneId = "UTC",
        utcOffsetSeconds = 0,
        activeDurationSeconds = 300L,
        activeSegmentStartedAtEpochMs = 1_000_000L,
        note = "",
        workoutState = WorkoutDraftState.ACTIVE,
        timerStatus = RestTimerStatus.RUNNING,
        timerDurationSeconds = 180,
        timerStartedAtEpochMs = dueAt - 180_000L,
        timerDueAtEpochMs = dueAt,
        timerRemainingSecondsAtPause = null,
        updatedAtEpochMs = dueAt - 180_000L,
    )

    private class SingleDraftRepo(initial: ActiveWorkoutDraft?) : ActiveDraftRepository {
        val state = MutableStateFlow(initial)
        override fun observeActiveDraft(): Flow<ActiveWorkoutDraft?> = state
        override suspend fun getActiveDraft(): ActiveWorkoutDraft? = state.value
        override suspend fun saveDraft(draft: ActiveWorkoutDraft) { state.value = draft }
        override suspend fun clearDraft() { state.value = null }
    }

    private class StaticPrefsRepo(initial: UserPreferences) : PreferencesRepository {
        private val state = MutableStateFlow(initial)
        override val preferences: Flow<UserPreferences> = state
        override suspend fun setLanguage(language: AppLanguage) = Unit
        override suspend fun setTheme(theme: com.cycoel.gymtracker.domain.model.AppTheme) = Unit
        override suspend fun setWeightUnit(weightUnit: com.cycoel.gymtracker.domain.model.WeightUnit) = Unit
        override suspend fun setDefaultRestDurationSeconds(seconds: Int) = Unit
        override suspend fun setAutoStartRestTimer(enabled: Boolean) = Unit
        override suspend fun setRestTimerAudioEnabled(enabled: Boolean) = Unit
        override suspend fun setRestTimerVisualEnabled(enabled: Boolean) = Unit
        override suspend fun setRestTimerVibrationEnabled(enabled: Boolean) = Unit
        override suspend fun setExerciseListViewMode(mode: com.cycoel.gymtracker.domain.model.ListViewMode) = Unit
        override suspend fun setHistoryListViewMode(mode: com.cycoel.gymtracker.domain.model.ListViewMode) = Unit
        override suspend fun setCategorySortMode(mode: com.cycoel.gymtracker.domain.model.CategorySortMode) = Unit
        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
    }
}
