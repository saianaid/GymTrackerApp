package com.gymtracker.app.feature.workout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSummaryScreen(structure: WorkoutSessionStructure?, onBack: () -> Unit) {
    val date = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a").withZone(ZoneId.systemDefault())
    Scaffold(topBar = {
        TopAppBar(title = { Text("Workout complete") }, navigationIcon = { TextButton(onClick = onBack) { Text("Close") } })
    }) { padding ->
        if (structure == null) {
            Text("Loading summary…", Modifier.padding(padding).padding(16.dp))
        } else {
            val completedCount = structure.blocks.sumOf { block -> block.exercises.sumOf { exercise -> exercise.results.count { it.isCompleted } } }
            val skippedCount = structure.blocks.sumOf { block -> block.exercises.sumOf { exercise -> exercise.results.count { it.isSkipped } } }
            val incompleteCount = structure.blocks.sumOf { block -> block.exercises.sumOf { exercise ->
                (exercise.firstRound..block.rounds).count { round -> exercise.results.none { it.roundNumber == round && (it.isCompleted || it.isSkipped) } }
            } }
            LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).testTag("workout-summary"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        "✓",
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(structure.session.name ?: "Blank workout", style = MaterialTheme.typography.headlineSmall)
                            Text(date.format(structure.session.completedAt ?: structure.session.startedAt), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val elapsedMinutes = ((structure.session.completedAt?.toEpochMilli() ?: structure.session.startedAt.toEpochMilli()) - structure.session.startedAt.toEpochMilli()).coerceAtLeast(0) / 60_000
                            Text("Workout duration · $elapsedMinutes min")
                            Text("$completedCount rounds completed · $skippedCount skipped · $incompleteCount incomplete")
                            if (structure.cardioEntries.isNotEmpty()) Text("Cardio · ${structure.cardioEntries.size} entries · ${structure.cardioEntries.sumOf { it.durationSeconds } / 60} min")
                            else Text("No cardio recorded")
                        }
                    }
                }
                structure.blocks.sortedBy { it.sortOrder }.forEach { block ->
                    item {
                        Text(if (block.type == WorkoutBlockType.WARMUP) "Warm-up" else "Strength section", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                    block.exercises.sortedBy { it.sortOrder }.forEach { exercise ->
                        item(key = "summary-${block.id}-${exercise.id}") {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(if (exercise.name == "Six plank variations") "Plank sequence" else exercise.name, style = MaterialTheme.typography.titleSmall)
                                    (exercise.firstRound..block.rounds).forEach { round ->
                                        val result = exercise.results.firstOrNull { it.roundNumber == round }
                                        val state = when {
                                            result?.isSkipped == true -> "Skipped"
                                            result?.isCompleted == true -> "Completed"
                                            else -> "Incomplete"
                                        }
                                        val values = buildList {
                                            result?.actualReps?.let { add("$it reps") }
                                            result?.actualDurationSeconds?.let { add("${it}s") }
                                            result?.actualWeightKg?.let { add("${it}kg") }
                                            if (result?.componentDurationsSeconds?.isNotEmpty() == true) {
                                                val durations = result.componentDurationsSeconds.toSortedMap().values
                                                if (exercise.name == "Six plank variations" && durations.size == 6 && durations.distinct().size == 1) add("${durations.first()}s shared across all six positions")
                                                else add(durations.mapIndexed { index, seconds -> "Position ${index + 1} ${seconds}s" }.joinToString(" · "))
                                            }
                                        }
                                        Text("Round $round · $state" + values.takeIf { it.isNotEmpty() }?.joinToString(" · ", prefix = " · ").orEmpty(), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
                if (structure.cardioEntries.isNotEmpty()) {
                    item { Text("Cardio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
                    items(structure.cardioEntries.sortedBy { it.sortOrder }, key = { it.id.toString() }) { entry ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Text("${entry.activityType.displayName} · ${entry.durationSeconds / 60} min", Modifier.fillMaxWidth().padding(12.dp))
                        }
                    }
                }
            }
        }
    }
}
