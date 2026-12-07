package com.cycoel.gymtracker.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycoel.gymtracker.BuildConfig
import com.cycoel.gymtracker.R
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.domain.model.WeightUnit

/**
 * Full Settings Overview screen matching PRD §5.17 and Figma
 * `4 · Settings, Data Management & Onboarding.png` Screen 2.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsOverviewScreen(
    onNavigateBack: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenWorkout: () -> Unit,
    onOpenRestTimer: () -> Unit,
    onOpenDataManagement: () -> Unit,
    onOpenAbout: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = uiState.preferences

    val unitShort = if (prefs.weightUnit == WeightUnit.KG) "kg" else "lb"
    val restLabel = formatRestDurationShort(prefs.defaultRestDurationSeconds)

    val generalSubtitle = tr(
        id = "Tema · Bahasa · Satuan berat ($unitShort)",
        en = "Theme · Language · Weight unit ($unitShort)",
    )
    val workoutSubtitle = tr(
        id = "Preferensi sesi latihan",
        en = "Workout session preferences",
    )
    val restSubtitle = tr(
        id = "Default $restLabel · notifikasi",
        en = "Default $restLabel · notifications",
    )
    val dataSubtitle = tr(
        id = "Backup otomatis aktif · Export · Reset",
        en = "Automatic backup · Manual backup · Restore · Export · Reset",
    )
    val aboutSubtitle = tr(
        id = "Versi ${BuildConfig.VERSION_NAME} · privasi",
        en = "Version ${BuildConfig.VERSION_NAME} · privacy",
    )

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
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
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium, // 16dp
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsOverviewRow(
                        title = stringResource(R.string.settings_general_title),
                        subtitle = generalSubtitle,
                        onClick = onOpenGeneral,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = stringResource(R.string.settings_workout_title),
                        subtitle = workoutSubtitle,
                        onClick = onOpenWorkout,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = stringResource(R.string.settings_rest_timer_title),
                        subtitle = restSubtitle,
                        onClick = onOpenRestTimer,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = stringResource(R.string.settings_data_management_title),
                        subtitle = dataSubtitle,
                        onClick = onOpenDataManagement,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = stringResource(R.string.settings_about_title),
                        subtitle = aboutSubtitle,
                        onClick = onOpenAbout,
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.settings_privacy_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SettingsOverviewRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
