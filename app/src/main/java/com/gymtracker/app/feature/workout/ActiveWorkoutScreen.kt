package com.gymtracker.app.feature.workout

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.CardioActivityType
import com.gymtracker.app.domain.model.CardioEntry
import com.gymtracker.app.domain.model.PreviousPerformance
import com.gymtracker.app.domain.model.SetResult
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.ExecutionVariant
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
import kotlinx.coroutines.launch

private data class WorkoutPosition(val blockId: UUID, val round: Int, val exerciseId: UUID?)
internal fun workoutHorizontalInset(maxWidth: Dp): Dp = if (maxWidth >= 600.dp) 24.dp else 12.dp

private data class WorkoutStep(
    val block: WorkoutSessionBlock?,
    val round: Int,
    val exercise: WorkoutSessionExercise?,
    val cardio: Boolean = false,
)

private fun workoutSteps(structure: WorkoutSessionStructure): List<WorkoutStep> =
    structure.blocks.sortedBy { it.sortOrder }.flatMap { block ->
        (1..block.rounds).flatMap { round ->
            val eligibleExercises = block.exercises
                .filter { it.firstRound <= round }
                .sortedBy { it.sortOrder }
            eligibleExercises.map { exercise -> WorkoutStep(block, round, exercise) }
        }
    } + WorkoutStep(block = null, round = 1, exercise = null, cardio = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(
    structure: WorkoutSessionStructure?,
    onGoHome: () -> Unit,
    exercises: List<Exercise> = emptyList(),
    previousPerformance: Map<UUID, PreviousPerformance?> = emptyMap(),
    errorMessage: String? = null,
    pendingRoundConfirmation: UUID? = null,
    onSavePosition: (UUID?, Int, UUID?) -> Unit = { _, _, _ -> },
    onRecordResult: (UUID, Int, SetResultInput) -> Unit = { _, _, _ -> },
    onSkipExercise: (UUID, Int) -> Unit = { _, _ -> },
    onMarkComplete: (UUID, Int, SetResultInput, UUID?, Int, UUID?, () -> Unit) -> Unit = { _, _, _, _, _, _, _ -> },
    onSkipAndAdvance: (UUID, Int, UUID?, Int, UUID?, () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onChangeRounds: (UUID, Int) -> Unit = { _, _ -> },
    onConfirmRoundChange: (UUID, Int) -> Unit = { _, _ -> },
    onCancelRoundChange: () -> Unit = {},
    onAddExercise: (UUID, UUID, Int) -> Unit = { _, _, _ -> },
    onRemoveExercise: (UUID) -> Unit = {},
    onReorderExercises: (UUID, List<UUID>) -> Unit = { _, _ -> },
    onSaveForLater: () -> Unit = {},
    onDiscardWorkout: () -> Unit = {},
    onAddCardio: (CardioActivityType, Int) -> Unit = { _, _ -> },
    onEditCardio: (UUID, CardioActivityType, Int) -> Unit = { _, _, _ -> },
    onDeleteCardio: (UUID) -> Unit = {},
    onFinishWorkout: () -> Unit = {},
) {
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    var showExerciseLibrary by remember { mutableStateOf(false) }
    var showExerciseOverview by remember(structure?.session?.id) { mutableStateOf(false) }
    var cardioSelected by remember(structure?.session?.id) {
        mutableStateOf(structure?.let { it.session.currentBlockId == null && it.blocks.isNotEmpty() } ?: false)
    }
    var showFinishConfirmation by remember { mutableStateOf(false) }
    BackHandler { showLeaveDialog = true }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Leave this workout?") },
            text = { Text("Save your progress for later, or discard this unfinished workout.") },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveDialog = false
                    onSaveForLater()
                }) { Text("Save for later") }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = { showLeaveDialog = false; showDiscardConfirmation = true }) { Text("Discard") }
                    TextButton(onClick = { showLeaveDialog = false }) { Text("Keep working") }
                }
            },
        )
    }
    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text("Discard unfinished workout?") },
            text = { Text("This permanently deletes the workout and its recorded results.") },
            confirmButton = {
                TextButton(onClick = { showDiscardConfirmation = false; onDiscardWorkout() }) { Text("Discard workout") }
            },
            dismissButton = { TextButton(onClick = { showDiscardConfirmation = false }) { Text("Cancel") } },
        )
    }
    if (showFinishConfirmation && structure != null) {
        val completed = structure.blocks.sumOf { block ->
            block.exercises.sumOf { exercise -> exercise.results.count { it.isCompleted } }
        }
        val unfinished = structure.blocks.sumOf { block ->
            block.exercises.sumOf { exercise ->
                (exercise.firstRound..block.rounds).count { round ->
                    exercise.results.none { it.roundNumber == round && (it.isCompleted || it.isSkipped) }
                }
            }
        }
        val skipped = structure.blocks.sumOf { block -> block.exercises.sumOf { exercise ->
            exercise.results.count { it.isSkipped }
        } }
        val unfinishedSummary = when (unfinished) {
            0 -> ""
            1 -> "1 exercise round is incomplete. "
            else -> "$unfinished exercise rounds are incomplete. "
        }
        AlertDialog(
            onDismissRequest = { showFinishConfirmation = false },
            title = { Text("Workout ready to finish") },
            text = { Text(buildString {
                append("$completed exercise rounds completed. ")
                append(unfinishedSummary)
                if (skipped > 0) append("$skipped ${if (skipped == 1) "round was" else "rounds were"} skipped. ")
                if (structure.cardioEntries.isNotEmpty()) {
                    append("${structure.cardioEntries.size} cardio ${if (structure.cardioEntries.size == 1) "entry" else "entries"} recorded. ")
                }
                append("Finish and save this workout, or return to review your results.")
            }) },
            confirmButton = { TextButton(onClick = { showFinishConfirmation = false; onFinishWorkout() }) { Text("Finish workout") } },
            dismissButton = {
                Row {
                    if (structure.cardioEntries.isEmpty()) {
                        TextButton(onClick = {
                            showFinishConfirmation = false
                            cardioSelected = true
                            onSavePosition(null, 1, null)
                        }) { Text("Add cardio") }
                    }
                    TextButton(onClick = { showFinishConfirmation = false }) { Text("Return to workout") }
                }
            },
        )
    }

    val orderedBlocks = structure?.blocks.orEmpty().sortedBy { it.sortOrder }
    val activeBlock = orderedBlocks.firstOrNull { it.id == structure?.session?.currentBlockId }
        ?: orderedBlocks.firstOrNull()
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

    val currentBlock = orderedBlocks.firstOrNull { it.id == localPosition?.blockId }
        ?: activeBlock
    val currentRound = localPosition?.round?.coerceIn(1, currentBlock?.rounds ?: 1) ?: 1
    val eligibleExercises = currentBlock?.exercises.orEmpty()
        .filter { it.firstRound <= currentRound }
        .sortedBy { it.sortOrder }
    val currentExercise = eligibleExercises.firstOrNull { it.id == localPosition?.exerciseId }
        ?: eligibleExercises.firstOrNull()
    val activePrevious = currentExercise?.let { previousPerformance[it.id] }
    val progression = remember(structure) { structure?.let(::workoutSteps).orEmpty() }
    val supersets = orderedBlocks.filter { it.type == WorkoutBlockType.SUPERSET }
    val supersetPosition = supersets.indexOfFirst { it.id == currentBlock?.id } + 1
    val exercisePosition = eligibleExercises.indexOfFirst { it.id == currentExercise?.id } + 1
    val currentStepIndex = progression.indexOfFirst {
        if (cardioSelected) {
            it.cardio
        } else if (currentBlock?.type == WorkoutBlockType.SUPERSET) {
            !it.cardio && it.block?.id == currentBlock.id && it.round == currentRound && it.exercise?.id == currentExercise?.id
        } else {
            !it.cardio && it.block?.id == currentBlock?.id &&
                it.round == currentRound && it.exercise?.id == currentExercise?.id
        }
    }
    val navigationIndex = when {
        currentStepIndex >= 0 -> currentStepIndex
        currentBlock == null || progression.isEmpty() -> -1
        else -> {
            progression.indexOfFirst { !it.cardio && it.block?.sortOrder == currentBlock.sortOrder && it.round >= currentRound }
                .takeIf { it >= 0 } ?: progression.indexOfLast { !it.cardio && (it.block?.sortOrder ?: -1) < currentBlock.sortOrder }
        }
    }

    fun moveTo(block: WorkoutSessionBlock, round: Int, exercise: WorkoutSessionExercise?) {
        cardioSelected = false
        val next = WorkoutPosition(block.id, round.coerceIn(1, block.rounds), exercise?.id)
        localPosition = next
        onSavePosition(next.blockId, next.round, next.exerciseId)
    }

    fun applyStep(step: WorkoutStep, persist: Boolean = false) {
        if (step.cardio) {
            cardioSelected = true
            if (persist) onSavePosition(null, 1, null)
        } else {
            step.block?.let { block ->
                val exercise = step.exercise ?: block.exercises
                    .filter { it.firstRound <= step.round }
                    .minByOrNull { it.sortOrder }
                cardioSelected = false
                localPosition = WorkoutPosition(block.id, step.round.coerceIn(1, block.rounds), exercise?.id)
            }
        }
    }

    fun nextIncompleteStep(exerciseId: UUID, round: Int): WorkoutStep? {
        val index = progression.indexOfFirst { !it.cardio && it.exercise?.id == exerciseId && it.round == round }
        if (index < 0) return null
        return progression.drop(index + 1).firstOrNull { step ->
            val exercise = step.exercise ?: return@firstOrNull false
            val result = exercise.results.firstOrNull { it.roundNumber == step.round }
            !step.cardio && result?.isCompleted != true && result?.isSkipped != true
        }
    }

    fun automaticNextStep(exerciseId: UUID, round: Int): WorkoutStep? =
        nextIncompleteStep(exerciseId, round)
            ?: progression.lastOrNull()?.takeIf { it.cardio && structure?.cardioEntries.orEmpty().isNotEmpty() }

    fun advanceAfterSaved(next: WorkoutStep?) {
        if (next != null) {
            applyStep(next)
        } else {
            showFinishConfirmation = true
        }
    }

    fun moveTo(step: WorkoutStep) {
        if (step.cardio) applyStep(step, persist = true)
        else step.block?.let { block ->
            val exercise = step.exercise ?: block.exercises.filter { it.firstRound <= step.round }.minByOrNull { it.sortOrder }
            moveTo(block, step.round, exercise)
        }
    }

    LaunchedEffect(structure?.session?.id, structure?.session?.currentBlockId, structure?.blocks?.size) {
        if (structure != null && structure.session.currentBlockId == null && structure.blocks.isNotEmpty()) {
            cardioSelected = true
        }
    }

    if (pendingRoundConfirmation != null && structure != null) {
        val block = structure.blocks.firstOrNull { it.id == pendingRoundConfirmation }
        val newRoundCount = (block?.rounds ?: 1) - 1
        val resultsAtRisk = block?.exercises.orEmpty().flatMap { exercise ->
            exercise.results.filter { it.roundNumber > newRoundCount }
                .map { "${exerciseDisplayName(exercise.name)} (round ${it.roundNumber})" }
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

    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(structure?.session?.startedAt) {
        while (true) {
            tick = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val phase = when {
        cardioSelected -> "CARDIO"
        currentBlock?.type == WorkoutBlockType.WARMUP -> "WARM-UP"
        currentBlock?.type == WorkoutBlockType.SUPERSET -> "STRENGTH"
        else -> "WORKOUT"
    }
    val sectionContext = when {
        cardioSelected -> "Optional final stage"
        currentBlock?.type == WorkoutBlockType.WARMUP -> "Warm-up"
        currentBlock?.type == WorkoutBlockType.SUPERSET -> "$supersetPosition of ${supersets.size}"
        else -> "No sections yet"
    }
    val positionContext = when {
        cardioSelected -> {
            val entries = structure?.cardioEntries.orEmpty()
            val minutes = entries.sumOf { it.durationSeconds } / 60
            if (entries.isEmpty()) "After all workout sections · No cardio recorded"
            else "After all workout sections · ${entries.size} ${if (entries.size == 1) "entry" else "entries"} · $minutes min"
        }
        currentBlock?.type == WorkoutBlockType.SUPERSET ->
            ""
        currentBlock?.type == WorkoutBlockType.WARMUP ->
            "Exercise $exercisePosition of ${eligibleExercises.size}"
        else -> "Add sections to begin"
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().height(40.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showLeaveDialog = true }) { Text("Home") }
                    Text(
                        structure?.session?.name ?: "Workout",
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(
                        onClick = { showFinishConfirmation = true },
                        modifier = Modifier.testTag("finish-workout-header"),
                    ) { Text("Finish") }
                }
            }
        },
        bottomBar = {
            val previousStep = progression.getOrNull(navigationIndex - 1)
            val nextStep = progression.getOrNull(if (navigationIndex < 0) 0 else navigationIndex + 1)
            val lastWorkoutStepIndex = progression.indexOfLast { !it.cardio }
            val isFinalWorkoutStage = cardioSelected ||
                (lastWorkoutStepIndex >= 0 && navigationIndex == lastWorkoutStepIndex) ||
                (lastWorkoutStepIndex < 0 && orderedBlocks.isEmpty())
            Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    if (isFinalWorkoutStage && !cardioSelected) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(
                                onClick = { cardioSelected = true },
                                modifier = Modifier.testTag("optional-cardio"),
                            ) { Text("Add optional cardio") }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            enabled = previousStep != null,
                            onClick = { previousStep?.let(::moveTo) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("workout-previous"),
                        ) { Text("Previous") }
                        if (isFinalWorkoutStage) {
                            Button(
                                onClick = { showFinishConfirmation = true },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("finish-workout"),
                            ) { Text("Finish") }
                        } else {
                            Button(
                                enabled = nextStep != null,
                                onClick = { nextStep?.let(::moveTo) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("workout-next"),
                            ) { Text("Next") }
                        }
                    }
                }
            }
        },
    ) { contentPadding ->
        if (structure == null) {
            Text("Loading workout…", modifier = Modifier.padding(contentPadding).padding(16.dp))
        } else {
            BoxWithConstraints(Modifier.fillMaxSize().padding(contentPadding)) {
                val horizontalInset = workoutHorizontalInset(maxWidth)
                Column(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxHeight()
                        .align(androidx.compose.ui.Alignment.TopCenter)
                        .padding(horizontal = horizontalInset).padding(top = 2.dp, bottom = 6.dp)
                        .testTag("active-workout"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                WorkoutProgressHeader(
                    phase = phase,
                    sectionContext = sectionContext,
                    positionContext = positionContext,
                    elapsed = elapsedLabel(structure.session.startedAt, tick),
                    onOverview = { showExerciseOverview = true },
                    overviewEnabled = orderedBlocks.isNotEmpty(),
                )
                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                when {
                    cardioSelected -> {
                        Card(
                            modifier = Modifier.weight(1f).fillMaxWidth().testTag("cardio-section"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            CardioEditor(
                                entries = structure.cardioEntries,
                                onAdd = onAddCardio,
                                onEdit = onEditCardio,
                                onDelete = onDeleteCardio,
                            )
                        }
                    }
                    structure.blocks.isEmpty() -> {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            Text("No workout sections", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    currentBlock != null && currentBlock.type == WorkoutBlockType.SUPERSET -> {
                        Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth().testTag("superset-round-selector"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items((1..currentBlock.rounds).toList()) { round ->
                                    val completed = eligibleExercises.all { exercise ->
                                        exercise.results.any { it.roundNumber == round && (it.isCompleted || it.isSkipped) }
                                    }
                                    val selected = round == currentRound
                                    Surface(
                                        modifier = Modifier.height(34.dp).clickable {
                                            moveTo(currentBlock, round, eligibleExercises.firstOrNull())
                                        },
                                        shape = MaterialTheme.shapes.small,
                                        color = when {
                                            selected -> MaterialTheme.colorScheme.primaryContainer
                                            completed -> GymTrackerColors.success.copy(alpha = 0.14f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                    ) {
                                        Box(Modifier.padding(horizontal = 12.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                            Text(
                                                "R$round${if (completed) " ✓" else ""}",
                                                color = when {
                                                    selected -> MaterialTheme.colorScheme.primary
                                                    completed -> GymTrackerColors.success
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    }
                                }
                            }
                            AnimatedContent(
                                targetState = currentRound,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "superset-round-transition",
                            ) { visibleRound ->
                                Column(
                                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    eligibleExercises.forEachIndexed { index, exercise ->
                                        key(exercise.id) {
                                            ExecutionCard(
                                                exercise = exercise,
                                                exerciseLibrary = exercises.firstOrNull { it.id == exercise.exerciseId },
                                                round = visibleRound,
                                                categoryName = exercise.categoryName,
                                                previous = previousPerformance[exercise.id],
                                                identifier = "A${index + 1}",
                                                focused = exercise.id == currentExercise?.id && visibleRound == currentRound,
                                                compact = true,
                                                onRecord = { onRecordResult(exercise.id, visibleRound, it) },
                                                onSkip = { onSkipExercise(exercise.id, visibleRound) },
                                onComplete = { result ->
                                    val next = automaticNextStep(exercise.id, visibleRound)
                                    onMarkComplete(
                                        exercise.id,
                                        visibleRound,
                                        result,
                                        next?.block?.id,
                                        next?.round ?: 1,
                                        next?.exercise?.id,
                                    ) { advanceAfterSaved(next) }
                                },
                                onSkipAndAdvance = {
                                    val next = automaticNextStep(exercise.id, visibleRound)
                                    onSkipAndAdvance(
                                        exercise.id,
                                        visibleRound,
                                        next?.block?.id,
                                        next?.round ?: 1,
                                        next?.exercise?.id,
                                    ) { advanceAfterSaved(next) }
                                },
                                            )
                                        }
                                    }
                                    if (eligibleExercises.isEmpty()) {
                                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("No exercises in this section yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Button(onClick = { showExerciseLibrary = true }) { Text("Add exercise") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    currentExercise != null && currentBlock != null -> {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 16.dp)
                                .testTag("exercise-content"),
                        ) {
                            ExecutionCard(
                                exercise = currentExercise,
                                exerciseLibrary = exercises.firstOrNull { it.id == currentExercise.exerciseId },
                                round = currentRound,
                                categoryName = currentExercise.categoryName,
                                previous = activePrevious,
                                focused = true,
                                onRecord = { onRecordResult(currentExercise.id, currentRound, it) },
                                onSkip = { onSkipExercise(currentExercise.id, currentRound) },
                                onComplete = { result ->
                                    val next = automaticNextStep(currentExercise.id, currentRound)
                                    onMarkComplete(
                                        currentExercise.id,
                                        currentRound,
                                        result,
                                        next?.block?.id,
                                        next?.round ?: 1,
                                        next?.exercise?.id,
                                    ) { advanceAfterSaved(next) }
                                },
                                onSkipAndAdvance = {
                                    val next = automaticNextStep(currentExercise.id, currentRound)
                                    onSkipAndAdvance(
                                        currentExercise.id,
                                        currentRound,
                                        next?.block?.id,
                                        next?.round ?: 1,
                                        next?.exercise?.id,
                                    ) { advanceAfterSaved(next) }
                                },
                            )
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        ) {
                            Text("No exercises in this section yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (currentBlock?.type == WorkoutBlockType.SUPERSET) {
                                Button(onClick = { showExerciseLibrary = true }) { Text("Add exercise") }
                            }
                        }
                    }
                }
                }
            }
        }
    }

    if (showExerciseOverview && structure != null && orderedBlocks.isNotEmpty()) {
        ExerciseOverviewSheet(
            blocks = orderedBlocks,
            selectedBlockId = currentBlock?.id,
            currentRound = currentRound,
            currentExerciseId = currentExercise?.id,
            exercises = exercises,
            onDismiss = { showExerciseOverview = false },
            onSelectBlock = { block ->
                val round = if (block.id == currentBlock?.id) currentRound else 1
                val exercise = block.exercises.firstOrNull { it.firstRound <= round }
                moveTo(block, round, exercise)
            },
            onSelectRound = { block, round ->
                val exercise = block.exercises.firstOrNull {
                    it.id == currentExercise?.id && it.firstRound <= round
                } ?: block.exercises.firstOrNull { it.firstRound <= round }
                moveTo(block, round, exercise)
            },
            onSelectExercise = { block, round, exercise ->
                moveTo(block, round, exercise)
                showExerciseOverview = false
            },
            onChangeRounds = onChangeRounds,
            onAddExercise = { _ ->
                showExerciseOverview = false
                showExerciseLibrary = true
            },
            onRemoveExercise = onRemoveExercise,
            onReorderExercises = onReorderExercises,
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
}

@Composable
private fun WorkoutProgressHeader(
    phase: String,
    sectionContext: String,
    positionContext: String,
    elapsed: String,
    onOverview: () -> Unit,
    overviewEnabled: Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        phase,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(sectionContext, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                Text(
                    "$elapsed elapsed",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
                if (positionContext.isBlank()) {
                    TextButton(
                        enabled = overviewEnabled,
                        onClick = onOverview,
                        modifier = Modifier.testTag("exercise-overview"),
                    ) { Text("Overview") }
                }
            }
            if (positionContext.isNotBlank()) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        positionContext,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                    )
                    TextButton(
                        enabled = overviewEnabled,
                        onClick = onOverview,
                        modifier = Modifier.testTag("exercise-overview"),
                    ) { Text("Overview") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseOverviewSheet(
    blocks: List<WorkoutSessionBlock>,
    selectedBlockId: UUID?,
    currentRound: Int,
    currentExerciseId: UUID?,
    exercises: List<Exercise>,
    onDismiss: () -> Unit,
    onSelectBlock: (WorkoutSessionBlock) -> Unit,
    onSelectRound: (WorkoutSessionBlock, Int) -> Unit,
    onSelectExercise: (WorkoutSessionBlock, Int, WorkoutSessionExercise) -> Unit,
    onChangeRounds: (UUID, Int) -> Unit,
    onAddExercise: (WorkoutSessionBlock) -> Unit,
    onRemoveExercise: (UUID) -> Unit,
    onReorderExercises: (UUID, List<UUID>) -> Unit,
) {
    val selectedBlock = blocks.firstOrNull { it.id == selectedBlockId }
    val supersetBlocks = blocks.filter { it.type == WorkoutBlockType.SUPERSET }
    val sectionLabel = { block: WorkoutSessionBlock ->
        if (block.type == WorkoutBlockType.WARMUP) {
            "Warm-up"
        } else {
            "Strength ${supersetBlocks.indexOfFirst { it.id == block.id } + 1}"
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Workout overview", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("close-overview")) { Text("Done") }
                }
                Text(
                    "Choose a section, round, or exercise.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(blocks, key = { it.id }) { block ->
                        val isSelected = block.id == selectedBlock?.id
                        Surface(
                            modifier = Modifier.height(48.dp)
                                .testTag("section-${block.id}")
                                .clickable(onClick = { onSelectBlock(block) }),
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = androidx.compose.ui.Alignment.Center,
                            ) {
                                Text(
                                    sectionLabel(block),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
                if (selectedBlock != null && selectedBlock.type == WorkoutBlockType.SUPERSET) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(
                            "Round $currentRound of ${selectedBlock.rounds}",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        TextButton(
                            enabled = selectedBlock.rounds > 1,
                            onClick = { onChangeRounds(selectedBlock.id, selectedBlock.rounds - 1) },
                            modifier = Modifier.testTag("decrease-rounds"),
                        ) { Text("−") }
                        TextButton(
                            onClick = { onChangeRounds(selectedBlock.id, selectedBlock.rounds + 1) },
                            modifier = Modifier.testTag("increase-rounds"),
                        ) { Text("+") }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items((1..selectedBlock.rounds).toList()) { round ->
                            val isSelected = round == currentRound
                            Surface(
                                modifier = Modifier.height(48.dp)
                                    .testTag("round-$round")
                                    .clickable(onClick = { onSelectRound(selectedBlock, round) }),
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = androidx.compose.ui.Alignment.Center,
                                ) {
                                    Text(
                                        "$round",
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Exercises", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (selectedBlock?.type == WorkoutBlockType.SUPERSET) {
                        TextButton(onClick = { onAddExercise(selectedBlock) }) { Text("Add") }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
            }

            if (selectedBlock == null) {
                Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    Text("Select a section", modifier = Modifier.padding(16.dp))
                }
            } else {
                val visibleExercises = selectedBlock.exercises
                    .filter { it.firstRound <= currentRound }
                    .sortedBy { it.sortOrder }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (visibleExercises.isEmpty()) {
                        item {
                            Text(
                                "No exercises in this section yet.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                    items(visibleExercises, key = { "overview-exercise-${it.id}" }) { exercise ->
                        val result = exercise.results.firstOrNull { it.roundNumber == currentRound }
                        val index = selectedBlock.exercises.sortedBy { it.sortOrder }
                            .indexOfFirst { it.id == exercise.id }
                        ExerciseStatusCard(
                            exercise = exercise,
                            exerciseLibrary = exercises.firstOrNull { it.id == exercise.exerciseId },
                            result = result,
                            isCurrent = selectedBlock.id == selectedBlockId && exercise.id == currentExerciseId,
                            canReorder = selectedBlock.type == WorkoutBlockType.SUPERSET,
                            index = index,
                            total = selectedBlock.exercises.size,
                            onSelect = { onSelectExercise(selectedBlock, currentRound, exercise) },
                            onMove = { direction ->
                                val reordered = selectedBlock.exercises.sortedBy { it.sortOrder }.toMutableList()
                                val from = reordered.indexOfFirst { it.id == exercise.id }
                                val to = from + direction
                                if (to in reordered.indices) {
                                    val item = reordered.removeAt(from)
                                    reordered.add(to, item)
                                    onReorderExercises(selectedBlock.id, reordered.map { it.id })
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
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth().testTag("overview-exercise-${exercise.id}"),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
        ),
        border = if (isCurrent) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(exerciseDisplayName(exercise.name, exerciseLibrary?.name), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${exercise.categoryName} · $status",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                    )
                    resultSummary(result, exerciseLibrary)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                TextButton(
                    onClick = onSelect,
                    modifier = Modifier.testTag("select-exercise-${exercise.id}"),
                ) { Text(if (isCurrent) "Current" else "Select") }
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
private fun CardioEditor(
    entries: List<CardioEntry>,
    onAdd: (CardioActivityType, Int) -> Unit,
    onEdit: (UUID, CardioActivityType, Int) -> Unit,
    onDelete: (UUID) -> Unit,
) {
    var editing by remember { mutableStateOf<CardioEntry?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Cardio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { editing = null; showAdd = true }) { Text("Add cardio") }
        }
        if (entries.isEmpty()) Text("Optional · no cardio recorded", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        entries.sortedBy { it.sortOrder }.forEach { entry ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("${entry.activityType.displayName} · ${entry.durationSeconds / 60} min", Modifier.weight(1f))
                TextButton(onClick = { editing = entry; showAdd = true }) { Text("Edit") }
                TextButton(onClick = { onDelete(entry.id) }) { Text("Delete") }
            }
        }
        Text("Total ${entries.sumOf { it.durationSeconds } / 60} min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    if (showAdd) {
        val original = editing
        var type by remember(original) { mutableStateOf(original?.activityType ?: CardioActivityType.ELLIPTICAL) }
        var minutes by remember(original) { mutableStateOf(original?.durationSeconds?.div(60)?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(if (original == null) "Add cardio" else "Edit cardio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CardioActivityType.entries.forEach { option ->
                        TextButton(onClick = { type = option }) { Text((if (type == option) "✓ " else "") + option.displayName) }
                    }
                    NumericField(minutes, "Duration (minutes)", "cardio-duration") { minutes = it }
                }
            },
            confirmButton = {
                TextButton(enabled = (minutes.toIntOrNull() ?: 0) > 0, onClick = {
                    val value = minutes.toIntOrNull() ?: return@TextButton
                    if (original == null) onAdd(type, value) else onEdit(original.id, type, value)
                    showAdd = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ExecutionCard(
    exercise: WorkoutSessionExercise,
    exerciseLibrary: Exercise?,
    round: Int,
    categoryName: String,
    previous: PreviousPerformance?,
    identifier: String? = null,
    compact: Boolean = false,
    focused: Boolean = false,
    modifier: Modifier = Modifier,
    onRecord: (SetResultInput) -> Unit,
    onSkip: () -> Unit,
    onComplete: (SetResultInput) -> Unit,
    onSkipAndAdvance: () -> Unit,
) {
    val result = exercise.results.firstOrNull { it.roundNumber == round }
    var reps by remember(exercise.id, round) { mutableStateOf(result?.actualReps?.toString().orEmpty()) }
    var duration by remember(exercise.id, round) { mutableStateOf(result?.actualDurationSeconds?.toString().orEmpty()) }
    var weight by remember(exercise.id, round) { mutableStateOf(result?.actualWeightKg?.toString().orEmpty()) }
    var actualVariant by remember(exercise.id, round) {
        mutableStateOf(result?.actualExecutionVariant ?: exercise.roundTargets[round]?.executionVariant)
    }
    var showVariantMenu by remember(exercise.id, round) { mutableStateOf(false) }
    val componentRows = exerciseLibrary?.components.orEmpty()
        .filter { it.tracksDuration }
    var componentValues by remember(exercise.id, round, componentRows) {
        mutableStateOf(componentRows.associate { it.position to (result?.componentDurationsSeconds?.get(it.position)?.toString() ?: "") })
    }
    val displayName = exerciseDisplayName(exercise.name, exerciseLibrary?.name)
    val isSharedDurationSequence = displayName == "Plank sequence"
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
    val roundTarget = exercise.roundTargets[round]
    val currentTarget = roundTarget?.asExerciseTarget() ?: exercise.target

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            if (focused) 2.dp else 1.dp,
            when {
                focused -> MaterialTheme.colorScheme.primary
                result?.isCompleted == true -> GymTrackerColors.success.copy(alpha = 0.8f)
                result?.isSkipped == true -> GymTrackerColors.warning.copy(alpha = 0.75f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            },
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (identifier != null) {
                    Text(identifier, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                }
                val completionStatus = when {
                    result?.isSkipped == true -> "Skipped"
                    result?.isCompleted == true -> "Completed"
                    resultSummary(result, exerciseLibrary) != null -> "In progress"
                    else -> "Not started"
                }
                val completionColor = when {
                    result?.isSkipped == true -> GymTrackerColors.warning
                    result?.isCompleted == true -> GymTrackerColors.success
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        displayName,
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    )
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(
                            categoryName,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            completionStatus,
                            modifier = Modifier.testTag("completion-status-${exercise.id}"),
                            color = completionColor,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            val targets = buildList {
                roundTarget?.executionVariant?.let { add(it.name.lowercase().replace('_', ' ') + " execution") }
                currentTarget.reps?.let { add("$it reps") }
                currentTarget.durationSeconds?.let { add("${it}s") }
                currentTarget.weightKg?.let { add("+${it}kg external") }
            }
            if (targets.isNotEmpty()) {
                Text(
                    text = "Target: ${targets.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (exercise.tracksReps) {
                Box {
                    Box(
                        modifier = Modifier.height(48.dp)
                            .clickable { showVariantMenu = true }
                            .testTag("execution-variant"),
                        contentAlignment = androidx.compose.ui.Alignment.CenterStart,
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ) {
                            Box(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                Text("Execution: ${actualVariant?.name?.lowercase()?.replace('_', ' ') ?: "regular"}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    DropdownMenu(expanded = showVariantMenu, onDismissRequest = { showVariantMenu = false }) {
                        (listOf(null) + ExecutionVariant.entries).forEach { variant ->
                            DropdownMenuItem(
                                text = { Text(variant?.name?.lowercase()?.replace('_', ' ') ?: "Unspecified") },
                                onClick = { actualVariant = variant; showVariantMenu = false },
                            )
                        }
                    }
                }
            }
            PreviousPerformanceCard(previous, exerciseLibrary, round)
            val hasSimpleDurationField = exercise.tracksDuration && componentRows.isEmpty() && !isSharedDurationSequence
            if (exercise.tracksReps && exercise.tracksWeight) {
                MeasurementFieldsRow(
                    firstField = {
                        NumericField(
                            value = reps,
                            label = "Repetitions",
                            testTag = "actual-reps",
                            onValueChange = { value ->
                                reps = value
                                onRecord(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant))
                            },
                        )
                    },
                    secondField = {
                        NumericField(
                            value = weight,
                            label = "Weight (kg)",
                            decimal = true,
                            testTag = "actual-weight",
                            onValueChange = { value ->
                                weight = value
                                onRecord(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant))
                            },
                        )
                    },
                )
            } else if (exercise.tracksReps && hasSimpleDurationField) {
                MeasurementFieldsRow(
                    firstField = {
                        NumericField(
                            value = reps,
                            label = "Repetitions",
                            testTag = "actual-reps",
                            onValueChange = { value ->
                                reps = value
                                onRecord(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant))
                            },
                        )
                    },
                    secondField = {
                        NumericField(
                            value = duration,
                            label = "Duration (seconds)",
                            testTag = "actual-duration",
                            onValueChange = { value ->
                                duration = value
                                onRecord(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant))
                            },
                        )
                    },
                )
            } else if (exercise.tracksReps) {
                NumericField(
                    value = reps,
                    label = "Repetitions",
                    testTag = "actual-reps",
                    onValueChange = { value ->
                        reps = value
                        onRecord(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant))
                    },
                )
            }
            if (hasSimpleDurationField && !exercise.tracksReps) {
                NumericField(
                    value = duration,
                    label = "Duration (seconds)",
                    testTag = "actual-duration",
                    onValueChange = { value ->
                        duration = value
                        onRecord(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant))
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
                            onRecord(resultInput(exercise, round, result, reps, duration, weight, updatedValues, actualVariant))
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
                            onRecord(resultInput(exercise, round, result, reps, duration, weight, updatedValues, actualVariant))
                        },
                    )
                }
            }
            if (exercise.tracksWeight && !exercise.tracksReps) {
                NumericField(
                    value = weight,
                    label = "Weight (kg)",
                    decimal = true,
                    testTag = "actual-weight",
                    onValueChange = { value ->
                        weight = value
                        onRecord(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant))
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onComplete(resultInput(exercise, round, result, reps, duration, weight, componentValues, actualVariant)) },
                    modifier = Modifier.weight(1f).height(if (compact) 48.dp else 52.dp),
                ) { Text(if (result?.isCompleted == true) "Update complete" else "Mark complete") }
                OutlinedButton(
                    onClick = onSkipAndAdvance,
                    modifier = Modifier.height(if (compact) 48.dp else 52.dp).testTag("skip-exercise"),
                ) { Text(if (result?.isSkipped == true) "Skipped" else "Skip") }
            }
        }
    }
}

@Composable
private fun MeasurementFieldsRow(
    firstField: @Composable () -> Unit,
    secondField: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 280.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { firstField() }
                Box(Modifier.weight(1f)) { secondField() }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                firstField()
                secondField()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumericField(
    value: String,
    label: String,
    testTag: String,
    decimal: Boolean = false,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()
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
        modifier = modifier.widthIn(min = 0.dp).fillMaxWidth().height(56.dp)
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusChanged { focus ->
                if (focus.isFocused) coroutineScope.launch { bringIntoViewRequester.bringIntoView() }
            }
            .testTag(testTag),
    )
}

@Composable
private fun PreviousPerformanceCard(previous: PreviousPerformance?, exercise: Exercise?, round: Int) {
    val previousResult = previous ?: return
    val formatter = remember {
        DateTimeFormatter.ofPattern("MMM d, yyyy").withZone(ZoneId.systemDefault())
    }
    val matchingResults = previousResult.results.filter { result -> result.roundNumber == round }
    if (matchingResults.isEmpty()) return
    val summary = matchingResults.joinToString("  ·  ") { result ->
        buildList {
            result.actualReps?.let { add("$it reps") }
            result.actualWeightKg?.let { add("$it kg") }
            result.actualDurationSeconds?.let { add("${it}s") }
            add(result.actualExecutionVariant?.name?.lowercase()?.replace('_', ' ') ?: "regular")
            componentDurationSummary(result, exercise)?.let { add(it) }
            if (isEmpty()) add("No values")
        }.joinToString(" · ")
    }
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            "PREVIOUS · ${formatter.format(previousResult.sessionStartedAt)} · R$round",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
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
    round: Int,
    existing: SetResult?,
    reps: String,
    duration: String,
    weight: String,
    components: Map<Int, String>,
    actualVariant: ExecutionVariant?,
) = SetResultInput(
    actualReps = if (exercise.tracksReps) reps.toIntOrNull() else null,
    actualDurationSeconds = if (exercise.tracksDuration && components.isEmpty()) duration.toIntOrNull() else null,
    actualWeightKg = if (exercise.tracksWeight) weight.toDoubleOrNull() else null,
    componentDurationsSeconds = components.mapNotNull { (position, value) ->
        value.toIntOrNull()?.let { position to it }
    }.toMap(),
    isCompleted = existing?.isCompleted == true,
    isSkipped = false,
    actualExecutionVariant = actualVariant,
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

private fun exerciseDisplayName(sessionName: String, catalogueName: String? = null): String =
    if (sessionName == "Six plank variations" || catalogueName == "Plank sequence") {
        "Plank sequence"
    } else {
        sessionName
    }
