package com.cycoel.gymtracker.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.DispatcherProvider
import com.cycoel.gymtracker.core.common.flowOnIfNotNull
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.domain.history.HistoryDateTimeValidator
import com.cycoel.gymtracker.domain.history.HistoryFilterCriteria
import com.cycoel.gymtracker.domain.history.HistoryFilterEngine
import com.cycoel.gymtracker.domain.history.HistorySortOrder
import com.cycoel.gymtracker.domain.history.PendingSessionDeletionCoordinator
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.SessionExerciseStatus
import com.cycoel.gymtracker.domain.pr.PersonalRecordCalculator
import com.cycoel.gymtracker.domain.repository.ExerciseRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import com.cycoel.gymtracker.domain.workout.WorkoutCalculations
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class HistoryViewModel private constructor(
    workoutSessionRepository: WorkoutSessionRepository,
    exerciseRepository: ExerciseRepository,
    private val preferencesRepository: PreferencesRepository,
    private val deletionCoordinator: PendingSessionDeletionCoordinator,
    computeDispatcher: CoroutineDispatcher?,
) : ViewModel() {

    @Inject
    constructor(
        workoutSessionRepository: WorkoutSessionRepository,
        exerciseRepository: ExerciseRepository,
        preferencesRepository: PreferencesRepository,
        deletionCoordinator: PendingSessionDeletionCoordinator,
        dispatchers: DispatcherProvider,
    ) : this(
        workoutSessionRepository = workoutSessionRepository,
        exerciseRepository = exerciseRepository,
        preferencesRepository = preferencesRepository,
        deletionCoordinator = deletionCoordinator,
        computeDispatcher = dispatchers.default,
    )

    constructor(
        workoutSessionRepository: WorkoutSessionRepository,
        exerciseRepository: ExerciseRepository,
        preferencesRepository: PreferencesRepository,
        deletionCoordinator: PendingSessionDeletionCoordinator,
    ) : this(
        workoutSessionRepository = workoutSessionRepository,
        exerciseRepository = exerciseRepository,
        preferencesRepository = preferencesRepository,
        deletionCoordinator = deletionCoordinator,
        computeDispatcher = null,
    )

    private val criteriaFlow = MutableStateFlow(HistoryFilterCriteria())
    private val dialogStateFlow = MutableStateFlow(DialogFlags())

    private data class DialogFlags(
        val deleteConfirmTarget: HistorySessionItemUi? = null,
        val showDateFilterDialog: Boolean = false,
        val showPlanFilterDialog: Boolean = false,
        val showExerciseFilterDialog: Boolean = false,
        val showSortDialog: Boolean = false,
    )

    val uiState: StateFlow<HistoryUiState> = combine(
        workoutSessionRepository.observeAll(),
        exerciseRepository.observeActiveAndArchived(),
        preferencesRepository.preferences,
        deletionCoordinator.state,
        combine(criteriaFlow, dialogStateFlow) { c, d -> c to d },
    ) { allSessions, masterExercises, prefs, deletionState, (criteria, dialogs) ->
        val liveExerciseNames = masterExercises.associate { it.id to it.name }
        val visibleAllSessions = allSessions.filterNot { it.id in deletionState.pendingSessionIds }
        val prHighlightsBySession = PersonalRecordCalculator.computeHighlightsBySession(visibleAllSessions)

        val planOptions = HistoryFilterEngine.extractPlanOptions(visibleAllSessions)
        val exerciseOptions = HistoryFilterEngine.extractExerciseOptions(
            sessions = visibleAllSessions,
            liveExerciseNamesById = liveExerciseNames,
        )

        val filtered = HistoryFilterEngine.filterAndSort(
            sessions = visibleAllSessions,
            criteria = criteria,
            liveExerciseNamesById = liveExerciseNames,
        )

        val locale = AppLocaleManager.javaLocale(prefs.language)
        val dateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale)
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)

        val items = filtered.map { session ->
            val zone = HistoryDateTimeValidator.resolveSessionZoneId(session)
            val startZdt = Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zone)
            val totalVolumeMg = WorkoutCalculations.calculateSessionVolumeMgReps(session)
            val prCount = prHighlightsBySession[session.id]?.size ?: 0
            val exerciseNames = session.exercises.map {
                HistoryFilterEngine.resolveExerciseDisplayName(it, liveExerciseNames)
            }
            HistorySessionItemUi(
                sessionId = session.id,
                planName = session.planNameSnapshot,
                formattedDate = startZdt.format(dateFormatter),
                formattedTime = startZdt.format(timeFormatter),
                formattedDuration = AppLocaleManager.formatMinutesDuration(session.activeDurationSeconds, prefs.language),
                exerciseCount = session.exercises.size,
                completedExerciseCount = session.exercises.count { it.status == SessionExerciseStatus.COMPLETED },
                totalSets = WorkoutCalculations.calculateSessionTotalValidSets(session),
                formattedVolume = WorkoutCalculations.formatVolume(totalVolumeMg, prefs.weightUnit),
                prCount = prCount,
                exercisePreview = exerciseNames.take(3).joinToString(" · ") +
                    if (exerciseNames.size > 3) " +${exerciseNames.size - 3}" else "",
            )
        }

        HistoryUiState(
            isLoading = false,
            viewMode = prefs.historyListViewMode,
            weightUnit = prefs.weightUnit,
            criteria = criteria,
            sessions = items,
            totalSavedSessionCount = visibleAllSessions.size,
            availablePlans = planOptions,
            availableExercises = exerciseOptions,
            pendingUndo = deletionState.activeUndo,
            deleteConfirmTarget = dialogs.deleteConfirmTarget,
            showDateFilterDialog = dialogs.showDateFilterDialog,
            showPlanFilterDialog = dialogs.showPlanFilterDialog,
            showExerciseFilterDialog = dialogs.showExerciseFilterDialog,
            showSortDialog = dialogs.showSortDialog,
        )
    }.flowOnIfNotNull(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(isLoading = true),
    )

    fun onSearchQueryChange(query: String) {
        criteriaFlow.update { it.copy(searchQuery = query) }
    }

    fun onToggleViewMode() {
        val next = if (uiState.value.viewMode == ListViewMode.CARD) {
            ListViewMode.LIST
        } else {
            ListViewMode.CARD
        }
        viewModelScope.launch {
            preferencesRepository.setHistoryListViewMode(next)
        }
    }

    fun onOpenDateFilter() {
        dialogStateFlow.update { it.copy(showDateFilterDialog = true) }
    }

    fun onOpenPlanFilter() {
        dialogStateFlow.update { it.copy(showPlanFilterDialog = true) }
    }

    fun onOpenExerciseFilter() {
        dialogStateFlow.update { it.copy(showExerciseFilterDialog = true) }
    }

    fun onOpenSortDialog() {
        dialogStateFlow.update { it.copy(showSortDialog = true) }
    }

    fun onDismissDialogs() {
        dialogStateFlow.value = DialogFlags()
    }

    fun onApplyDateRange(startDate: LocalDate?, endDate: LocalDate?) {
        val ordered = if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            endDate to startDate
        } else {
            startDate to endDate
        }
        criteriaFlow.update { it.copy(startDate = ordered.first, endDate = ordered.second) }
        onDismissDialogs()
    }

    fun onSelectPlanFilter(planKey: String?) {
        criteriaFlow.update { it.copy(selectedPlanKey = planKey) }
        onDismissDialogs()
    }

    fun onSelectExerciseFilter(exerciseKey: String?) {
        criteriaFlow.update { it.copy(selectedExerciseKey = exerciseKey) }
        onDismissDialogs()
    }

    fun onSelectSortOrder(sortOrder: HistorySortOrder) {
        criteriaFlow.update { it.copy(sortOrder = sortOrder) }
        onDismissDialogs()
    }

    fun onClearAllFilters() {
        criteriaFlow.update {
            HistoryFilterCriteria(sortOrder = it.sortOrder)
        }
    }

    fun onRequestDelete(item: HistorySessionItemUi) {
        dialogStateFlow.update { it.copy(deleteConfirmTarget = item) }
    }

    fun onConfirmDelete() {
        val target = dialogStateFlow.value.deleteConfirmTarget ?: return
        dialogStateFlow.update { it.copy(deleteConfirmTarget = null) }
        deletionCoordinator.scheduleDelete(
            sessionId = target.sessionId,
            planName = target.planName,
        )
    }

    fun onUndoDelete() {
        deletionCoordinator.undoDelete()
    }

    companion object {
        fun formatMinutesDuration(activeDurationSeconds: Long): String {
            val safe = activeDurationSeconds.coerceAtLeast(0L)
            val totalMinutes = safe / 60L
            return when {
                totalMinutes == 0L && safe > 0L -> "<1 min"
                totalMinutes < 60L -> "$totalMinutes min"
                else -> {
                    val hrs = totalMinutes / 60L
                    val mins = totalMinutes % 60L
                    if (mins == 0L) "${hrs}h" else "${hrs}h ${mins}m"
                }
            }
        }
    }
}
