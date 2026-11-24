package com.cycoel.gymtracker.platform.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.cycoel.gymtracker.MainActivity
import com.cycoel.gymtracker.R
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.domain.model.UserPreferences

/**
 * Manages Android 8+ NotificationChannels and Rest Timer completion notifications
 * with independently configurable Audio, Visual, and Vibration preferences (PRD §5.6; TA §7).
 */
object RestTimerNotificationHelper {

    const val NOTIFICATION_ID_REST_FINISHED = 3001

    private const val CHANNEL_AUDIO_VIBRATE = "rest_timer_audio_vibrate"
    private const val CHANNEL_AUDIO_ONLY = "rest_timer_audio_only"
    private const val CHANNEL_VIBRATE_ONLY = "rest_timer_vibrate_only"
    private const val CHANNEL_SILENT = "rest_timer_silent"

    private val VIBRATION_PATTERN = longArrayOf(0L, 250L, 150L, 250L)

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channels = listOf(
            NotificationChannel(
                CHANNEL_AUDIO_VIBRATE,
                "Rest Timer (Sound & Vibration)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts with sound and vibration when a workout rest timer ends."
                setSound(soundUri, audioAttributes)
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
            },
            NotificationChannel(
                CHANNEL_AUDIO_ONLY,
                "Rest Timer (Sound Only)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts with sound when a workout rest timer ends."
                setSound(soundUri, audioAttributes)
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_VIBRATE_ONLY,
                "Rest Timer (Vibration Only)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts with vibration when a workout rest timer ends."
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
            },
            NotificationChannel(
                CHANNEL_SILENT,
                "Rest Timer (Visual Only)",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Silent visual notification when a workout rest timer ends."
                setSound(null, null)
                enableVibration(false)
            },
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showRestTimerFinishedNotification(
        context: Context,
        planName: String,
        preferences: UserPreferences,
    ) {
        if (!preferences.restTimerVisualEnabled &&
            !preferences.restTimerAudioEnabled &&
            !preferences.restTimerVibrationEnabled
        ) {
            return
        }
        if (!hasNotificationPermission(context)) return

        ensureChannels(context)
        val channelId = when {
            preferences.restTimerAudioEnabled && preferences.restTimerVibrationEnabled -> CHANNEL_AUDIO_VIBRATE
            preferences.restTimerAudioEnabled -> CHANNEL_AUDIO_ONLY
            preferences.restTimerVibrationEnabled -> CHANNEL_VIBRATE_ONLY
            else -> CHANNEL_SILENT
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_REST_FINISHED,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val localized = AppLocaleManager.localizedContext(context, preferences.language)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(localized.getString(R.string.rest_timer_finished_title))
            .setContentText(localized.getString(R.string.rest_timer_finished_body, planName))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID_REST_FINISHED, builder.build())
    }

    fun cancelNotification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(NOTIFICATION_ID_REST_FINISHED)
    }
}
