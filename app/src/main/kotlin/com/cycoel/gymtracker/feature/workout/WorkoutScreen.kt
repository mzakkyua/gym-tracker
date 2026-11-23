package com.cycoel.gymtracker.feature.workout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// Milestone 0 placeholder.
// Milestone 2: implement Workout Plans & Exercise list (PRD §5.3).
// Milestone 3: implement Workout Session & Set Recording (PRD §5.4).
@Composable
fun WorkoutScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = "Workout", style = MaterialTheme.typography.headlineMedium)
    }
}
