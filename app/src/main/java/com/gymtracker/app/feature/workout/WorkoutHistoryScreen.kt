package com.gymtracker.app.feature.workout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkoutHistoryScreen(
    sessions: List<WorkoutSession>,
    structures: Map<UUID, WorkoutSessionStructure>,
    onResume: (WorkoutSession) -> Unit,
    onBack: () -> Unit,
    onSaveForLater: (WorkoutSession) -> Unit = {},
    onDiscard: (WorkoutSession) -> Unit = {},
    onDelete: (Set<UUID>) -> Unit = {},
    onClear: () -> Unit = {},
    onExport: (Set<UUID>) -> Unit = {},
    onImport: () -> Unit = {},
    importPreview: WorkoutHistoryCsv.Preview? = null,
    onConfirmImport: () -> Unit = {},
    onCancelImport: () -> Unit = {},
) {
    var pendingDelete by remember { mutableStateOf<Set<UUID>>(emptySet()) }
    var pendingDiscard by remember { mutableStateOf<WorkoutSession?>(null) }
    var clearConfirm by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<UUID>()) }
    var typeFilter by remember { mutableStateOf<String?>(null) }
    var typeMenu by remember { mutableStateOf(false) }
    var fromMillis by remember { mutableLongStateOf(0L) }
    var toMillis by remember { mutableLongStateOf(Long.MAX_VALUE) }
    var dateDialog by remember { mutableStateOf(false) }
    importPreview?.let { preview ->
        val existingIds = sessions.map { it.id }.toSet()
        val duplicates = preview.workouts.count { it.id in existingIds }
        AlertDialog(
            onDismissRequest = onCancelImport,
            title = { Text("Import workout history?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${preview.workouts.size} workouts · ${preview.exerciseRecords} exercise records · ${preview.cardioEntries} cardio entries · $duplicates duplicates will be skipped")
                preview.workouts.forEach { workout -> Text("${workout.name} · ${dateFormatterImport.format(workout.date)}") }
            } },
            confirmButton = { TextButton(onClick = onConfirmImport) { Text("Import") } },
            dismissButton = { TextButton(onClick = onCancelImport) { Text("Cancel") } },
        )
    }
    if (pendingDelete.isNotEmpty()) AlertDialog(
        onDismissRequest = { pendingDelete = emptySet() },
        title = { Text(if (pendingDelete.size == 1) "Delete workout permanently?" else "Delete workouts permanently?") },
        text = { Text("This permanently deletes ${pendingDelete.size} completed workout${if (pendingDelete.size == 1) "" else "s"} and its recorded results. This cannot be undone.") },
        confirmButton = { TextButton(onClick = { onDelete(pendingDelete); selected -= pendingDelete; pendingDelete = emptySet() }) { Text("Delete permanently") } },
        dismissButton = { TextButton(onClick = { pendingDelete = emptySet() }) { Text("Cancel") } },
    )
    pendingDiscard?.let { session -> AlertDialog(
        onDismissRequest = { pendingDiscard = null }, title = { Text("Discard unfinished workout?") },
        text = { Text("${session.name ?: "Blank workout"} and its recorded results will be permanently deleted.") },
        confirmButton = { TextButton(onClick = { onDiscard(session); pendingDiscard = null }) { Text("Discard workout") } },
        dismissButton = { TextButton(onClick = { pendingDiscard = null }) { Text("Cancel") } },
    ) }
    if (clearConfirm) AlertDialog(
        onDismissRequest = { clearConfirm = false },
        title = { Text("Clear completed history?") },
        text = { Text("All completed workouts and their results will be permanently deleted. Active workouts and templates will remain. This cannot be undone.") },
        confirmButton = { TextButton(onClick = { onClear(); selected = emptySet(); clearConfirm = false }) { Text("Clear permanently") } },
        dismissButton = { TextButton(onClick = { clearConfirm = false }) { Text("Cancel") } },
    )
    if (dateDialog) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = fromMillis.takeIf { it > 0L },
            initialSelectedEndDateMillis = toMillis.takeIf { it < Long.MAX_VALUE },
        )
        DatePickerDialog(onDismissRequest = { dateDialog = false }, confirmButton = {
            TextButton(onClick = {
                fromMillis = pickerState.selectedStartDateMillis ?: 0L
                toMillis = pickerState.selectedEndDateMillis?.plus(86_399_999L) ?: Long.MAX_VALUE
                dateDialog = false
            }) { Text("Apply") }
        }, dismissButton = { TextButton(onClick = { dateDialog = false }) { Text("Cancel") } }) {
            DateRangePicker(state = pickerState, title = { Text("Filter date range", Modifier.padding(16.dp)) })
        }
    }
    val completed = sessions.filter { it.status == SessionStatus.COMPLETED }
    val types = completed.map { it.name ?: "Blank workout" }.distinct().sorted()
    val filtered = completed.filter { (it.completedAt ?: it.startedAt).toEpochMilli() in fromMillis until toMillis && (typeFilter == null || (it.name ?: "Blank workout") == typeFilter) }
    val unfinished = sessions.filter { it.status == SessionStatus.IN_PROGRESS || it.status == SessionStatus.SAVED_INCOMPLETE }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a").withZone(ZoneId.systemDefault()) }
    Scaffold(topBar = { TopAppBar(title = { Text("Workout History") }, navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (completed.isEmpty()) item {
                Column(Modifier.padding(vertical = 24.dp)) {
                    if (unfinished.isEmpty()) Text("No completed workouts yet. Finish a workout to build your history.")
                    TextButton(onClick = onImport, modifier = Modifier.testTag("history-import")) { Text("Import CSV") }
                }
            }
            if (completed.isNotEmpty()) {
                item { Text("COMPLETED WORKOUTS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                            TextButton(onClick = { dateDialog = true }, modifier = Modifier.testTag("history-date-filter")) { Text("Date range", maxLines = 1, softWrap = false) }
                        Box {
                            TextButton(onClick = { typeMenu = true }, modifier = Modifier.testTag("history-workout-filter")) { Text(typeFilter ?: "All workouts", maxLines = 1, softWrap = false) }
                            DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                                DropdownMenuItem(text = { Text("All workouts") }, onClick = { typeFilter = null; typeMenu = false }, modifier = Modifier.testTag("workout-filter-option-all"))
                                types.forEach { type -> DropdownMenuItem(text = { Text(type) }, onClick = { typeFilter = type; typeMenu = false }, modifier = Modifier.testTag("workout-filter-option-$type")) }
                            }
                        }
                        TextButton(onClick = { fromMillis = 0L; toMillis = Long.MAX_VALUE; typeFilter = null; selected = emptySet() }) { Text("Clear filters", maxLines = 1, softWrap = false) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            TextButton(onClick = { selected = filtered.map { it.id }.toSet() }, modifier = Modifier.testTag("history-select-all")) { Text("Select all", maxLines = 1, softWrap = false) }
                            TextButton(enabled = selected.isNotEmpty() || filtered.isNotEmpty(), onClick = { onExport(selected.ifEmpty { filtered.map { it.id }.toSet() }) }, modifier = Modifier.testTag("history-export")) { Text("Export CSV", maxLines = 1, softWrap = false) }
                            TextButton(onClick = onImport, modifier = Modifier.testTag("history-import")) { Text("Import CSV", maxLines = 1, softWrap = false) }
                            TextButton(enabled = selected.isNotEmpty(), onClick = { pendingDelete = selected }, modifier = Modifier.testTag("history-delete-selected")) { Text("Delete selected", maxLines = 1, softWrap = false) }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        TextButton(
                            onClick = { clearConfirm = true },
                            modifier = Modifier.fillMaxWidth().testTag("history-clear"),
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text("Clear history", maxLines = 1, softWrap = false) }
                    }
                }
                if (filtered.isEmpty()) item { Text("No workouts match these filters.", Modifier.padding(vertical = 16.dp)) }
                items(filtered, key = { it.id.toString() }) { session ->
                    val structure = structures[session.id]
                    val duration = ((session.completedAt?.toEpochMilli() ?: session.startedAt.toEpochMilli()) - session.startedAt.toEpochMilli()).coerceAtLeast(0) / 60_000
                    val exercises = structure?.blocks?.sumOf { it.exercises.size } ?: 0
                    val sets = structure?.blocks?.sumOf { block -> block.exercises.sumOf { ex -> ex.results.count { it.isCompleted } } } ?: 0
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row {
                                Checkbox(checked = session.id in selected, onCheckedChange = { checked -> selected = if (checked) selected + session.id else selected - session.id })
                                Column(Modifier.weight(1f).padding(top = 8.dp)) {
                                    Text(session.name ?: "Blank workout", style = MaterialTheme.typography.titleMedium)
                                    Text(dateFormatter.format(session.completedAt ?: session.startedAt), style = MaterialTheme.typography.bodySmall)
                                    Text("$duration min · $exercises exercises · $sets completed sets", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Button(onClick = { onResume(session) }) { Text("View details", maxLines = 1, softWrap = false) }
                                TextButton(onClick = { pendingDelete = setOf(session.id) }) { Text("Delete", maxLines = 1, softWrap = false) }
                                TextButton(onClick = { onExport(setOf(session.id)) }) { Text("Export", maxLines = 1, softWrap = false) }
                            }
                        }
                    }
                }
            }
            if (unfinished.isNotEmpty()) {
                item { Text("UNFINISHED", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary) }
                items(unfinished, key = { "unfinished-${it.id}" }) { session ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(session.name ?: "Blank workout", style = MaterialTheme.typography.titleMedium)
                            Text(dateFormatter.format(session.startedAt), style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onResume(session) }) { Text("Resume workout") }
                                TextButton(onClick = { onSaveForLater(session) }, enabled = session.status != SessionStatus.SAVED_INCOMPLETE) { Text("Save for later") }
                                TextButton(onClick = { pendingDiscard = session }) { Text("Discard") }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val dateFormatterImport = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a").withZone(ZoneId.systemDefault())
