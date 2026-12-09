package com.gymtracker.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.WorkoutSession

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onStartWorkout: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenExerciseLibrary: () -> Unit,
    onResumeSession: (WorkoutSession) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { TopAppBar(title = { Text("Gym Tracker") }) },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 20.dp)
                .testTag("home-screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Button(
                    onClick = onStartWorkout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .padding(vertical = 4.dp)
                        .height(56.dp)
                        .testTag("start-workout"),
                ) {
                    Text("Start workout", modifier = Modifier.padding(vertical = 4.dp))
                }
            }
            if (state.activeSessions.isNotEmpty()) {
                item {
                    Text("Workouts in progress", style = MaterialTheme.typography.titleMedium)
                }
                items(state.activeSessions, key = { it.id.toString() }) { session ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(session.name ?: "Blank workout", style = MaterialTheme.typography.titleSmall)
                            Text("In progress", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = { onResumeSession(session) },
                                modifier = Modifier.testTag("resume-${session.id}"),
                            ) {
                                Text("Resume workout")
                            }
                        }
                    }
                }
            }
            item {
                FilledTonalButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Workout History", modifier = Modifier.padding(vertical = 2.dp))
                }
            }
            item {
                OutlinedButton(onClick = onOpenExerciseLibrary, modifier = Modifier.fillMaxWidth()) {
                    Text("Exercise Library")
                }
            }
        }
    }
}
