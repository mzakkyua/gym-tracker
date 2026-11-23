package com.cycoel.gymtracker.feature.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// Milestone 0 placeholder.
// Milestone 5: implement Analytics (PRD §5.12 — Overall, Exercise Progress, Volume, PR).
@Composable
fun AnalyticsScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = "Analytics", style = MaterialTheme.typography.headlineMedium)
    }
}
