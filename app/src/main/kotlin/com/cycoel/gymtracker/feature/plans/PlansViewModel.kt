package com.cycoel.gymtracker.feature.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.domain.model.EntityLifecycle
import com.cycoel.gymtracker.domain.model.WorkoutPlan
import com.cycoel.gymtracker.domain.repository.WorkoutPlanRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PlansViewModel @Inject constructor(
    private val workoutPlanRepository: WorkoutPlanRepository,
) : ViewModel() {

    private val pendingDeleteFlow = MutableStateFlow<WorkoutPlan?>(null)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PlansUiState> = combine(
        workoutPlanRepository.observeActiveAndArchived(),
        pendingDeleteFlow,
        errorMessageFlow,
        userMessageFlow,
    ) { plans, pendingDelete, errorMsg, userMsg ->
        val (active, archived) = plans.partition { it.lifecycle == EntityLifecycle.ACTIVE }
        PlansUiState(
            isLoading = false,
            activePlans = active,
            archivedPlans = archived,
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
    }.stateIn(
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
