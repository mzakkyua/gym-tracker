package com.cycoel.gymtracker.feature.history.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.model.PersonalRecordType
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.SetInputValidator
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface WorkoutDetailEvent {
    data object NavigateBackAfterDelete : WorkoutDetailEvent
}

@HiltViewModel
class WorkoutDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    workoutSessionRepository: WorkoutSessionRepository,
    exerciseRepository: ExerciseRepository,
    preferencesRepository: PreferencesRepository,
    private val deletionCoordinator: PendingSessionDeletionCoordinator,
) : ViewModel() {

    private val sessionId: String = checkNotNull(savedStateHandle[ARG_SESSION_ID])
    private val showDeleteDialogFlow = MutableStateFlow(false)

    private val _events = MutableSharedFlow<WorkoutDetailEvent>()
    val events: SharedFlow<WorkoutDetailEvent> = _events.asSharedFlow()

    val uiState: StateFlow<WorkoutDetailUiState> = combine(
        workoutSessionRepository.observeAll(),
        exerciseRepository.observeActiveAndArchived(),
        preferencesRepository.preferences,
        deletionCoordinator.state,
        showDeleteDialogFlow,
    ) { allSessions, masterExercises, prefs, deletionState, showDeleteDialog ->
        val visibleSessions = allSessions.filterNot { it.id in deletionState.pendingSessionIds }
        val session = visibleSessions.firstOrNull { it.id == sessionId }
            ?: return@combine WorkoutDetailUiState(
                isLoading = false,
                notFound = true,
                sessionId = sessionId,
            )

        val liveNames = masterExercises.associate { it.id to it.name }
        val highlights = PersonalRecordCalculator
            .computeHighlightsBySession(visibleSessions)[session.id]
            .orEmpty()

        val locale = AppLocaleManager.javaLocale(prefs.language)
        val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", locale)
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)
        val zone = HistoryDateTimeValidator.resolveSessionZoneId(session)
        val startZdt = Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone)
        val endZdt = Instant.ofEpochMilli(session.endedAtEpochMs).atZone(zone)
        val crossesMidnight = endZdt.toLocalDate().isAfter(startZdt.toLocalDate())
        val nextDaySuffix = if (crossesMidnight) AppLocaleManager.pick(prefs.language, " (+1h)", " (+1d)") else ""
        val endTimeText = endZdt.format(timeFormatter) + nextDaySuffix
        val activeDurationText = SetInputValidator.formatElapsedDuration(session.activeDurationSeconds)

        fun localizedPrBadge(type: PersonalRecordType): String = when (type) {
            PersonalRecordType.MAX_WEIGHT -> AppLocaleManager.pick(prefs.language, "PR Berat Maks", "PR Max Weight")
            PersonalRecordType.MAX_REPS -> AppLocaleManager.pick(prefs.language, "PR Reps Maks", "PR Max Reps")
            PersonalRecordType.MAX_VOLUME -> AppLocaleManager.pick(prefs.language, "PR Volume Maks", "PR Max Volume")
            PersonalRecordType.MAX_DURATION -> AppLocaleManager.pick(prefs.language, "PR Durasi Maks", "PR Max Duration")
        }

        val exerciseCards = session.exercises
            .sortedBy { it.position }
            .map { exercise ->
                val exHighlights = highlights.filter { it.sessionExerciseId == exercise.id }
                val exerciseLevelBadges = exHighlights
                    .filter { it.sourceSetId == null }
                    .map { localizedPrBadge(it.recordType) }

                val setRows = exercise.sets
                    .sortedBy { it.position }
                    .mapIndexed { idx, set ->
                        val setBadges = exHighlights
                            .filter { it.sourceSetId == set.id }
                            .map { localizedPrBadge(it.recordType) }
                        WorkoutDetailSetUi(
                            setId = set.id,
                            setNumber = idx + 1,
                            summaryText = WorkoutCalculations.formatSetSummary(
                                exerciseType = exercise.exerciseTypeSnapshot,
                                set = set,
                                unit = prefs.weightUnit,
                            ),
                            prBadges = setBadges,
                        )
                    }

                WorkoutDetailExerciseUi(
                    id = exercise.id,
                    displayName = HistoryFilterEngine.resolveExerciseDisplayName(exercise, liveNames),
                    exerciseType = exercise.exerciseTypeSnapshot,
                    status = exercise.status,
                    exercisePrBadges = exerciseLevelBadges,
                    sets = setRows,
                )
            }

        val activeLabel = AppLocaleManager.pick(prefs.language, "Durasi Aktif", "Active Duration")
        WorkoutDetailUiState(
            isLoading = false,
            notFound = false,
            sessionId = session.id,
            planName = session.planNameSnapshot,
            formattedDate = startZdt.format(dateFormatter),
            formattedTimeAndDuration = "${startZdt.format(timeFormatter)} – $endTimeText · $activeLabel $activeDurationText",
            totalSets = WorkoutCalculations.calculateSessionTotalValidSets(session),
            totalReps = WorkoutCalculations.calculateSessionTotalReps(session),
            formattedVolume = WorkoutCalculations.formatVolume(
                WorkoutCalculations.calculateSessionVolumeMgReps(session),
                prefs.weightUnit,
            ),
            note = session.note,
            exercises = exerciseCards,
            showDeleteConfirmDialog = showDeleteDialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WorkoutDetailUiState(isLoading = true, sessionId = sessionId),
    )

    fun onRequestDelete() {
        showDeleteDialogFlow.value = true
    }

    fun onDismissDelete() {
        showDeleteDialogFlow.value = false
    }

    fun onConfirmDelete() {
        val current = uiState.value
        if (current.notFound || current.sessionId.isBlank()) return
        showDeleteDialogFlow.value = false
        deletionCoordinator.scheduleDelete(
            sessionId = current.sessionId,
            planName = current.planName,
        )
        viewModelScope.launch {
            _events.emit(WorkoutDetailEvent.NavigateBackAfterDelete)
        }
    }

    companion object {
        const val ARG_SESSION_ID = "sessionId"
    }
}
