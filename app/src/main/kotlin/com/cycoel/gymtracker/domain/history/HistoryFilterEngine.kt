package com.cycoel.gymtracker.domain.history

import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.model.WorkoutSessionExercise
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import java.time.LocalDate

enum class HistorySortOrder {
    NEWEST_FIRST,
    OLDEST_FIRST,
    DURATION,
    TOTAL_VOLUME,
}

data class HistoryFilterCriteria(
    val searchQuery: String = "",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val selectedPlanKey: String? = null,
    val selectedExerciseKey: String? = null,
    val sortOrder: HistorySortOrder = HistorySortOrder.NEWEST_FIRST,
) {
    val hasActiveDateFilter: Boolean get() = startDate != null || endDate != null
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            hasActiveDateFilter ||
            selectedPlanKey != null ||
            selectedExerciseKey != null
}

data class HistoryFilterOption(
    val key: String,
    val label: String,
)

/**
 * Pure domain search, filter, sort, and Global Rename display-name resolution for Workout History
 * (PRD §5.1, §5.9).
 */
object HistoryFilterEngine {

    /**
     * Global Rename (PRD §5.1): uses the live master Exercise name when linked to a non-deleted
     * master Exercise, falling back to the historical snapshot for deleted tombstones.
     */
    fun resolveExerciseDisplayName(
        exercise: WorkoutSessionExercise,
        liveExerciseNamesById: Map<String, String>,
    ): String {
        val masterId = exercise.exerciseId
        if (masterId != null) {
            val liveName = liveExerciseNamesById[masterId]
            if (!liveName.isNullOrBlank()) return liveName
        }
        return exercise.exerciseNameSnapshot
    }

    fun planFilterKey(session: WorkoutSession): String =
        session.planId?.let { "plan_id:$it" }
            ?: "plan_snap:${session.planNameSnapshot.trim().lowercase()}"

    fun exerciseFilterKey(exercise: WorkoutSessionExercise): String =
        exercise.exerciseId?.let { "ex_id:$it" }
            ?: "ex_snap:${exercise.exerciseNameSnapshot.trim().lowercase()}"

    fun extractPlanOptions(sessions: List<WorkoutSession>): List<HistoryFilterOption> {
        val byKey = LinkedHashMap<String, String>()
        sessions
            .sortedByDescending { it.startedAtEpochMs }
            .forEach { session ->
                val key = planFilterKey(session)
                if (key !in byKey) {
                    byKey[key] = session.planNameSnapshot
                }
            }
        return byKey.entries
            .map { HistoryFilterOption(key = it.key, label = it.value) }
            .sortedBy { it.label.lowercase() }
    }

    fun extractExerciseOptions(
        sessions: List<WorkoutSession>,
        liveExerciseNamesById: Map<String, String>,
    ): List<HistoryFilterOption> {
        val byKey = LinkedHashMap<String, String>()
        sessions.forEach { session ->
            session.exercises.forEach { exercise ->
                val key = exerciseFilterKey(exercise)
                if (key !in byKey) {
                    byKey[key] = resolveExerciseDisplayName(exercise, liveExerciseNamesById)
                }
            }
        }
        return byKey.entries
            .map { HistoryFilterOption(key = it.key, label = it.value) }
            .sortedBy { it.label.lowercase() }
    }

    fun filterAndSort(
        sessions: List<WorkoutSession>,
        criteria: HistoryFilterCriteria,
        liveExerciseNamesById: Map<String, String>,
    ): List<WorkoutSession> {
        val normalizedQuery = criteria.searchQuery.trim().lowercase()

        val filtered = sessions.filter { session ->
            val matchesQuery = if (normalizedQuery.isEmpty()) {
                true
            } else {
                session.planNameSnapshot.lowercase().contains(normalizedQuery) ||
                    session.exercises.any { ex ->
                        resolveExerciseDisplayName(ex, liveExerciseNamesById)
                            .lowercase()
                            .contains(normalizedQuery)
                    }
            }

            val sessionDate = HistoryDateTimeValidator.resolveSessionLocalDate(session)
            val matchesStart = criteria.startDate == null || !sessionDate.isBefore(criteria.startDate)
            val matchesEnd = criteria.endDate == null || !sessionDate.isAfter(criteria.endDate)

            val matchesPlan = criteria.selectedPlanKey == null ||
                planFilterKey(session) == criteria.selectedPlanKey

            val matchesExercise = criteria.selectedExerciseKey == null ||
                session.exercises.any { exerciseFilterKey(it) == criteria.selectedExerciseKey }

            matchesQuery && matchesStart && matchesEnd && matchesPlan && matchesExercise
        }

        return when (criteria.sortOrder) {
            HistorySortOrder.NEWEST_FIRST -> filtered.sortedWith(
                compareByDescending<WorkoutSession> { it.startedAtEpochMs }
                    .thenByDescending { it.savedAtEpochMs },
            )
            HistorySortOrder.OLDEST_FIRST -> filtered.sortedWith(
                compareBy<WorkoutSession> { it.startedAtEpochMs }
                    .thenBy { it.savedAtEpochMs },
            )
            HistorySortOrder.DURATION -> filtered.sortedWith(
                compareByDescending<WorkoutSession> { it.activeDurationSeconds }
                    .thenByDescending { it.startedAtEpochMs },
            )
            HistorySortOrder.TOTAL_VOLUME -> filtered.sortedWith(
                compareByDescending<WorkoutSession> { WorkoutCalculations.calculateSessionVolumeMgReps(it) }
                    .thenByDescending { it.startedAtEpochMs },
            )
        }
    }
}
