package com.cycoel.gymtracker.domain.history

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingUndoDeletion(
    val sessionId: String,
    val planName: String,
    val remainingSeconds: Int,
    val token: Long,
)

data class PendingDeletionState(
    val pendingSessionIds: Set<String> = emptySet(),
    val activeUndo: PendingUndoDeletion? = null,
)

/**
 * Coordinates Workout History deletion with a 5-second Undo window (PRD §5.9, §7).
 *
 * Strategy:
 * - Soft-hides the session immediately across History & Calendar after confirmation.
 * - Counts down 5 seconds with an active Undo prompt.
 * - Tapping Undo cancels deletion losslessly (exact IDs, timestamps, and PR projections untouched).
 * - When the 5-second window expires (or a new delete supersedes it), permanently commits via
 *   [DeleteWorkoutSessionUseCase] and recalculates PR projections atomically.
 */
@Singleton
class PendingSessionDeletionCoordinator private constructor(
    private val deleteWorkoutSessionUseCase: DeleteWorkoutSessionUseCase,
    private val dispatcher: CoroutineDispatcher,
    private val undoWindowSeconds: Int,
    private val tickMillis: Long,
) {
    @Inject
    constructor(
        deleteWorkoutSessionUseCase: DeleteWorkoutSessionUseCase,
    ) : this(
        deleteWorkoutSessionUseCase = deleteWorkoutSessionUseCase,
        dispatcher = Dispatchers.Main.immediate,
        undoWindowSeconds = DEFAULT_UNDO_SECONDS,
        tickMillis = 1_000L,
    )

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _state = MutableStateFlow(PendingDeletionState())
    val state: StateFlow<PendingDeletionState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var tokenCounter: Long = 0L

    fun scheduleDelete(sessionId: String, planName: String) {
        val previous = _state.value.activeUndo
        if (previous != null && previous.sessionId != sessionId) {
            commitImmediately(previous.sessionId)
        }
        activeJob?.cancel()

        val token = ++tokenCounter
        _state.update { current ->
            current.copy(
                pendingSessionIds = current.pendingSessionIds + sessionId,
                activeUndo = PendingUndoDeletion(
                    sessionId = sessionId,
                    planName = planName,
                    remainingSeconds = undoWindowSeconds,
                    token = token,
                ),
            )
        }

        activeJob = scope.launch {
            for (remaining in undoWindowSeconds downTo 1) {
                _state.update { current ->
                    if (current.activeUndo?.token == token) {
                        current.copy(
                            activeUndo = current.activeUndo.copy(remainingSeconds = remaining),
                        )
                    } else {
                        current
                    }
                }
                delay(tickMillis)
            }
            executePermanentDelete(sessionId, token)
        }
    }

    fun undoDelete() {
        val currentUndo = _state.value.activeUndo ?: return
        activeJob?.cancel()
        activeJob = null
        _state.update { current ->
            current.copy(
                pendingSessionIds = current.pendingSessionIds - currentUndo.sessionId,
                activeUndo = null,
            )
        }
    }

    fun commitActiveNow() {
        val currentUndo = _state.value.activeUndo ?: return
        activeJob?.cancel()
        activeJob = null
        commitImmediately(currentUndo.sessionId)
    }

    private fun commitImmediately(sessionId: String) {
        val token = _state.value.activeUndo?.takeIf { it.sessionId == sessionId }?.token
        scope.launch {
            executePermanentDelete(sessionId, token)
        }
    }

    private suspend fun executePermanentDelete(sessionId: String, token: Long?) {
        runCatching {
            deleteWorkoutSessionUseCase(sessionId)
        }
        _state.update { current ->
            current.copy(
                pendingSessionIds = current.pendingSessionIds - sessionId,
                activeUndo = if (token == null || current.activeUndo?.token == token) {
                    null
                } else {
                    current.activeUndo
                },
            )
        }
    }

    companion object {
        const val DEFAULT_UNDO_SECONDS = 5

        fun createForTest(
            deleteWorkoutSessionUseCase: DeleteWorkoutSessionUseCase,
            dispatcher: CoroutineDispatcher,
            undoWindowSeconds: Int = DEFAULT_UNDO_SECONDS,
            tickMillis: Long = 1_000L,
        ): PendingSessionDeletionCoordinator = PendingSessionDeletionCoordinator(
            deleteWorkoutSessionUseCase = deleteWorkoutSessionUseCase,
            dispatcher = dispatcher,
            undoWindowSeconds = undoWindowSeconds,
            tickMillis = tickMillis,
        )
    }
}
