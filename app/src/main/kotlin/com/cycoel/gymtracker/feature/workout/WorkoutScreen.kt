package com.cycoel.gymtracker.feature.workout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.core.i18n.AppLocaleManager
import com.cycoel.gymtracker.core.i18n.LocalAppLanguage
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.domain.model.ListViewMode
import com.cycoel.gymtracker.feature.categories.CategoriesTabContent
import com.cycoel.gymtracker.feature.categories.CategoriesViewModel
import com.cycoel.gymtracker.feature.exercises.ExercisesTabContent
import com.cycoel.gymtracker.feature.exercises.ExercisesViewModel
import com.cycoel.gymtracker.feature.plans.PlansTabContent
import com.cycoel.gymtracker.feature.plans.PlansViewModel
import com.cycoel.gymtracker.feature.session.AppSessionUiState

private enum class WorkoutMasterDataTab(val label: String) {
    PLANS("Plans"),
    EXERCISES("Exercises"),
    CATEGORIES("Categories"),
}

/**
 * Workout hub screen hosting Milestone 2 Master Data sub-tabs:
 * Plans, Exercises, and Categories (PRD §4, §5.1–§5.3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    sessionState: AppSessionUiState,
    onCreatePlan: () -> Unit,
    onEditPlan: (String) -> Unit,
    onStartPlan: (String) -> Unit,
    onResumeWorkout: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = WorkoutMasterDataTab.entries[selectedTabIndex]

    // Instantiate and collect ONLY the active sub-tab ViewModel so entering the Workout tab
    // does not trigger 3 concurrent ViewModel/Room pipelines on frame 1.
    val plansViewModel: PlansViewModel? = if (selectedTab == WorkoutMasterDataTab.PLANS) hiltViewModel() else null
    val exercisesViewModel: ExercisesViewModel? = if (selectedTab == WorkoutMasterDataTab.EXERCISES) hiltViewModel() else null
    val categoriesViewModel: CategoriesViewModel? = if (selectedTab == WorkoutMasterDataTab.CATEGORIES) hiltViewModel() else null

    val plansState = plansViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    val exercisesState = exercisesViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    val categoriesState = categoriesViewModel?.uiState?.collectAsStateWithLifecycle()?.value

    val snackbarHostState = remember { SnackbarHostState() }
    val appLanguage = LocalAppLanguage.current
    val haptic = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    LaunchedEffect(plansState?.userMessage, plansState?.errorMessage, appLanguage) {
        val message = plansState?.errorMessage ?: plansState?.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(message, appLanguage))
        plansViewModel?.onConsumeMessages()
    }

    LaunchedEffect(exercisesState?.userMessage, exercisesState?.errorMessage, appLanguage) {
        val message = exercisesState?.errorMessage ?: exercisesState?.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(message, appLanguage))
        exercisesViewModel?.onConsumeMessages()
    }

    LaunchedEffect(categoriesState?.userMessage, categoriesState?.errorMessage, appLanguage) {
        val message = categoriesState?.errorMessage ?: categoriesState?.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(message, appLanguage))
        categoriesViewModel?.onConsumeMessages()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = "Workout",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    if (selectedTab == WorkoutMasterDataTab.EXERCISES && exercisesState != null) {
                        val isList = exercisesState.viewMode == ListViewMode.LIST
                        IconButton(onClick = { exercisesViewModel?.onToggleViewMode() }) {
                            Icon(
                                imageVector = if (isList) {
                                    Icons.Default.GridView
                                } else {
                                    Icons.AutoMirrored.Filled.ViewList
                                },
                                contentDescription = if (isList) {
                                    tr("Ubah ke tampilan kartu", "Switch to card view")
                                } else {
                                    tr("Ubah ke tampilan daftar", "Switch to list view")
                                },
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = tr("Settings", "Settings"),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        floatingActionButton = {
            when (selectedTab) {
                WorkoutMasterDataTab.PLANS -> {
                    if (plansState != null && !plansState.isLoading && !plansState.isEmpty) {
                        val addPlanDesc = tr("Tambah Plan", "Add Plan")
                        ExtendedFloatingActionButton(
                            onClick = onCreatePlan,
                            modifier = Modifier.semantics { contentDescription = addPlanDesc },
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("Plan") },
                        )
                    }
                }
                WorkoutMasterDataTab.EXERCISES -> {
                    if (exercisesState != null && !exercisesState.isLoading && exercisesState.totalExerciseCount > 0) {
                        val addExDesc = tr("Tambah Exercise", "Add Exercise")
                        ExtendedFloatingActionButton(
                            onClick = { exercisesViewModel?.onOpenCreateEditor() },
                            modifier = Modifier.semantics { contentDescription = addExDesc },
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("Exercise") },
                        )
                    }
                }
                WorkoutMasterDataTab.CATEGORIES -> {
                    if (categoriesState != null && !categoriesState.isLoading && categoriesState.items.isNotEmpty()) {
                        val addCatDesc = tr("Tambah Category", "Add Category")
                        ExtendedFloatingActionButton(
                            onClick = { categoriesViewModel?.onOpenCreateEditor() },
                            modifier = Modifier.semantics { contentDescription = addCatDesc },
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("Category") },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.background,
                divider = {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                },
            ) {
                WorkoutMasterDataTab.entries.forEachIndexed { index, tab ->
                    val isSelected = selectedTabIndex == index
                    Tab(
                        selected = isSelected,
                        onClick = {
                            if (selectedTabIndex != index) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTabIndex = index
                            }
                        },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = {
                            Text(
                                text = tab.label,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        },
                    )
                }
            }

            when (selectedTab) {
                WorkoutMasterDataTab.PLANS -> {
                    val vm = plansViewModel
                    if (plansState != null && vm != null) {
                        PlansTabContent(
                            uiState = plansState,
                            activeDraftPlanName = if (sessionState.hasDraft) sessionState.draftPlanName else null,
                            onCreatePlan = onCreatePlan,
                            onEditPlan = onEditPlan,
                            onStartPlan = onStartPlan,
                            onResumeWorkout = onResumeWorkout,
                            onArchivePlan = vm::onArchivePlan,
                            onRestorePlan = vm::onRestorePlan,
                            onRequestDeletePlan = vm::onRequestDeletePlan,
                            onDismissDeletePlan = vm::onDismissDeletePlan,
                            onConfirmDeletePlan = vm::onConfirmDeletePlan,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                WorkoutMasterDataTab.EXERCISES -> {
                    val vm = exercisesViewModel
                    if (exercisesState != null && vm != null) {
                        ExercisesTabContent(
                            uiState = exercisesState,
                            onQueryChange = vm::onQueryChange,
                            onToggleTypeFilter = vm::onToggleTypeFilter,
                            onToggleCategoryFilter = vm::onToggleCategoryFilter,
                            onToggleIncludeArchived = vm::onToggleIncludeArchived,
                            onClearFilters = vm::onClearFilters,
                            onOpenCreateEditor = vm::onOpenCreateEditor,
                            onOpenEditEditor = vm::onOpenEditEditor,
                            onDismissEditor = vm::onDismissEditor,
                            onEditorNameChange = vm::onEditorNameChange,
                            onEditorTypeChange = vm::onEditorTypeChange,
                            onEditorToggleCategory = vm::onEditorToggleCategory,
                            onOpenInlineCategoryDialog = vm::onOpenInlineCategoryDialog,
                            onDismissInlineCategoryDialog = vm::onDismissInlineCategoryDialog,
                            onInlineCategoryNameChange = vm::onInlineCategoryNameChange,
                            onConfirmInlineCategory = vm::onConfirmInlineCategory,
                            onSaveEditor = vm::onSaveEditor,
                            onArchiveExercise = vm::onArchiveExercise,
                            onRestoreExercise = vm::onRestoreExercise,
                            onRequestDeleteExercise = vm::onRequestDeleteExercise,
                            onDismissDeleteExercise = vm::onDismissDeleteExercise,
                            onConfirmDeleteExercise = vm::onConfirmDeleteExercise,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                WorkoutMasterDataTab.CATEGORIES -> {
                    val vm = categoriesViewModel
                    if (categoriesState != null && vm != null) {
                        CategoriesTabContent(
                            uiState = categoriesState,
                            onSortModeChange = vm::onSortModeChange,
                            onOpenCreateEditor = vm::onOpenCreateEditor,
                            onOpenRenameEditor = vm::onOpenRenameEditor,
                            onDismissEditor = vm::onDismissEditor,
                            onEditorNameChange = vm::onEditorNameChange,
                            onSaveEditor = vm::onSaveEditor,
                            onMoveCategory = vm::onMoveCategory,
                            onRequestDeleteCategory = vm::onRequestDeleteCategory,
                            onDismissDeleteCategory = vm::onDismissDeleteCategory,
                            onConfirmDeleteCategory = vm::onConfirmDeleteCategory,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
