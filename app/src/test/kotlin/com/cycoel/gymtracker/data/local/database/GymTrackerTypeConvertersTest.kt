package com.cycoel.gymtracker.data.local.database

import com.cycoel.gymtracker.domain.model.BodyweightMode
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.ExerciseType
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.model.WorkoutDraftState
import com.cycoel.gymtracker.domain.model.WorkoutSetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GymTrackerTypeConvertersTest {

    private val converters = GymTrackerTypeConverters()

    @Test
    fun allEnumConverters_roundTripCleanly() {
        ExerciseType.entries.forEach {
            assertEquals(it, converters.toExerciseType(converters.fromExerciseType(it)))
        }
        EntityLifecycle.entries.forEach {
            assertEquals(it, converters.toEntityLifecycle(converters.fromEntityLifecycle(it)))
        }
        assertNull(converters.toBodyweightMode(converters.fromBodyweightMode(null)))
        BodyweightMode.entries.forEach {
            assertEquals(it, converters.toBodyweightMode(converters.fromBodyweightMode(it)))
        }
        SessionExerciseStatus.entries.forEach {
            assertEquals(
                it,
                converters.toSessionExerciseStatus(converters.fromSessionExerciseStatus(it)),
            )
        }
        WorkoutSetStatus.entries.forEach {
            assertEquals(it, converters.toWorkoutSetStatus(converters.fromWorkoutSetStatus(it)))
        }
        WorkoutDraftState.entries.forEach {
            assertEquals(it, converters.toWorkoutDraftState(converters.fromWorkoutDraftState(it)))
        }
        RestTimerStatus.entries.forEach {
            assertEquals(it, converters.toRestTimerStatus(converters.fromRestTimerStatus(it)))
        }
        PersonalRecordType.entries.forEach {
            assertEquals(it, converters.toPersonalRecordType(converters.fromPersonalRecordType(it)))
        }
    }
}
