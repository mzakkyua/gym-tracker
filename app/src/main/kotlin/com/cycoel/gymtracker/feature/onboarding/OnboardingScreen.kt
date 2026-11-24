package com.cycoel.gymtracker.feature.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.R
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.components.GymTrackerFilterChip
import com.cycoel.gymtracker.core.ui.theme.LocalGymTrackerColors
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.feature.settings.formatRestDurationShort

private val ONBOARDING_REST_PRESETS = listOf(30, 60, 90, 120, 180, 300)

/**
 * Optional 6-step first-run Setup Wizard matching PRD §5.17 and Figma
 * `4 · Settings, Data Management & Onboarding.png` Screen 1.
 */
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StepProgressIndicator(
                    currentIndex = uiState.stepIndex,
                    totalSteps = uiState.totalSteps,
                )
                if (uiState.canGoBack) {
                    IconButton(
                        onClick = viewModel::onPreviousStep,
                        enabled = !uiState.isSaving,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!uiState.isLastStep) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = LocalGymTrackerColors.current.surfaceAlt,
                            modifier = Modifier
                                .height(48.dp)
                                .clip(MaterialTheme.shapes.large)
                                .clickable(
                                    enabled = !uiState.isSaving,
                                    role = Role.Button,
                                    onClick = viewModel::onSkipSetup,
                                ),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_skip),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Button(
                        onClick = {
                            if (uiState.isLastStep) {
                                viewModel.onFinishSetup()
                            } else {
                                viewModel.onNextStep()
                            }
                        },
                        enabled = !uiState.isSaving,
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
                        modifier = if (uiState.isLastStep) {
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        } else {
                            Modifier.height(48.dp)
                        },
                    ) {
                        Text(
                            text = if (uiState.isLastStep) {
                                stringResource(R.string.onboarding_finish)
                            } else {
                                stringResource(R.string.onboarding_next)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (uiState.currentStep) {
                OnboardingStep.WELCOME -> WelcomeStepContent()
                OnboardingStep.LANGUAGE -> LanguageStepContent(
                    selected = uiState.selectedLanguage,
                    onSelect = viewModel::onSelectLanguage,
                )
                OnboardingStep.THEME -> ThemeStepContent(
                    selected = uiState.selectedTheme,
                    onSelect = viewModel::onSelectTheme,
                )
                OnboardingStep.WEIGHT_UNIT -> WeightUnitStepContent(
                    selected = uiState.selectedWeightUnit,
                    onSelect = viewModel::onSelectWeightUnit,
                )
                OnboardingStep.WORKOUT_PREFERENCES -> WorkoutPreferencesStepContent(
                    restSeconds = uiState.selectedRestDurationSeconds,
                    autoStartRestTimer = uiState.autoStartRestTimer,
                    onSelectRestSeconds = viewModel::onSelectRestDurationSeconds,
                    onToggleAutoStart = viewModel::onToggleAutoStartRestTimer,
                )
                OnboardingStep.FINISH -> FinishStepContent(uiState = uiState)
            }
        }
    }
}

@Composable
private fun StepProgressIndicator(
    currentIndex: Int,
    totalSteps: Int,
) {
    val stepDesc = tr(
        id = "Langkah ${currentIndex + 1} dari $totalSteps",
        en = "Step ${currentIndex + 1} of $totalSteps",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = stepDesc },
    ) {
        repeat(totalSteps) { index ->
            val active = index == currentIndex
            val completed = index < currentIndex
            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(if (active) 24.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            active || completed -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outline
                        },
                    ),
            )
        }
    }
}

@Composable
private fun WelcomeStepContent() {
    Text(
        text = stringResource(R.string.onboarding_welcome_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(R.string.onboarding_welcome_subtitle),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WelcomeHighlightRow(
                icon = Icons.Default.Lock,
                text = stringResource(R.string.onboarding_welcome_point_offline),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            WelcomeHighlightRow(
                icon = Icons.Default.FitnessCenter,
                text = stringResource(R.string.onboarding_welcome_point_personal),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            WelcomeHighlightRow(
                icon = Icons.Default.Save,
                text = stringResource(R.string.onboarding_welcome_point_backup),
            )
        }
    }
}

@Composable
private fun WelcomeHighlightRow(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun LanguageStepContent(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    Text(
        text = stringResource(R.string.onboarding_language_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(R.string.onboarding_language_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    OnboardingRadioOptionCard(
        title = stringResource(R.string.settings_language_id),
        selected = selected == AppLanguage.INDONESIAN,
        onClick = { onSelect(AppLanguage.INDONESIAN) },
    )
    OnboardingRadioOptionCard(
        title = stringResource(R.string.settings_language_en),
        selected = selected == AppLanguage.ENGLISH,
        onClick = { onSelect(AppLanguage.ENGLISH) },
    )
}

@Composable
private fun ThemeStepContent(
    selected: AppTheme,
    onSelect: (AppTheme) -> Unit,
) {
    Text(
        text = stringResource(R.string.onboarding_theme_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(R.string.onboarding_theme_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    OnboardingRadioOptionCard(
        title = stringResource(R.string.settings_theme_system),
        selected = selected == AppTheme.SYSTEM,
        onClick = { onSelect(AppTheme.SYSTEM) },
    )
    OnboardingRadioOptionCard(
        title = stringResource(R.string.settings_theme_light),
        selected = selected == AppTheme.LIGHT,
        onClick = { onSelect(AppTheme.LIGHT) },
    )
    OnboardingRadioOptionCard(
        title = stringResource(R.string.settings_theme_dark),
        selected = selected == AppTheme.DARK,
        onClick = { onSelect(AppTheme.DARK) },
    )
}

@Composable
private fun WeightUnitStepContent(
    selected: WeightUnit,
    onSelect: (WeightUnit) -> Unit,
) {
    Text(
        text = stringResource(R.string.onboarding_unit_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(R.string.onboarding_unit_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    OnboardingRadioOptionCard(
        title = stringResource(R.string.settings_weight_unit_kg),
        selected = selected == WeightUnit.KG,
        onClick = { onSelect(WeightUnit.KG) },
    )
    OnboardingRadioOptionCard(
        title = stringResource(R.string.settings_weight_unit_lb),
        selected = selected == WeightUnit.LB,
        onClick = { onSelect(WeightUnit.LB) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutPreferencesStepContent(
    restSeconds: Int,
    autoStartRestTimer: Boolean,
    onSelectRestSeconds: (Int) -> Unit,
    onToggleAutoStart: (Boolean) -> Unit,
) {
    Text(
        text = stringResource(R.string.onboarding_workout_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(R.string.onboarding_workout_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.rest_default_duration_label),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ONBOARDING_REST_PRESETS.forEach { preset ->
                    GymTrackerFilterChip(
                        selected = restSeconds == preset,
                        label = formatRestDurationShort(preset),
                        onClick = { onSelectRestSeconds(preset) },
                    )
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleAutoStart(!autoStartRestTimer) }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_workout_autostart_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_workout_autostart_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = autoStartRestTimer,
                onCheckedChange = onToggleAutoStart,
            )
        }
    }
}

@Composable
private fun FinishStepContent(uiState: OnboardingUiState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = LocalGymTrackerColors.current.success,
            modifier = Modifier.size(32.dp),
        )
        Text(
            text = stringResource(R.string.onboarding_finish_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
    }
    Text(
        text = stringResource(R.string.onboarding_finish_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SummaryRow(
                label = stringResource(R.string.settings_language_label),
                value = when (uiState.selectedLanguage) {
                    AppLanguage.INDONESIAN -> stringResource(R.string.settings_language_id)
                    AppLanguage.ENGLISH -> stringResource(R.string.settings_language_en)
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            SummaryRow(
                label = stringResource(R.string.settings_theme_label),
                value = when (uiState.selectedTheme) {
                    AppTheme.SYSTEM -> stringResource(R.string.settings_theme_system)
                    AppTheme.LIGHT -> stringResource(R.string.settings_theme_light)
                    AppTheme.DARK -> stringResource(R.string.settings_theme_dark)
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            SummaryRow(
                label = stringResource(R.string.settings_weight_unit_label),
                value = when (uiState.selectedWeightUnit) {
                    WeightUnit.KG -> stringResource(R.string.settings_weight_unit_kg)
                    WeightUnit.LB -> stringResource(R.string.settings_weight_unit_lb)
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            SummaryRow(
                label = stringResource(R.string.settings_rest_timer_title),
                value = formatRestDurationShort(uiState.selectedRestDurationSeconds),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            SummaryRow(
                label = stringResource(R.string.settings_workout_autostart_title),
                value = if (uiState.autoStartRestTimer) {
                    tr("Aktif", "On")
                } else {
                    tr("Manual", "Manual")
                },
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun OnboardingRadioOptionCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(
                selected = selected,
                onClick = null, // Handled by parent clickable row for full >=48dp touch target
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
