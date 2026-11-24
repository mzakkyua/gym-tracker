package com.cycoel.gymtracker.feature.settings

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.CategorySortMode
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.domain.model.RestTimerStatus
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.domain.repository.ActiveDraftRepository
import com.cycoel.gymtracker.domain.repository.PreferencesRepository
import com.cycoel.gymtracker.domain.timer.RestTimerScheduler
import com.cycoel.gymtracker.domain.workout.WorkoutSessionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates all Settings screens: Overview, General, Workout, Rest Timer, and About
 * (PRD §5.6, §5.17; TA §4.11, §7).
 *
 * Updating default rest duration persists to [PreferencesRepository] ONLY and never mutates
 * a currently running timer in [ActiveDraftRepository] (PRD §5.6).
 */
@HiltViewModel
class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val activeDraftRepository: ActiveDraftRepository,
    private val restTimerScheduler: RestTimerScheduler,
    private val sdkIntProvider: () -> Int,
) : ViewModel() {

    @Inject
    constructor(
        preferencesRepository: PreferencesRepository,
        activeDraftRepository: ActiveDraftRepository,
        restTimerScheduler: RestTimerScheduler,
    ) : this(
        preferencesRepository = preferencesRepository,
        activeDraftRepository = activeDraftRepository,
        restTimerScheduler = restTimerScheduler,
        sdkIntProvider = { Build.VERSION.SDK_INT },
    )

    private data class LocalState(
        val permissionRefreshTick: Long = 0L,
        val showCustomRestDialog: Boolean = false,
        val customMinutesInput: String = "",
        val customSecondsInput: String = "",
        val customDurationError: String? = null,
    )

    private val localFlow = MutableStateFlow(LocalState())

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferences,
        activeDraftRepository.observeActiveDraft(),
        localFlow,
    ) { prefs, draft, local ->
        val sdk = sdkIntProvider()
        SettingsUiState(
            preferences = prefs,
            hasNotificationPermission = restTimerScheduler.hasNotificationPermission(),
            canScheduleExactAlarms = restTimerScheduler.canScheduleExactAlarms(),
            isApi33OrHigher = sdk >= Build.VERSION_CODES.TIRAMISU,
            isApi31OrHigher = sdk >= Build.VERSION_CODES.S,
            hasRunningRestTimer = draft?.timerStatus == RestTimerStatus.RUNNING,
            showCustomRestDialog = local.showCustomRestDialog,
            customMinutesInput = local.customMinutesInput,
            customSecondsInput = local.customSecondsInput,
            customDurationError = local.customDurationError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(),
    )

    // ── General Settings ─────────────────────────────────────────────────────

    fun onSelectTheme(theme: AppTheme) {
        viewModelScope.launch { preferencesRepository.setTheme(theme) }
    }

    fun onSelectLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setLanguage(language) }
    }

    fun onSelectWeightUnit(unit: WeightUnit) {
        viewModelScope.launch { preferencesRepository.setWeightUnit(unit) }
    }

    // ── Workout Settings ─────────────────────────────────────────────────────

    fun onToggleAutoStartRestTimer(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoStartRestTimer(enabled) }
    }

    fun onSelectExerciseListViewMode(mode: ListViewMode) {
        viewModelScope.launch { preferencesRepository.setExerciseListViewMode(mode) }
    }

    fun onSelectHistoryListViewMode(mode: ListViewMode) {
        viewModelScope.launch { preferencesRepository.setHistoryListViewMode(mode) }
    }

    fun onSelectCategorySortMode(mode: CategorySortMode) {
        viewModelScope.launch { preferencesRepository.setCategorySortMode(mode) }
    }

    // ── Rest Timer Settings ──────────────────────────────────────────────────

    fun onSelectDefaultRestDuration(seconds: Int) {
        if (seconds !in WorkoutSessionEngine.MIN_REST_DURATION_SECONDS..WorkoutSessionEngine.MAX_REST_DURATION_SECONDS) {
            return
        }
        viewModelScope.launch {
            preferencesRepository.setDefaultRestDurationSeconds(seconds)
        }
    }

    fun onOpenCustomRestDialog() {
        val current = uiState.value.preferences.defaultRestDurationSeconds
        val mins = current / 60
        val secs = current % 60
        localFlow.update {
            it.copy(
                showCustomRestDialog = true,
                customMinutesInput = mins.toString(),
                customSecondsInput = secs.toString(),
                customDurationError = null,
            )
        }
    }

    fun onDismissCustomRestDialog() {
        localFlow.update {
            it.copy(showCustomRestDialog = false, customDurationError = null)
        }
    }

    fun onCustomMinutesChange(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(2)
        localFlow.update { it.copy(customMinutesInput = digits, customDurationError = null) }
    }

    fun onCustomSecondsChange(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(2)
        localFlow.update { it.copy(customSecondsInput = digits, customDurationError = null) }
    }

    fun onConfirmCustomRestDuration() {
        val state = localFlow.value
        val mins = state.customMinutesInput.toIntOrNull() ?: 0
        val secs = state.customSecondsInput.toIntOrNull() ?: 0
        val totalSeconds = mins * 60 + secs
        if (totalSeconds !in WorkoutSessionEngine.MIN_REST_DURATION_SECONDS..WorkoutSessionEngine.MAX_REST_DURATION_SECONDS) {
            localFlow.update { it.copy(customDurationError = "INVALID_RANGE") }
            return
        }
        localFlow.update { it.copy(showCustomRestDialog = false, customDurationError = null) }
        onSelectDefaultRestDuration(totalSeconds)
    }

    fun onToggleRestAudio(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRestTimerAudioEnabled(enabled) }
    }

    fun onToggleRestVisual(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRestTimerVisualEnabled(enabled) }
    }

    fun onToggleRestVibration(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRestTimerVibrationEnabled(enabled) }
    }

    fun onRefreshPermissions() {
        localFlow.update { it.copy(permissionRefreshTick = it.permissionRefreshTick + 1L) }
    }

    companion object {
        val PRESET_SECONDS: List<Int> = listOf(30, 60, 90, 120, 180, 300)
    }
}
