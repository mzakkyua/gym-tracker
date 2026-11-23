package com.cycoel.gymtracker.data.local.database

import androidx.room.TypeConverter
import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus

/**
 * Explicit string-backed Room TypeConverters so stored enum values are readable and immune
 * to ordinal reordering across future schema versions.
 */
class GymTrackerTypeConverters {

    @TypeConverter
    fun fromExerciseType(value: ExerciseType): String = value.name

    @TypeConverter
    fun toExerciseType(value: String): ExerciseType = ExerciseType.valueOf(value)

    @TypeConverter
    fun fromEntityLifecycle(value: EntityLifecycle): String = value.name

    @TypeConverter
    fun toEntityLifecycle(value: String): EntityLifecycle = EntityLifecycle.valueOf(value)

    @TypeConverter
    fun fromBodyweightMode(value: BodyweightMode?): String? = value?.name

    @TypeConverter
    fun toBodyweightMode(value: String?): BodyweightMode? = value?.let { BodyweightMode.valueOf(it) }

    @TypeConverter
    fun fromSessionExerciseStatus(value: SessionExerciseStatus): String = value.name

    @TypeConverter
    fun toSessionExerciseStatus(value: String): SessionExerciseStatus =
        SessionExerciseStatus.valueOf(value)

    @TypeConverter
    fun fromWorkoutSetStatus(value: WorkoutSetStatus): String = value.name

    @TypeConverter
    fun toWorkoutSetStatus(value: String): WorkoutSetStatus = WorkoutSetStatus.valueOf(value)

    @TypeConverter
    fun fromWorkoutDraftState(value: WorkoutDraftState): String = value.name

    @TypeConverter
    fun toWorkoutDraftState(value: String): WorkoutDraftState = WorkoutDraftState.valueOf(value)

    @TypeConverter
    fun fromRestTimerStatus(value: RestTimerStatus): String = value.name

    @TypeConverter
    fun toRestTimerStatus(value: String): RestTimerStatus = RestTimerStatus.valueOf(value)

    @TypeConverter
    fun fromPersonalRecordType(value: PersonalRecordType): String = value.name

    @TypeConverter
    fun toPersonalRecordType(value: String): PersonalRecordType =
        PersonalRecordType.valueOf(value)
}
