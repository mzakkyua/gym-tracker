package com.cycoel.gymtracker.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.R
import com.cycoel.gymtracker.domain.model.AppLanguage
import com.cycoel.gymtracker.domain.model.AppTheme
import com.cycoel.gymtracker.domain.model.WeightUnit
import com.cycoel.gymtracker.feature.onboarding.OnboardingRadioOptionCard

/**
 * General Settings screen (PRD §5.17):
 * - Theme: System Default, Light, Dark (instant apply)
 * - Language: Bahasa Indonesia (default), English (instant apply; user data not translated)
 * - Weight Unit: kg (default), lb (instant canonical conversion across app & export)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneralSettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = uiState.preferences

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_general_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Theme Card
            SettingsSectionCard(title = stringResource(R.string.settings_theme_label)) {
                OnboardingRadioOptionCard(
                    title = stringResource(R.string.settings_theme_system),
                    selected = prefs.theme == AppTheme.SYSTEM,
                    onClick = { viewModel.onSelectTheme(AppTheme.SYSTEM) },
                )
                OnboardingRadioOptionCard(
                    title = stringResource(R.string.settings_theme_light),
                    selected = prefs.theme == AppTheme.LIGHT,
                    onClick = { viewModel.onSelectTheme(AppTheme.LIGHT) },
                )
                OnboardingRadioOptionCard(
                    title = stringResource(R.string.settings_theme_dark),
                    selected = prefs.theme == AppTheme.DARK,
                    onClick = { viewModel.onSelectTheme(AppTheme.DARK) },
                )
            }

            // Language Card
            SettingsSectionCard(title = stringResource(R.string.settings_language_label)) {
                OnboardingRadioOptionCard(
                    title = stringResource(R.string.settings_language_id),
                    selected = prefs.language == AppLanguage.INDONESIAN,
                    onClick = { viewModel.onSelectLanguage(AppLanguage.INDONESIAN) },
                )
                OnboardingRadioOptionCard(
                    title = stringResource(R.string.settings_language_en),
                    selected = prefs.language == AppLanguage.ENGLISH,
                    onClick = { viewModel.onSelectLanguage(AppLanguage.ENGLISH) },
                )
                Text(
                    text = stringResource(R.string.settings_language_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // Weight Unit Card
            SettingsSectionCard(title = stringResource(R.string.settings_weight_unit_label)) {
                OnboardingRadioOptionCard(
                    title = stringResource(R.string.settings_weight_unit_kg),
                    selected = prefs.weightUnit == WeightUnit.KG,
                    onClick = { viewModel.onSelectWeightUnit(WeightUnit.KG) },
                )
                OnboardingRadioOptionCard(
                    title = stringResource(R.string.settings_weight_unit_lb),
                    selected = prefs.weightUnit == WeightUnit.LB,
                    onClick = { viewModel.onSelectWeightUnit(WeightUnit.LB) },
                )
            }
        }
    }
}

@Composable
internal fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}
