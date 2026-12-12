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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gymtracker.app.BuildConfig
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.WorkoutSession

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onStartWorkout: () -> Unit,
    onOpenExerciseLibrary: () -> Unit,
    onResumeSession: (WorkoutSession) -> Unit,
    onSaveForLater: (WorkoutSession) -> Unit = {},
    onDiscard: (WorkoutSession) -> Unit = {},
    onGenerateSyntheticData: () -> Unit = {},
    onRemoveSyntheticData: () -> Unit = {},
) {
    var discardSession by remember { mutableStateOf<WorkoutSession?>(null) }
    discardSession?.let { session ->
        AlertDialog(
            onDismissRequest = { discardSession = null },
            title = { Text("Discard unfinished workout?") },
            text = { Text("${session.name ?: "Blank workout"} and its recorded results will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = { onDiscard(session); discardSession = null }) { Text("Discard workout") }
            },
            dismissButton = { TextButton(onClick = { discardSession = null }) { Text("Cancel") } },
        )
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { TopAppBar(title = { Text("Track workout") }) },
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
                    Text("Unfinished workouts", style = MaterialTheme.typography.titleMedium)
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
                            val saved = session.status == com.gymtracker.app.domain.model.SessionStatus.SAVED_INCOMPLETE
                            Text(if (saved) "Saved for later" else "Active workout", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = { onResumeSession(session) },
                                modifier = Modifier.testTag("resume-${session.id}"),
                            ) { Text("Resume workout") }
                            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                androidx.compose.material3.TextButton(
                                    onClick = { onSaveForLater(session) },
                                    enabled = !saved,
                                ) { Text("Save for later") }
                                androidx.compose.material3.TextButton(onClick = { discardSession = session }) { Text("Discard") }
                            }
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = onOpenExerciseLibrary, modifier = Modifier.fillMaxWidth()) {
                    Text("Exercise Library")
                }
            }
            if (BuildConfig.DEBUG) {
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Testing data", style = MaterialTheme.typography.titleMedium)
                            Text("Create about six months of marked synthetic history in this app database.", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = onGenerateSyntheticData, modifier = Modifier.fillMaxWidth().testTag("generate-synthetic-data")) {
                                Text("Reset and generate synthetic history")
                            }
                            TextButton(onClick = onRemoveSyntheticData, modifier = Modifier.fillMaxWidth().testTag("remove-synthetic-data")) {
                                Text("Remove synthetic history")
                            }
                        }
                    }
                }
            }
        }
    }
}
