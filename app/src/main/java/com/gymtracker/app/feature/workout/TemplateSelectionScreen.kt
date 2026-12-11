package com.gymtracker.app.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.WorkoutTemplate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateSelectionScreen(
    state: TemplateSelectionUiState,
    onStartTemplate: (WorkoutTemplate) -> Unit,
    onStartBlank: () -> Unit,
    onResumeSession: (java.util.UUID) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Choose a workout") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp)
                .testTag("template-selection"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.activeSessions.isNotEmpty()) {
                item {
                    Text(
                        "Existing workouts are saved. Resume one, or choose a template to start another.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(state.activeSessions, key = { "active-${it.id}" }) { session ->
                    OutlinedButton(
                        onClick = { onResumeSession(session.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Resume ${session.name ?: "blank workout"}")
                    }
                }
            }
            item {
                Text("Templates", style = MaterialTheme.typography.titleMedium)
            }
            items(state.templates, key = { it.id.toString() }) { template ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(template.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            template.description ?: "${template.blocks.size} workout sections",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val warmups = template.blocks.count { it.type == com.gymtracker.app.domain.model.WorkoutBlockType.WARMUP }
                        val supersets = template.blocks.count { it.type == com.gymtracker.app.domain.model.WorkoutBlockType.SUPERSET }
                        val exercises = template.blocks.sumOf { it.exercises.size }
                        Text(
                            buildList {
                                if (warmups > 0) add("$warmups warm-up${if (warmups == 1) "" else "s"}")
                                add("$supersets superset${if (supersets == 1) "" else "s"}")
                                add("$exercises exercises")
                                add("Optional cardio")
                            }.joinToString("  ·  "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { onStartTemplate(template) },
                            enabled = !state.isStarting,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("start-template-${template.id}"),
                        ) {
                            Text(if (state.isStarting) "Starting workout…" else "Start this workout")
                        }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Start from scratch", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Build your own workout as you go.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = onStartBlank,
                            enabled = !state.isStarting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start-blank-workout"),
                        ) {
                            Text("Start blank workout")
                        }
                    }
                }
            }
            if (state.isStarting) {
                item {
                    CircularProgressIndicator()
                    Text("Saving workout…")
                }
            }
            state.errorMessage?.let { message ->
                item {
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
