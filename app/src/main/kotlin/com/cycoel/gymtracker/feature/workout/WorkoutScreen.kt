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
    plansViewModel: PlansViewModel = hiltViewModel(),
    exercisesViewModel: ExercisesViewModel = hiltViewModel(),
    categoriesViewModel: CategoriesViewModel = hiltViewModel(),
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = WorkoutMasterDataTab.entries[selectedTabIndex]

    val plansState by plansViewModel.uiState.collectAsStateWithLifecycle()
    val exercisesState by exercisesViewModel.uiState.collectAsStateWithLifecycle()
    val categoriesState by categoriesViewModel.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val appLanguage = LocalAppLanguage.current
    val haptic = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    LaunchedEffect(plansState.userMessage, plansState.errorMessage, appLanguage) {
        val message = plansState.errorMessage ?: plansState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(message, appLanguage))
        plansViewModel.onConsumeMessages()
    }

    LaunchedEffect(exercisesState.userMessage, exercisesState.errorMessage, appLanguage) {
        val message = exercisesState.errorMessage ?: exercisesState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(message, appLanguage))
        exercisesViewModel.onConsumeMessages()
    }

    LaunchedEffect(categoriesState.userMessage, categoriesState.errorMessage, appLanguage) {
        val message = categoriesState.errorMessage ?: categoriesState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppLocaleManager.localizeDomainError(message, appLanguage))
        categoriesViewModel.onConsumeMessages()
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
                    if (selectedTab == WorkoutMasterDataTab.EXERCISES) {
                        val isList = exercisesState.viewMode == ListViewMode.LIST
                        IconButton(onClick = exercisesViewModel::onToggleViewMode) {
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
                    if (!plansState.isLoading && !plansState.isEmpty) {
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
                    if (!exercisesState.isLoading && exercisesState.totalExerciseCount > 0) {
                        val addExDesc = tr("Tambah Exercise", "Add Exercise")
                        ExtendedFloatingActionButton(
                            onClick = exercisesViewModel::onOpenCreateEditor,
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
                    if (!categoriesState.isLoading && categoriesState.items.isNotEmpty()) {
                        val addCatDesc = tr("Tambah Category", "Add Category")
                        ExtendedFloatingActionButton(
                            onClick = categoriesViewModel::onOpenCreateEditor,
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
                    PlansTabContent(
                        uiState = plansState,
                        activeDraftPlanName = if (sessionState.hasDraft) sessionState.draftPlanName else null,
                        onCreatePlan = onCreatePlan,
                        onEditPlan = onEditPlan,
                        onStartPlan = onStartPlan,
                        onResumeWorkout = onResumeWorkout,
                        onArchivePlan = plansViewModel::onArchivePlan,
                        onRestorePlan = plansViewModel::onRestorePlan,
                        onRequestDeletePlan = plansViewModel::onRequestDeletePlan,
                        onDismissDeletePlan = plansViewModel::onDismissDeletePlan,
                        onConfirmDeletePlan = plansViewModel::onConfirmDeletePlan,
                        modifier = Modifier.weight(1f),
                    )
                }
                WorkoutMasterDataTab.EXERCISES -> {
                    ExercisesTabContent(
                        uiState = exercisesState,
                        onQueryChange = exercisesViewModel::onQueryChange,
                        onToggleTypeFilter = exercisesViewModel::onToggleTypeFilter,
                        onToggleCategoryFilter = exercisesViewModel::onToggleCategoryFilter,
                        onToggleIncludeArchived = exercisesViewModel::onToggleIncludeArchived,
                        onClearFilters = exercisesViewModel::onClearFilters,
                        onOpenCreateEditor = exercisesViewModel::onOpenCreateEditor,
                        onOpenEditEditor = exercisesViewModel::onOpenEditEditor,
                        onDismissEditor = exercisesViewModel::onDismissEditor,
                        onEditorNameChange = exercisesViewModel::onEditorNameChange,
                        onEditorTypeChange = exercisesViewModel::onEditorTypeChange,
                        onEditorToggleCategory = exercisesViewModel::onEditorToggleCategory,
                        onOpenInlineCategoryDialog = exercisesViewModel::onOpenInlineCategoryDialog,
                        onDismissInlineCategoryDialog = exercisesViewModel::onDismissInlineCategoryDialog,
                        onInlineCategoryNameChange = exercisesViewModel::onInlineCategoryNameChange,
                        onConfirmInlineCategory = exercisesViewModel::onConfirmInlineCategory,
                        onSaveEditor = exercisesViewModel::onSaveEditor,
                        onArchiveExercise = exercisesViewModel::onArchiveExercise,
                        onRestoreExercise = exercisesViewModel::onRestoreExercise,
                        onRequestDeleteExercise = exercisesViewModel::onRequestDeleteExercise,
                        onDismissDeleteExercise = exercisesViewModel::onDismissDeleteExercise,
                        onConfirmDeleteExercise = exercisesViewModel::onConfirmDeleteExercise,
                        modifier = Modifier.weight(1f),
                    )
                }
                WorkoutMasterDataTab.CATEGORIES -> {
                    CategoriesTabContent(
                        uiState = categoriesState,
                        onSortModeChange = categoriesViewModel::onSortModeChange,
                        onOpenCreateEditor = categoriesViewModel::onOpenCreateEditor,
                        onOpenRenameEditor = categoriesViewModel::onOpenRenameEditor,
                        onDismissEditor = categoriesViewModel::onDismissEditor,
                        onEditorNameChange = categoriesViewModel::onEditorNameChange,
                        onSaveEditor = categoriesViewModel::onSaveEditor,
                        onMoveCategory = categoriesViewModel::onMoveCategory,
                        onRequestDeleteCategory = categoriesViewModel::onRequestDeleteCategory,
                        onDismissDeleteCategory = categoriesViewModel::onDismissDeleteCategory,
                        onConfirmDeleteCategory = categoriesViewModel::onConfirmDeleteCategory,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
