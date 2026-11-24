package com.cycoel.gymtracker.domain.workout

import com.cycoel.gymtracker.core.units.WeightConverter
import com.cycoel.gymtracker.domain.model.ActiveDraftSet
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.WeightUnit
import java.math.BigDecimal

sealed interface SetValidationResult {
    data object Valid : SetValidationResult
    data object Empty : SetValidationResult
    data class Incomplete(val reason: String) : SetValidationResult
}

sealed interface WeightParseResult {
    data object Empty : WeightParseResult
    data class Valid(val weightMg: Long) : WeightParseResult
    data class Invalid(val reason: String) : WeightParseResult
}

sealed interface RepsParseResult {
    data object Empty : RepsParseResult
    data class Valid(val reps: Int) : RepsParseResult
    data class Invalid(val reason: String) : RepsParseResult
}

sealed interface DurationParseResult {
    data object Empty : DurationParseResult
    data class Valid(val durationSeconds: Int) : DurationParseResult
    data class Invalid(val reason: String) : DurationParseResult
}

/**
 * Pure domain validator & parser for workout set inputs (PRD §5.4, §5.5; TA §6).
 */
object SetInputValidator {

    private const val MAX_WEIGHT_DISPLAY = 100_000.0
    private const val MAX_REPS = 10_000
    private const val MAX_DURATION_SECONDS = 86_399 // 23:59:59

    fun validate(
        set: ActiveDraftSet,
        exerciseType: ExerciseType,
    ): SetValidationResult = validateValues(
        exerciseType = exerciseType,
        bodyweightMode = set.bodyweightMode,
        weightMg = set.weightMg,
        reps = set.reps,
        durationSeconds = set.durationSeconds,
    )

    fun validateValues(
        exerciseType: ExerciseType,
        bodyweightMode: BodyweightMode?,
        weightMg: Long?,
        reps: Int?,
        durationSeconds: Int?,
    ): SetValidationResult = when (exerciseType) {
        ExerciseType.WEIGHTED -> {
            when {
                weightMg == null && reps == null -> SetValidationResult.Empty
                weightMg == null -> SetValidationResult.Incomplete("Enter weight.")
                weightMg < 0L -> SetValidationResult.Incomplete("Weight cannot be negative.")
                reps == null -> SetValidationResult.Incomplete("Enter reps.")
                reps <= 0 -> SetValidationResult.Incomplete("Reps must be greater than 0.")
                else -> SetValidationResult.Valid
            }
        }
        ExerciseType.BODYWEIGHT -> {
            when (bodyweightMode ?: BodyweightMode.REPS_ONLY) {
                BodyweightMode.REPS_ONLY -> {
                    when {
                        reps == null -> SetValidationResult.Empty
                        reps <= 0 -> SetValidationResult.Incomplete("Reps must be greater than 0.")
                        else -> SetValidationResult.Valid
                    }
                }
                BodyweightMode.ADDED_WEIGHT -> {
                    when {
                        weightMg == null && reps == null -> SetValidationResult.Empty
                        weightMg == null -> SetValidationResult.Incomplete("Enter added weight.")
                        weightMg <= 0L -> SetValidationResult.Incomplete("Added weight must be greater than 0.")
                        reps == null -> SetValidationResult.Incomplete("Enter reps.")
                        reps <= 0 -> SetValidationResult.Incomplete("Reps must be greater than 0.")
                        else -> SetValidationResult.Valid
                    }
                }
                BodyweightMode.ASSISTED_WEIGHT -> {
                    when {
                        weightMg == null && reps == null -> SetValidationResult.Empty
                        weightMg == null -> SetValidationResult.Incomplete("Enter assisted weight.")
                        weightMg <= 0L -> SetValidationResult.Incomplete("Assisted weight must be greater than 0.")
                        reps == null -> SetValidationResult.Incomplete("Enter reps.")
                        reps <= 0 -> SetValidationResult.Incomplete("Reps must be greater than 0.")
                        else -> SetValidationResult.Valid
                    }
                }
            }
        }
        ExerciseType.DURATION -> {
            when {
                durationSeconds == null && weightMg == null -> SetValidationResult.Empty
                durationSeconds == null -> SetValidationResult.Incomplete("Enter duration.")
                durationSeconds < 1 -> SetValidationResult.Incomplete("Duration must be at least 1 second.")
                weightMg != null && weightMg < 0L -> SetValidationResult.Incomplete("Additional weight cannot be negative.")
                else -> SetValidationResult.Valid
            }
        }
    }

    /**
     * Parses a user-entered weight string into canonical milligrams.
     * Supports '.' or ',' decimal separator and up to 2 decimal places (PRD §5.5).
     */
    fun parseWeightToMg(raw: String, unit: WeightUnit): WeightParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return WeightParseResult.Empty

        val normalized = trimmed.replace(',', '.')
        if (normalized.startsWith("-")) {
            return WeightParseResult.Invalid("Weight cannot be negative.")
        }

        val decimalCount = normalized.count { it == '.' }
        if (decimalCount > 1) {
            return WeightParseResult.Invalid("Invalid weight format.")
        }

        val fractional = normalized.substringAfter('.', missingDelimiterValue = "")
        if (fractional.length > 2) {
            return WeightParseResult.Invalid("Use at most 2 decimal places.")
        }

        val bd = normalized.toBigDecimalOrNull()
            ?: return WeightParseResult.Invalid("Invalid weight value.")

        if (bd < BigDecimal.ZERO) {
            return WeightParseResult.Invalid("Weight cannot be negative.")
        }
        if (bd.toDouble() > MAX_WEIGHT_DISPLAY) {
            return WeightParseResult.Invalid("Weight value is too large.")
        }

        return WeightParseResult.Valid(WeightConverter.toCanonicalMg(bd, unit))
    }

    fun parseReps(raw: String): RepsParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return RepsParseResult.Empty
        val value = trimmed.toIntOrNull()
            ?: return RepsParseResult.Invalid("Enter a whole number for reps.")
        if (value <= 0) {
            return RepsParseResult.Invalid("Reps must be greater than 0.")
        }
        if (value > MAX_REPS) {
            return RepsParseResult.Invalid("Reps value is too large.")
        }
        return RepsParseResult.Valid(value)
    }

    /**
     * Parses duration entered either as `mm:ss` (e.g. `01:30`, `1:05`) or plain integer seconds (e.g. `90`).
     */
    fun parseDurationSeconds(raw: String): DurationParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return DurationParseResult.Empty

        val totalSeconds = if (':' in trimmed) {
            val parts = trimmed.split(':')
            if (parts.size != 2) {
                return DurationParseResult.Invalid("Use mm:ss or seconds.")
            }
            val mins = parts[0].ifEmpty { "0" }.toIntOrNull()
                ?: return DurationParseResult.Invalid("Use mm:ss or seconds.")
            val secs = parts[1].toIntOrNull()
                ?: return DurationParseResult.Invalid("Use mm:ss or seconds.")
            if (mins < 0 || secs < 0 || secs >= 60) {
                return DurationParseResult.Invalid("Seconds must be 00–59.")
            }
            mins * 60 + secs
        } else {
            trimmed.toIntOrNull()
                ?: return DurationParseResult.Invalid("Use mm:ss or seconds.")
        }

        if (totalSeconds < 1) {
            return DurationParseResult.Invalid("Duration must be at least 1 second.")
        }
        if (totalSeconds > MAX_DURATION_SECONDS) {
            return DurationParseResult.Invalid("Duration is too large.")
        }
        return DurationParseResult.Valid(totalSeconds)
    }

    fun formatDurationMmSs(seconds: Int): String {
        val clamped = seconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%02d:%02d".format(mins, secs)
    }

    fun formatElapsedDuration(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val hours = clamped / 3600L
        val mins = (clamped % 3600L) / 60L
        val secs = clamped % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%02d:%02d".format(mins, secs)
        }
    }

    fun formatWeightValue(weightMg: Long, unit: WeightUnit): String {
        val display = WeightConverter.mgToDisplay(weightMg, unit).stripTrailingZeros()
        return if (display.scale() <= 0) {
            display.toPlainString()
        } else {
            display.toPlainString()
        }
    }

    fun unitLabel(unit: WeightUnit): String = when (unit) {
        WeightUnit.KG -> "kg"
        WeightUnit.LB -> "lb"
    }
}
