package com.cycoel.gymtracker.feature.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.core.common.DispatcherProvider
import com.cycoel.gymtracker.core.common.flowOnIfNotNull
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.domain.model.WorkoutSession
import com.cycoel.gymtracker.domain.repository.WorkoutPlanRepository
import com.cycoel.gymtracker.domain.repository.WorkoutSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PlansViewModel private constructor(
    private val workoutPlanRepository: WorkoutPlanRepository,
    sessionsFlow: Flow<List<WorkoutSession>>,
    computeDispatcher: CoroutineDispatcher?,
) : ViewModel() {

    @Inject
    constructor(
        workoutPlanRepository: WorkoutPlanRepository,
        workoutSessionRepository: WorkoutSessionRepository,
        dispatchers: DispatcherProvider,
    ) : this(
        workoutPlanRepository = workoutPlanRepository,
        sessionsFlow = workoutSessionRepository.observeAll(),
        computeDispatcher = dispatchers.default,
    )

    /** Convenience constructor for unit tests that only supply [WorkoutPlanRepository]. */
    constructor(workoutPlanRepository: WorkoutPlanRepository) : this(
        workoutPlanRepository = workoutPlanRepository,
        sessionsFlow = flowOf(emptyList()),
        computeDispatcher = null,
    )

    private val pendingDeleteFlow = MutableStateFlow<WorkoutPlan?>(null)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PlansUiState> = combine(
        workoutPlanRepository.observeActiveAndArchived(),
        sessionsFlow,
        pendingDeleteFlow,
        errorMessageFlow,
        userMessageFlow,
    ) { plans, sessions, pendingDelete, errorMsg, userMsg ->
        val (active, archived) = plans.partition { it.lifecycle == EntityLifecycle.ACTIVE }
        val lastUsedByPlanId = HashMap<String, Long>()
        sessions.forEach { session ->
            val pid = session.planId ?: return@forEach
            val existing = lastUsedByPlanId[pid]
            if (existing == null || session.startedAtEpochMs > existing) {
                lastUsedByPlanId[pid] = session.startedAtEpochMs
            }
        }
        PlansUiState(
            isLoading = false,
            activePlans = active,
            archivedPlans = archived,
            lastUsedAtByPlanId = lastUsedByPlanId,
            pendingDeletePlan = pendingDelete,
            errorMessage = errorMsg,
            userMessage = userMsg,
        )
    }.catch { throwable ->
        emit(
            PlansUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "Failed to load workout plans.",
            ),
        )
    }.flowOnIfNotNull(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlansUiState(isLoading = true),
    )

    fun onArchivePlan(plan: WorkoutPlan) {
        viewModelScope.launch {
            try {
                workoutPlanRepository.archive(plan.id)
                userMessageFlow.value = "Plan \"${plan.name}\" archived."
            } catch (e: Exception) {
                errorMessageFlow.value = e.message ?: "Failed to archive plan."
            }
        }
    }

    fun onRestorePlan(plan: WorkoutPlan) {
        viewModelScope.launch {
            try {
                workoutPlanRepository.restore(plan.id)
                userMessageFlow.value = "Plan \"${plan.name}\" restored."
            } catch (e: Exception) {
                errorMessageFlow.value = e.message ?: "Failed to restore plan."
            }
        }
    }

    fun onRequestDeletePlan(plan: WorkoutPlan) {
        pendingDeleteFlow.value = plan
    }

    fun onDismissDeletePlan() {
        pendingDeleteFlow.value = null
    }

    fun onConfirmDeletePlan() {
        val target = pendingDeleteFlow.value ?: return
        viewModelScope.launch {
            try {
                workoutPlanRepository.deletePermanently(target.id)
                pendingDeleteFlow.value = null
                userMessageFlow.value = "Plan \"${target.name}\" deleted permanently."
            } catch (e: Exception) {
                pendingDeleteFlow.value = null
                errorMessageFlow.value = e.message ?: "Failed to delete plan."
            }
        }
    }

    fun onConsumeMessages() {
        errorMessageFlow.value = null
        userMessageFlow.value = null
    }
}
