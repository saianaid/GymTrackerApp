package com.gymtracker.app.feature.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.PreviousPerformance
import com.gymtracker.app.domain.model.SetResult
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.model.WorkoutSessionBlock
import com.gymtracker.app.domain.model.WorkoutSessionExercise
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import com.gymtracker.app.ui.theme.GymTrackerColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.delay

private data class WorkoutPosition(val blockId: UUID, val round: Int, val exerciseId: UUID?)
private data class WorkoutStep(
    val block: WorkoutSessionBlock,
    val round: Int,
    val exercise: WorkoutSessionExercise,
)

private fun workoutSteps(structure: WorkoutSessionStructure): List<WorkoutStep> =
    structure.blocks.sortedBy { it.sortOrder }.flatMap { block ->
        (1..block.rounds).flatMap { round ->
            block.exercises
                .filter { it.firstRound <= round }
                .sortedBy { it.sortOrder }
                .map { exercise -> WorkoutStep(block, round, exercise) }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(
    structure: WorkoutSessionStructure?,
    onGoHome: () -> Unit,
    exercises: List<Exercise> = emptyList(),
    previousPerformance: Map<UUID, PreviousPerformance?> = emptyMap(),
    errorMessage: String? = null,
    pendingRoundConfirmation: UUID? = null,
    onSavePosition: (UUID, Int, UUID?) -> Unit = { _, _, _ -> },
    onRecordResult: (UUID, Int, SetResultInput) -> Unit = { _, _, _ -> },
    onSkipExercise: (UUID, Int) -> Unit = { _, _ -> },
    onChangeRounds: (UUID, Int) -> Unit = { _, _ -> },
    onConfirmRoundChange: (UUID, Int) -> Unit = { _, _ -> },
    onCancelRoundChange: () -> Unit = {},
    onAddExercise: (UUID, UUID, Int) -> Unit = { _, _, _ -> },
    onRemoveExercise: (UUID) -> Unit = {},
    onReorderExercises: (UUID, List<UUID>) -> Unit = { _, _ -> },
    onUpdateTarget: (UUID, ExerciseTarget) -> Unit = { _, _ -> },
) {
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showExerciseLibrary by remember { mutableStateOf(false) }
    BackHandler { showLeaveDialog = true }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Leave this workout open?") },
            text = { Text("It will stay in progress and can be resumed from Home.") },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveDialog = false
                    onGoHome()
                }) { Text("Go to Home") }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Keep working") }
            },
        )
    }

    val activeBlock = structure?.let { workout ->
        workout.blocks.firstOrNull { it.id == workout.session.currentBlockId }
    } ?: structure?.blocks?.firstOrNull()
    val position = remember(structure?.session?.id) {
        activeBlock?.let {
            WorkoutPosition(
                blockId = it.id,
                round = (structure?.session?.currentRoundNumber ?: 1).coerceIn(1, it.rounds),
                exerciseId = structure?.session?.currentExerciseId,
            )
        }
    }
    var localPosition by remember(structure?.session?.id) { mutableStateOf(position) }

    val currentBlock = structure?.blocks?.firstOrNull { it.id == localPosition?.blockId }
        ?: activeBlock
    val currentRound = localPosition?.round?.coerceIn(1, currentBlock?.rounds ?: 1) ?: 1
    val eligibleExercises = currentBlock?.exercises.orEmpty().filter { it.firstRound <= currentRound }
    val currentExercise = eligibleExercises.firstOrNull { it.id == localPosition?.exerciseId }
        ?: eligibleExercises.firstOrNull()
    val activePrevious = currentExercise?.let { previousPerformance[it.id] }
    val sectionNavigationState = rememberLazyListState()
    val progression = remember(structure) { structure?.let(::workoutSteps).orEmpty() }
    val currentStepIndex = progression.indexOfFirst {
        it.block.id == currentBlock?.id &&
            it.round == currentRound &&
            it.exercise.id == currentExercise?.id
    }
    val navigationIndex = when {
        currentStepIndex >= 0 -> currentStepIndex
        currentBlock == null || progression.isEmpty() -> -1
        else -> {
            val nextIndex = progression.indexOfFirst {
                it.block.sortOrder > currentBlock.sortOrder ||
                    (it.block.id == currentBlock.id && it.round >= currentRound)
            }
            if (nextIndex >= 0) nextIndex - 1 else progression.lastIndex
        }
    }

    LaunchedEffect(currentBlock?.id) {
        val selectedIndex = structure?.blocks?.indexOfFirst { it.id == currentBlock?.id } ?: -1
        if (selectedIndex >= 0) sectionNavigationState.animateScrollToItem(selectedIndex)
    }

    fun moveTo(block: WorkoutSessionBlock, round: Int, exercise: WorkoutSessionExercise?) {
        val next = WorkoutPosition(block.id, round.coerceIn(1, block.rounds), exercise?.id)
        localPosition = next
        onSavePosition(next.blockId, next.round, next.exerciseId)
    }

    fun moveTo(step: WorkoutStep) {
        moveTo(step.block, step.round, step.exercise)
    }

    if (pendingRoundConfirmation != null && structure != null) {
        val block = structure.blocks.firstOrNull { it.id == pendingRoundConfirmation }
        val newRoundCount = (block?.rounds ?: 1) - 1
        val resultsAtRisk = block?.exercises.orEmpty().flatMap { exercise ->
            exercise.results.filter { it.roundNumber > newRoundCount }
                .map { "${exercise.name} (round ${it.roundNumber})" }
        }
        AlertDialog(
            onDismissRequest = onCancelRoundChange,
            title = { Text("Delete recorded results?") },
            text = {
                val details = if (resultsAtRisk.isEmpty()) {
                    "No results will be removed."
                } else {
                    "Results to delete: ${resultsAtRisk.joinToString()}"
                }
                Text("Reducing rounds to $newRoundCount. $details This cannot be undone.")
            },
            confirmButton = {
                TextButton(onClick = {
                    if (block != null) onConfirmRoundChange(block.id, newRoundCount)
                }) { Text("Delete results") }
            },
            dismissButton = { TextButton(onClick = onCancelRoundChange) { Text("Cancel") } },
        )
    }

    if (showExerciseLibrary && currentBlock != null) {
        ExerciseLibraryDialog(
            exercises = exercises,
            existingIds = currentBlock.exercises.map { it.exerciseId }.toSet(),
            onDismiss = { showExerciseLibrary = false },
            onAdd = { exercise ->
                onAddExercise(currentBlock.id, exercise.id, currentRound)
                showExerciseLibrary = false
            },
        )
    }

    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(structure?.session?.startedAt) {
        while (true) {
            tick = System.currentTimeMillis()
            delay(1_000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workout") },
                navigationIcon = { TextButton(onClick = { showLeaveDialog = true }) { Text("Home") } },
            )
        },
        bottomBar = {
            val previousStep = progression.getOrNull(navigationIndex - 1)
            val nextStep = progression.getOrNull(if (navigationIndex < 0) 0 else navigationIndex + 1)
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    enabled = previousStep != null,
                    onClick = { previousStep?.let(::moveTo) },
                    modifier = Modifier.weight(1f).height(52.dp).testTag("workout-previous"),
                ) { Text("Previous") }
                Button(
                    enabled = nextStep != null,
                    onClick = { nextStep?.let(::moveTo) },
                    modifier = Modifier.weight(1f).height(52.dp).testTag("workout-next"),
                ) { Text("Next") }
            }
        },
    ) { contentPadding ->
        if (structure == null) {
            Text("Loading workout…", modifier = Modifier.padding(contentPadding).padding(16.dp))
        } else {
            val dateFormatter = remember {
                DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a").withZone(ZoneId.systemDefault())
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().imePadding().padding(contentPadding)
                    .padding(horizontal = 16.dp).testTag("active-workout"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(structure.session.name ?: "Blank workout", style = MaterialTheme.typography.headlineSmall)
                        Text("In progress", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        Text("Elapsed ${elapsedLabel(structure.session.startedAt, tick)}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Started ${dateFormatter.format(structure.session.startedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (structure.blocks.isEmpty()) {
                    item { Text("No workout sections") }
                } else {
                    item {
                        LazyRow(
                            state = sectionNavigationState,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(structure.blocks, key = { it.id }) { block ->
                                val label = if (block.type == WorkoutBlockType.WARMUP) {
                                    "Warm-up"
                                } else {
                                    "Strength ${structure.blocks.filter { it.type == WorkoutBlockType.SUPERSET }
                                        .indexOf(block) + 1}"
                                }
                                val onSelectBlock = {
                                    val round = if (block.id == currentBlock?.id) currentRound else 1
                                    moveTo(block, round, block.exercises.firstOrNull { it.firstRound <= round })
                                }
                                if (block.id == currentBlock?.id) {
                                    Button(
                                        onClick = onSelectBlock,
                                        modifier = Modifier.testTag("section-${block.id}"),
                                    ) { Text(label) }
                                } else {
                                    OutlinedButton(
                                        onClick = onSelectBlock,
                                        modifier = Modifier.testTag("section-${block.id}"),
                                    ) { Text(label) }
                                }
                            }
                        }
                    }

                    currentBlock?.let { block ->
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Text(
                                        if (block.type == WorkoutBlockType.WARMUP) "Warm-up" else "Strength · Superset",
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (block.type == WorkoutBlockType.SUPERSET) {
                                        TextButton(onClick = { showExerciseLibrary = true }) { Text("Add") }
                                    }
                                }
                                if (block.type == WorkoutBlockType.SUPERSET) {
                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        Text(
                                            if (currentExercise == null) {
                                                "Round $currentRound of ${block.rounds}"
                                            } else {
                                                "Rounds ${block.rounds}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (currentExercise == null) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.weight(1f))
                                        TextButton(
                                            enabled = block.rounds > 1,
                                            onClick = { onChangeRounds(block.id, block.rounds - 1) },
                                        ) { Text("−") }
                                        TextButton(onClick = { onChangeRounds(block.id, block.rounds + 1) }) { Text("+") }
                                    }
                                } else {
                                    Text("One round · complete exercises in order", style = MaterialTheme.typography.bodySmall)
                                }
                                if (errorMessage != null) {
                                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        if (currentExercise != null) {
                            item(key = "active-exercise-${currentExercise.id}-$currentRound") {
                                ExecutionCard(
                                    exercise = currentExercise,
                                    exerciseLibrary = exercises.firstOrNull { it.id == currentExercise.exerciseId },
                                    round = currentRound,
                                    roundCount = block.rounds,
                                    categoryName = currentExercise.categoryName,
                                    previous = activePrevious,
                                    onSelectRound = { round ->
                                        val exercise = block.exercises.firstOrNull {
                                            it.id == currentExercise.id && it.firstRound <= round
                                        } ?: block.exercises.firstOrNull { it.firstRound <= round }
                                        moveTo(block, round, exercise)
                                    },
                                    onRecord = { onRecordResult(currentExercise.id, currentRound, it) },
                                    onSkip = { onSkipExercise(currentExercise.id, currentRound) },
                                    onTargetChange = { onUpdateTarget(currentExercise.id, it) },
                                )
                            }
                        } else {
                            item { Text("Add an exercise to begin this section.") }
                        }
                        if (block.exercises.isEmpty()) {
                            item { Text("No exercises in this section yet.") }
                        } else {
                            val displayedExercises = eligibleExercises
                            items(displayedExercises, key = { "exercise-${it.id}" }) { exercise ->
                                val result = exercise.results.firstOrNull { it.roundNumber == currentRound }
                                val isCurrent = currentExercise?.id == exercise.id
                                ExerciseStatusCard(
                                    exercise = exercise,
                                    exerciseLibrary = exercises.firstOrNull { it.id == exercise.exerciseId },
                                    result = result,
                                    isCurrent = isCurrent,
                                    canReorder = block.type == WorkoutBlockType.SUPERSET,
                                    index = block.exercises.indexOf(exercise),
                                    total = block.exercises.size,
                                    onSelect = { moveTo(block, currentRound, exercise) },
                                    onMove = { direction ->
                                        val reordered = block.exercises.toMutableList()
                                        val from = reordered.indexOfFirst { it.id == exercise.id }
                                        val to = from + direction
                                        if (to in reordered.indices) {
                                            val item = reordered.removeAt(from)
                                            reordered.add(to, item)
                                            onReorderExercises(block.id, reordered.map { it.id })
                                        }
                                    },
                                    onRemove = { onRemoveExercise(exercise.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseStatusCard(
    exercise: WorkoutSessionExercise,
    exerciseLibrary: Exercise?,
    result: SetResult?,
    isCurrent: Boolean,
    canReorder: Boolean,
    index: Int,
    total: Int,
    onSelect: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val status = when {
        result?.isSkipped == true -> "Skipped"
        result?.isCompleted == true -> "Completed"
        isCurrent -> "Current"
        else -> "Pending"
    }
    val statusColor = when {
        result?.isSkipped == true -> GymTrackerColors.warning
        result?.isCompleted == true -> GymTrackerColors.success
        isCurrent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
        ),
        border = if (isCurrent) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(exercise.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${exercise.categoryName} · $status",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                    )
                    resultSummary(result, exerciseLibrary)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (canReorder) {
                    IconButton(enabled = index > 0, onClick = { onMove(-1) }) { Text("↑") }
                    IconButton(enabled = index < total - 1, onClick = { onMove(1) }) { Text("↓") }
                    TextButton(onClick = onRemove) { Text("Remove") }
                }
            }
        }
    }
}

@Composable
private fun ExecutionCard(
    exercise: WorkoutSessionExercise,
    exerciseLibrary: Exercise?,
    round: Int,
    roundCount: Int,
    categoryName: String,
    previous: PreviousPerformance?,
    onSelectRound: (Int) -> Unit,
    onRecord: (SetResultInput) -> Unit,
    onSkip: () -> Unit,
    onTargetChange: (ExerciseTarget) -> Unit,
) {
    val result = exercise.results.firstOrNull { it.roundNumber == round }
    var reps by remember(exercise.id, round) { mutableStateOf(result?.actualReps?.toString().orEmpty()) }
    var duration by remember(exercise.id, round) { mutableStateOf(result?.actualDurationSeconds?.toString().orEmpty()) }
    var weight by remember(exercise.id, round) { mutableStateOf(result?.actualWeightKg?.toString().orEmpty()) }
    val componentRows = exerciseLibrary?.components.orEmpty()
        .filter { it.tracksDuration }
    var componentValues by remember(exercise.id, round, componentRows) {
        mutableStateOf(componentRows.associate { it.position to (result?.componentDurationsSeconds?.get(it.position)?.toString() ?: "") })
    }
    val isSharedDurationSequence = exercise.name == "Plank sequence" ||
        exercise.name == "Six plank variations" ||
        exerciseLibrary?.name == "Plank sequence"
    val sharedDuration = if (componentRows.isNotEmpty()) {
        val durations = componentRows.mapNotNull { componentValues[it.position]?.takeIf(String::isNotEmpty) }.distinct()
        if (durations.size == 1 && componentValues.values.count(String::isNotEmpty) == componentRows.size) {
            durations.single()
        } else {
            ""
        }
    } else {
        ""
    }
    var targetsExpanded by remember(exercise.id) { mutableStateOf(false) }
    val currentTarget = exercise.target

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    "ROUND",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "$round of $roundCount",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (1..roundCount).forEach { roundNumber ->
                    Card(
                        modifier = Modifier.clickable { onSelectRound(roundNumber) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (roundNumber == round) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ),
                        border = if (roundNumber == round) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                    ) {
                        Text(
                            "$roundNumber",
                            color = if (roundNumber == round) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            Text(exercise.name, style = MaterialTheme.typography.titleLarge)
            Text(categoryName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            val targets = buildList {
                currentTarget.reps?.let { add("$it reps") }
                currentTarget.durationSeconds?.let { add("${it}s") }
                currentTarget.weightKg?.let { add("${it}kg") }
            }
            Text(
                text = if (targets.isEmpty()) "Target: not set" else "Target: ${targets.joinToString(" · ")}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (exercise.tracksReps) {
                NumericField(
                    value = reps,
                    label = "Actual repetitions",
                    testTag = "actual-reps",
                    onValueChange = { value ->
                        reps = value
                        onRecord(resultInput(exercise, result, reps, duration, weight, componentValues))
                    },
                )
            }
            if (exercise.tracksDuration && componentRows.isEmpty() && !isSharedDurationSequence) {
                NumericField(
                    value = duration,
                    label = "Actual duration (seconds)",
                    testTag = "actual-duration",
                    onValueChange = { value ->
                        duration = value
                        onRecord(resultInput(exercise, result, reps, duration, weight, componentValues))
                    },
                )
            }
            if (isSharedDurationSequence) {
                if (componentRows.isEmpty()) {
                    Text("Loading sequence positions…", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        "Sequence: ${componentRows.joinToString(" · ") { it.name }}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    NumericField(
                        value = sharedDuration,
                        label = "Shared duration (seconds)",
                        testTag = "plank-shared-duration",
                        onValueChange = { value ->
                            val updatedValues = componentRows.associate { it.position to value }
                            componentValues = updatedValues
                            onRecord(resultInput(exercise, result, reps, duration, weight, updatedValues))
                        },
                    )
                    if (componentValues.values.filter(String::isNotEmpty).distinct().size > 1) {
                        Text(
                            "This previous result used different times per position. Enter one value to apply it to all positions.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            } else if (componentRows.isNotEmpty()) {
                Text("Individual holds", style = MaterialTheme.typography.titleSmall)
                componentRows.forEach { component ->
                    NumericField(
                        value = componentValues[component.position].orEmpty(),
                        label = "${component.name} (seconds)",
                        testTag = "hold-${component.position}",
                        onValueChange = { value ->
                            val updatedValues = componentValues + (component.position to value)
                            componentValues = updatedValues
                            onRecord(resultInput(exercise, result, reps, duration, weight, updatedValues))
                        },
                    )
                }
            }
            if (exercise.tracksWeight) {
                NumericField(
                    value = weight,
                    label = "External weight (kg)",
                    decimal = true,
                    testTag = "actual-weight",
                    onValueChange = { value ->
                        weight = value
                        onRecord(resultInput(exercise, result, reps, duration, weight, componentValues))
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onRecord(resultInput(exercise, result, reps, duration, weight, componentValues).copy(isCompleted = true))
                    },
                    modifier = Modifier.weight(1f).height(56.dp),
                ) { Text(if (result?.isCompleted == true) "Update complete" else "Mark complete") }
                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.height(56.dp),
                ) { Text(if (result?.isSkipped == true) "Skipped" else "Skip") }
            }
            TextButton(onClick = { targetsExpanded = !targetsExpanded }) {
                Text(if (targetsExpanded) "Hide target editing" else "Edit targets")
            }
            if (targetsExpanded) {
                TargetEditor(exercise, onTargetChange)
            }
            PreviousPerformanceCard(previous, exerciseLibrary)
        }
    }
}

@Composable
private fun NumericField(
    value: String,
    label: String,
    testTag: String,
    decimal: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { newValue -> if (newValue.isEmpty() || newValue.matches(Regex(if (decimal) "^\\d*\\.?\\d*$" else "^\\d*$"))) onValueChange(newValue) },
        label = { Text(label) },
        singleLine = true,
        textStyle = TextStyle(
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().height(64.dp).testTag(testTag),
    )
}

@Composable
private fun TargetEditor(exercise: WorkoutSessionExercise, onTargetChange: (ExerciseTarget) -> Unit) {
    var reps by remember(exercise.id) { mutableStateOf(exercise.target.reps?.toString().orEmpty()) }
    var duration by remember(exercise.id) { mutableStateOf(exercise.target.durationSeconds?.toString().orEmpty()) }
    var weight by remember(exercise.id) { mutableStateOf(exercise.target.weightKg?.toString().orEmpty()) }
    var target by remember(exercise.id) { mutableStateOf(exercise.target) }
    if (exercise.tracksReps) {
        NumericField(reps, "Target repetitions", "target-reps") { value ->
            reps = value
            target = target.copy(reps = value.toIntOrNull())
            onTargetChange(target)
        }
    }
    if (exercise.tracksDuration) {
        NumericField(duration, "Target duration (seconds)", "target-duration") { value ->
            duration = value
            target = target.copy(durationSeconds = value.toIntOrNull())
            onTargetChange(target)
        }
    }
    if (exercise.tracksWeight) {
        NumericField(weight, "Target weight (kg)", "target-weight", decimal = true) { value ->
            weight = value
            target = target.copy(weightKg = value.toDoubleOrNull())
            onTargetChange(target)
        }
    }
}

@Composable
private fun PreviousPerformanceCard(previous: PreviousPerformance?, exercise: Exercise?) {
    val formatter = remember {
        DateTimeFormatter.ofPattern("MMM d, yyyy").withZone(ZoneId.systemDefault())
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Previous performance", style = MaterialTheme.typography.titleSmall)
            if (previous == null || previous.results.isEmpty()) {
                Text(
                    "No previous completed results",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    formatter.format(previous.sessionStartedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                previous.results.forEach { result ->
                    val parts = buildList {
                        result.actualReps?.let { add("$it reps") }
                        result.actualWeightKg?.let { add("$it kg") }
                        result.actualDurationSeconds?.let { add("${it}s") }
                    }
                    Text(
                        text = "Round ${result.roundNumber}: " + buildList {
                            addAll(parts)
                            componentDurationSummary(result, exercise)?.let { add(it) }
                            if (isEmpty()) add("No values")
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExerciseLibraryDialog(
    exercises: List<Exercise>,
    existingIds: Set<UUID>,
    onDismiss: () -> Unit,
    onAdd: (Exercise) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add exercise") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Search") }, singleLine = true)
                LazyColumn(Modifier.height(360.dp)) {
                    items(exercises.filter {
                        it.id !in existingIds && it.name.contains(query, ignoreCase = true)
                    }, key = { it.id.toString() }) { exercise ->
                        TextButton(onClick = { onAdd(exercise) }, modifier = Modifier.fillMaxWidth()) {
                            Text(exercise.name)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private fun resultInput(
    exercise: WorkoutSessionExercise,
    existing: SetResult?,
    reps: String,
    duration: String,
    weight: String,
    components: Map<Int, String>,
) = SetResultInput(
    actualReps = if (exercise.tracksReps) reps.toIntOrNull() else null,
    actualDurationSeconds = if (exercise.tracksDuration && components.isEmpty()) duration.toIntOrNull() else null,
    actualWeightKg = if (exercise.tracksWeight) weight.toDoubleOrNull() else null,
    componentDurationsSeconds = components.mapNotNull { (position, value) ->
        value.toIntOrNull()?.let { position to it }
    }.toMap(),
    isCompleted = existing?.isCompleted == true,
    isSkipped = false,
)

private fun resultSummary(result: SetResult?, exercise: Exercise?): String? {
    result ?: return null
    return buildList {
        result.actualReps?.let { add("$it reps") }
        result.actualDurationSeconds?.let { add("${it}s") }
        result.actualWeightKg?.let { add("${it}kg") }
        componentDurationSummary(result, exercise)?.let { add(it) }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun componentDurationSummary(result: SetResult, exercise: Exercise?): String? {
    val durations = result.componentDurationsSeconds
    if (durations.isEmpty()) return null
    val sharedDuration = durations.values.distinct().singleOrNull()
    if (
        exercise?.name == "Plank sequence" &&
        exercise.components.isNotEmpty() &&
        durations.size == exercise.components.size &&
        sharedDuration != null
    ) {
        return "${sharedDuration}s each · all ${durations.size} positions"
    }

    val componentNames = exercise?.components.orEmpty().associate { it.position to it.name }
    return durations.toSortedMap().entries.joinToString(" · ") { (position, seconds) ->
        "${componentNames[position] ?: "Hold ${position + 1}"} ${seconds}s"
    }
}

private fun elapsedLabel(startedAt: Instant, nowMillis: Long): String {
    val elapsedSeconds = ((nowMillis - startedAt.toEpochMilli()) / 1_000).coerceAtLeast(0)
    val hours = elapsedSeconds / 3_600
    val minutes = (elapsedSeconds % 3_600) / 60
    val seconds = elapsedSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}
