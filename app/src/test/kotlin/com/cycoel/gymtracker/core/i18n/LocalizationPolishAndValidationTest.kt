package com.cycoel.gymtracker.core.i18n

import com.cycoel.gymtracker.core.ui.components.ExerciseNameModifiers
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateFilter
import com.cycoel.gymtracker.domain.analytics.AnalyticsDateRangePreset
import com.cycoel.gymtracker.domain.analytics.ExerciseProgressMetric
import com.cycoel.gymtracker.domain.history.DateTimeValidationErrorType
import com.cycoel.gymtracker.domain.history.DateTimeValidationResult
import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.history.HistorySortOrder
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.feature.analytics.AnalyticsTab
import com.cycoel.gymtracker.feature.analytics.displayLabel
import com.cycoel.gymtracker.feature.analytics.rangeSubtitle
import com.cycoel.gymtracker.feature.analytics.shortLabel
import com.cycoel.gymtracker.feature.history.displayLabel
import com.cycoel.gymtracker.feature.history.formatCompactDateRange
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationPolishAndValidationTest {

    @Test
    fun weekdayShortLabels_matchIndonesianAndEnglishMondayFirstOrder() {
        val idLabels = DayOfWeek.entries.map {
            AppLocaleManager.weekdayShortLabel(it, AppLanguage.INDONESIAN)
        }
        val enLabels = DayOfWeek.entries.map {
            AppLocaleManager.weekdayShortLabel(it, AppLanguage.ENGLISH)
        }
        assertEquals(listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"), idLabels)
        assertEquals(listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"), enLabels)
    }

    @Test
    fun formatMinutesDuration_formatsBothLanguages() {
        assertEquals("<1 mnt", AppLocaleManager.formatMinutesDuration(30, AppLanguage.INDONESIAN))
        assertEquals("45 mnt", AppLocaleManager.formatMinutesDuration(45 * 60, AppLanguage.INDONESIAN))
        assertEquals("1j", AppLocaleManager.formatMinutesDuration(60 * 60, AppLanguage.INDONESIAN))
        assertEquals("1j 15m", AppLocaleManager.formatMinutesDuration(75 * 60, AppLanguage.INDONESIAN))

        assertEquals("<1 min", AppLocaleManager.formatMinutesDuration(30, AppLanguage.ENGLISH))
        assertEquals("45 min", AppLocaleManager.formatMinutesDuration(45 * 60, AppLanguage.ENGLISH))
        assertEquals("1h", AppLocaleManager.formatMinutesDuration(60 * 60, AppLanguage.ENGLISH))
        assertEquals("1h 15m", AppLocaleManager.formatMinutesDuration(75 * 60, AppLanguage.ENGLISH))
    }

    @Test
    fun localizeDomainError_translatesStaticAndPatternedMessagesInIndonesian() {
        assertEquals(
            "Tanggal di masa depan tidak diizinkan.",
            AppLocaleManager.localizeDomainError("Future dates are not allowed.", AppLanguage.INDONESIAN),
        )
        assertEquals(
            "Future dates are not allowed.",
            AppLocaleManager.localizeDomainError("Future dates are not allowed.", AppLanguage.ENGLISH),
        )
        assertEquals(
            "Plan \"Push Day\" diarsipkan.",
            AppLocaleManager.localizeDomainError("Plan \"Push Day\" archived.", AppLanguage.INDONESIAN),
        )
        assertEquals(
            "Manual backup tersimpan (12 sesi · 48 KB).",
            AppLocaleManager.localizeDomainError("Manual backup saved (12 sessions · 48 KB).", AppLanguage.INDONESIAN),
        )
        assertEquals(
            "Durasi default rest timer diatur ke 3m.",
            AppLocaleManager.localizeDomainError("Default rest timer set to 3m.", AppLanguage.INDONESIAN),
        )
    }

    @Test
    fun historyDateTimeValidator_returnsStructuredErrorTypesIndependentOfLocale() {
        val zone = ZoneId.of("Asia/Jakarta")
        val now = LocalDate.of(2026, 11, 25).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

        val futureDate = HistoryDateTimeValidator.validateAndBuild(
            date = LocalDate.of(2026, 11, 26),
            startTime = LocalTime.of(9, 0),
            endTime = LocalTime.of(10, 0),
            endsNextDay = false,
            zoneId = zone,
            nowEpochMs = now,
        )
        assertTrue(futureDate is DateTimeValidationResult.Invalid)
        assertEquals(
            DateTimeValidationErrorType.FUTURE_DATE,
            (futureDate as DateTimeValidationResult.Invalid).errorType,
        )

        val endBeforeStart = HistoryDateTimeValidator.validateAndBuild(
            date = LocalDate.of(2026, 11, 24),
            startTime = LocalTime.of(14, 0),
            endTime = LocalTime.of(13, 0),
            endsNextDay = false,
            zoneId = zone,
            nowEpochMs = now,
        )
        assertTrue(endBeforeStart is DateTimeValidationResult.Invalid)
        assertEquals(
            DateTimeValidationErrorType.END_BEFORE_START,
            (endBeforeStart as DateTimeValidationResult.Invalid).errorType,
        )

        val futureTimeToday = HistoryDateTimeValidator.validateAndBuild(
            date = LocalDate.of(2026, 11, 25),
            startTime = LocalTime.of(11, 0),
            endTime = LocalTime.of(14, 0),
            endsNextDay = false,
            zoneId = zone,
            nowEpochMs = now,
        )
        assertTrue(futureTimeToday is DateTimeValidationResult.Invalid)
        assertEquals(
            DateTimeValidationErrorType.FUTURE_TIME,
            (futureTimeToday as DateTimeValidationResult.Invalid).errorType,
        )
    }

    @Test
    fun historyAndAnalyticsUiHelpers_localizeCleanly() {
        assertEquals("Terbaru", HistorySortOrder.NEWEST_FIRST.displayLabel(AppLanguage.INDONESIAN))
        assertEquals("Newest First", HistorySortOrder.NEWEST_FIRST.displayLabel(AppLanguage.ENGLISH))

        val rangeId = formatCompactDateRange(LocalDate.of(2026, 11, 1), null, AppLanguage.INDONESIAN)
        assertTrue(rangeId!!.startsWith("Dari "))
        val rangeEn = formatCompactDateRange(LocalDate.of(2026, 11, 1), null, AppLanguage.ENGLISH)
        assertTrue(rangeEn!!.startsWith("From "))

        assertEquals("Umum", AnalyticsTab.OVERALL.displayLabel(AppLanguage.INDONESIAN))
        assertEquals("Overall", AnalyticsTab.OVERALL.displayLabel(AppLanguage.ENGLISH))
        assertEquals("Beban", ExerciseProgressMetric.WEIGHT.displayLabel(AppLanguage.INDONESIAN))
        assertEquals("3 Bulan", AnalyticsDateRangePreset.M3.shortLabel(AppLanguage.INDONESIAN))
        assertEquals("3 Months", AnalyticsDateRangePreset.M3.shortLabel(AppLanguage.ENGLISH))
        assertEquals("7 Hari", AnalyticsDateRangePreset.D7.shortLabel(AppLanguage.INDONESIAN))
        assertEquals("3 bulan", AnalyticsDateFilter(AnalyticsDateRangePreset.M3).rangeSubtitle(AppLanguage.INDONESIAN))
    }

    @Test
    fun exerciseNameModifiers_appendReplaceAndToggleCleanly() {
        val withMiddle = ExerciseNameModifiers.toggleTag("Pec Dec Fly", "Middle")
        assertEquals("Pec Dec Fly (Middle)", withMiddle)
        assertEquals(setOf("Middle"), ExerciseNameModifiers.activeTagsIn(withMiddle))

        // Replacing within the same mutually exclusive group (Middle -> Upper)
        val withUpper = ExerciseNameModifiers.toggleTag(withMiddle, "Upper")
        assertEquals("Pec Dec Fly (Upper)", withUpper)

        // Adding an orthogonal equipment tag keeps both
        val withMachine = ExerciseNameModifiers.toggleTag(withUpper, "Machine")
        assertEquals("Pec Dec Fly (Upper, Machine)", withMachine)
        assertEquals(setOf("Upper", "Machine"), ExerciseNameModifiers.activeTagsIn(withMachine))

        // Tapping an active tag removes it cleanly
        val removedUpper = ExerciseNameModifiers.toggleTag(withMachine, "Upper")
        assertEquals("Pec Dec Fly (Machine)", removedUpper)
        assertEquals("Pec Dec Fly", ExerciseNameModifiers.toggleTag(removedUpper, "Machine"))
    }
}
