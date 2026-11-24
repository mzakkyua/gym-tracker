package com.cycoel.gymtracker.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cycoel.gymtracker.BuildConfig
import kotlinx.coroutines.launch

/**
 * Minimal Settings Overview screen for Milestone 6 (Decision #3; Figma Screen 2).
 * Opens Data Management; General, Workout, Rest Timer, and About screens are scoped to Milestone 7.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsOverviewScreen(
    onNavigateBack: () -> Unit,
    onOpenDataManagement: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showComingInM7(section: String) {
        scope.launch {
            snackbarHostState.showSnackbar("$section settings will be available in Milestone 7.")
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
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
                        title = "General",
                        subtitle = "Theme · Language · Weight unit (kg)",
                        enabled = true,
                        onClick = { showComingInM7("General") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = "Workout",
                        subtitle = "Workout session preferences",
                        enabled = true,
                        onClick = { showComingInM7("Workout") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = "Rest Timer",
                        subtitle = "Default 3 min · notifications",
                        enabled = true,
                        onClick = { showComingInM7("Rest Timer") },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = "Data Management",
                        subtitle = "Automatic backup · Manual backup · Restore · Export · Reset",
                        enabled = true,
                        onClick = onOpenDataManagement,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsOverviewRow(
                        title = "About",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} · local-only privacy",
                        enabled = true,
                        onClick = { showComingInM7("About") },
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "All data is stored locally on this device. No account, cloud sync, or third-party analytics.",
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
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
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
            contentDescription = "Open $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
