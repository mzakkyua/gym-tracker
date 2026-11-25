package com.cycoel.gymtracker.domain.history

import com.cycoel.gymtracker.domain.model.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

data class EditableSessionDateTime(
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val endsNextDay: Boolean,
    val zoneId: ZoneId,
)

enum class DateTimeValidationErrorType {
    FUTURE_DATE,
    END_BEFORE_START,
    FUTURE_TIME,
}

sealed interface DateTimeValidationResult {
    data class Valid(
        val startedAtEpochMs: Long,
        val endedAtEpochMs: Long,
        val timezoneId: String,
        val utcOffsetSeconds: Int,
    ) : DateTimeValidationResult

    data class Invalid(
        val message: String,
        val errorType: DateTimeValidationErrorType = DateTimeValidationErrorType.END_BEFORE_START,
    ) : DateTimeValidationResult
}

/**
 * Pure domain Date & Time rules for History Editing & Calendar bucketing (PRD §5.10, §5.14).
 *
 * Rules:
 * - Future dates and timestamps are prohibited.
 * - Midnight-crossing sessions are allowed (`endsNextDay = true`).
 * - End Time cannot be before Start Time.
 * - Stored session timezone/offset keeps historical local dates stable across timezone travel.
 */
object HistoryDateTimeValidator {

    fun resolveSessionZoneId(session: WorkoutSession): ZoneId =
        runCatching { ZoneId.of(session.timezoneId) }
            .getOrElse {
                runCatching { ZoneOffset.ofTotalSeconds(session.utcOffsetSeconds) }
                    .getOrDefault(ZoneId.systemDefault())
            }

    fun resolveSessionLocalDate(session: WorkoutSession): LocalDate {
        val zone = resolveSessionZoneId(session)
        return Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone).toLocalDate()
    }

    fun extractEditableDateTime(session: WorkoutSession): EditableSessionDateTime {
        val zone = resolveSessionZoneId(session)
        val startZdt = Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone)
        val endZdt = Instant.ofEpochMilli(session.endedAtEpochMs).atZone(zone)
        val endsNextDay = endZdt.toLocalDate().isAfter(startZdt.toLocalDate())
        return EditableSessionDateTime(
            date = startZdt.toLocalDate(),
            startTime = startZdt.toLocalTime().withSecond(0).withNano(0),
            endTime = endZdt.toLocalTime().withSecond(0).withNano(0),
            endsNextDay = endsNextDay,
            zoneId = zone,
        )
    }

    fun validateAndBuild(
        date: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        endsNextDay: Boolean,
        zoneId: ZoneId,
        nowEpochMs: Long,
    ): DateTimeValidationResult {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        if (date.isAfter(today)) {
            return DateTimeValidationResult.Invalid(
                message = "Future dates are not allowed.",
                errorType = DateTimeValidationErrorType.FUTURE_DATE,
            )
        }

        val startZdt = date.atTime(startTime).atZone(zoneId)
        val endDate = if (endsNextDay) date.plusDays(1) else date
        val endZdt = endDate.atTime(endTime).atZone(zoneId)

        val startedAtEpochMs = startZdt.toInstant().toEpochMilli()
        val endedAtEpochMs = endZdt.toInstant().toEpochMilli()

        if (endedAtEpochMs < startedAtEpochMs) {
            return DateTimeValidationResult.Invalid(
                message = "End time cannot be before start time. Enable 'Ends next day' for midnight-crossing sessions.",
                errorType = DateTimeValidationErrorType.END_BEFORE_START,
            )
        }
        if (startedAtEpochMs > nowEpochMs || endedAtEpochMs > nowEpochMs) {
            return DateTimeValidationResult.Invalid(
                message = "Future dates and times are not allowed.",
                errorType = DateTimeValidationErrorType.FUTURE_TIME,
            )
        }

        return DateTimeValidationResult.Valid(
            startedAtEpochMs = startedAtEpochMs,
            endedAtEpochMs = endedAtEpochMs,
            timezoneId = zoneId.id,
            utcOffsetSeconds = startZdt.offset.totalSeconds,
        )
    }
}
