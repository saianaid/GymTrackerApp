package com.gymtracker.app.feature.workout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import com.gymtracker.app.domain.model.SetResult
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.CardioEntry
import com.gymtracker.app.domain.model.CardioActivityType
import java.util.UUID
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSummaryScreen(
    structure: WorkoutSessionStructure?, onBack: () -> Unit,
    onRepeat: () -> Unit = {}, onDelete: () -> Unit = {},
    onUpdateResult: (UUID, Int, SetResultInput) -> Unit = { _, _, _ -> },
    onUpdateCardio: (UUID, CardioActivityType, Int) -> Unit = { _, _, _ -> },
) {
    var editing by remember { mutableStateOf<Pair<com.gymtracker.app.domain.model.WorkoutSessionExercise, Pair<Int, SetResult?>>?>(null) }
    var editingCardio by remember { mutableStateOf<CardioEntry?>(null) }
    var deleteConfirm by remember { mutableStateOf(false) }
    editing?.let { (exercise, data) ->
        val round = data.first; val result = data.second
        var reps by remember(exercise.id, round, result?.id) { mutableStateOf(result?.actualReps?.toString().orEmpty()) }
        var weight by remember(exercise.id, round, result?.id) { mutableStateOf(result?.actualWeightKg?.toString().orEmpty()) }
        var duration by remember(exercise.id, round, result?.id) { mutableStateOf(result?.actualDurationSeconds?.toString().orEmpty()) }
        var components by remember(exercise.id, round, result?.id) { mutableStateOf(result?.componentDurationsSeconds?.toSortedMap()?.entries?.joinToString(",") { "${it.key}:${it.value}" }.orEmpty()) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Edit round $round") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (exercise.tracksReps) OutlinedTextField(reps, { reps = it }, label = { Text("Repetitions") })
                if (exercise.tracksWeight) OutlinedTextField(weight, { weight = it }, label = { Text("External weight (kg)") })
                if (exercise.tracksDuration) OutlinedTextField(duration, { duration = it }, label = { Text("Hold duration (seconds)") })
                if (exercise.name == "Six plank variations" || exercise.results.firstOrNull { it.componentDurationsSeconds.isNotEmpty() } != null) OutlinedTextField(components, { components = it }, label = { Text("Position holds, e.g. 1:30,2:30") })
            }
        }, confirmButton = { TextButton(onClick = {
            val componentMap = components.split(',').mapNotNull { item -> item.trim().split(':', limit = 2).takeIf { it.size == 2 }?.let { it[0].toIntOrNull()?.let { key -> it[1].toIntOrNull()?.let { value -> key to value } } } }.toMap()
            onUpdateResult(exercise.id, round, SetResultInput(reps.toIntOrNull(), duration.toIntOrNull(), weight.toDoubleOrNull(), componentMap, result?.isCompleted ?: false, result?.completedAt, result?.isSkipped ?: false))
            editing = null
        }) { Text("Save") } }, dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } })
    }
    editingCardio?.let { entry ->
        var seconds by remember(entry.id) { mutableStateOf(entry.durationSeconds.toString()) }
        var type by remember(entry.id) { mutableStateOf(entry.activityType) }
        AlertDialog(onDismissRequest = { editingCardio = null }, title = { Text("Edit cardio entry") }, text = {
            Column {
                Text("Activity: ${type.displayName}")
                Row { TextButton(onClick = { type = CardioActivityType.ELLIPTICAL }) { Text("Elliptical") }; TextButton(onClick = { type = CardioActivityType.SPINNING }) { Text("Spinning") } }
                OutlinedTextField(seconds, { seconds = it }, label = { Text("Duration (seconds)") })
            }
        }, confirmButton = { TextButton(onClick = { seconds.toIntOrNull()?.let { onUpdateCardio(entry.id, type, it) }; editingCardio = null }) { Text("Save") } }, dismissButton = { TextButton(onClick = { editingCardio = null }) { Text("Cancel") } })
    }
    if (deleteConfirm) AlertDialog(onDismissRequest = { deleteConfirm = false }, title = { Text("Delete workout permanently?") }, text = { Text("This completed workout and all its results will be permanently deleted. This cannot be undone.") }, confirmButton = { TextButton(onClick = { onDelete(); deleteConfirm = false }) { Text("Delete permanently") } }, dismissButton = { TextButton(onClick = { deleteConfirm = false }) { Text("Cancel") } })
    val date = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a").withZone(ZoneId.systemDefault())
    Scaffold(topBar = {
        TopAppBar(title = { Text("Workout details") }, navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }, actions = {
            TextButton(onClick = onRepeat) { Text("Repeat") }
            TextButton(onClick = { deleteConfirm = true }) { Text("Delete") }
        })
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
                        Text(if (block.type == WorkoutBlockType.WARMUP) "Warm-up" else "Superset", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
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
                                        TextButton(onClick = { editing = exercise to (round to result) }) { Text("Edit result") }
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
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text("${entry.activityType.displayName} · ${entry.durationSeconds / 60} min")
                                TextButton(onClick = { editingCardio = entry }) { Text("Edit cardio") }
                            }
                        }
                    }
                }
            }
        }
    }
}
