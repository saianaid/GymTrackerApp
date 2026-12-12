package com.gymtracker.app.feature.workout

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseComponent
import com.gymtracker.app.domain.model.CardioActivityType
import com.gymtracker.app.domain.model.CardioEntry
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.SetResult
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.model.WorkoutSessionBlock
import com.gymtracker.app.domain.model.WorkoutSessionExercise
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import com.gymtracker.app.domain.model.WorkoutTemplate
import java.time.Instant
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h873dp")
class WorkoutFlowScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stackedExerciseCardsStayActionableWithoutAnExerciseScroller() {
        val now = Instant.parse("2026-01-01T10:00:00Z")
        val exerciseId = UUID.randomUUID()
        val structure = WorkoutSessionStructure(
            session = WorkoutSession(UUID.randomUUID(), null, null, "Layout check", SessionStatus.IN_PROGRESS, now, null, null, UUID.randomUUID(), 1),
            blocks = listOf(WorkoutSessionBlock(
                UUID.randomUUID(), WorkoutBlockType.SUPERSET, 0, 1,
                listOf(
                    WorkoutSessionExercise(exerciseId, exerciseId, "Long exercise", "Category", true, false, false, 0, 1, ExerciseTarget(reps = 10)),
                    WorkoutSessionExercise(UUID.randomUUID(), UUID.randomUUID(), "Following exercise", "Category", true, false, false, 1, 1, ExerciseTarget(reps = 10)),
                ),
            )),
        )
        composeRule.setContent { ActiveWorkoutScreen(structure = structure, onGoHome = {}) }

        composeRule.onNodeWithTag("workout-previous").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-next").assertIsDisplayed()
        composeRule.onNodeWithTag("finish-workout-header").assertIsDisplayed()
        composeRule.onAllNodesWithText("Mark complete").assertCountEquals(2)
        composeRule.onNodeWithTag("exercise-content-scroll").assertDoesNotExist()
        composeRule.onAllNodesWithTag("actual-reps").assertCountEquals(2)
        composeRule.onAllNodesWithTag("actual-reps")[0].assertIsDisplayed()
        composeRule.onAllNodesWithTag("actual-weight").assertCountEquals(0)
        composeRule.onNodeWithText("+").assertDoesNotExist()
        composeRule.onNodeWithText("−").assertDoesNotExist()
    }

    @Test
    fun hipFlexorRepetitionsAndDurationShareRowWhenWidthAllows() {
        val blockId = UUID.randomUUID()
        val exerciseId = UUID.randomUUID()
        val exercise = WorkoutSessionExercise(
            id = exerciseId,
            exerciseId = exerciseId,
            name = "Hip flexor compression",
            categoryName = "Hip flexors",
            tracksReps = true,
            tracksDuration = true,
            tracksWeight = false,
            sortOrder = 0,
            firstRound = 1,
            target = ExerciseTarget(reps = 12, durationSeconds = 12),
        )
        val block = WorkoutSessionBlock(blockId, WorkoutBlockType.SUPERSET, 0, 1, listOf(exercise))
        composeRule.setContent { ActiveWorkoutScreen(structure = workoutStructure(blockId, exerciseId, listOf(block)), onGoHome = {}) }

        composeRule.onNodeWithTag("actual-reps").assertIsDisplayed()
        composeRule.onNodeWithTag("actual-duration").assertIsDisplayed()
        composeRule.onNodeWithTag("actual-weight").assertDoesNotExist()
        val repsBounds = composeRule.onNodeWithTag("actual-reps").fetchSemanticsNode().boundsInRoot
        val durationBounds = composeRule.onNodeWithTag("actual-duration").fetchSemanticsNode().boundsInRoot
        assertTrue("paired fields should begin on the same row: reps=$repsBounds duration=$durationBounds", kotlin.math.abs(repsBounds.top - durationBounds.top) < 1f)
        assertTrue("repetitions should precede duration", repsBounds.left < durationBounds.left)
    }

    @Test
    fun hipFlexorMeasurementFieldsWrapOnNarrowScreens() {
        val blockId = UUID.randomUUID()
        val exerciseId = UUID.randomUUID()
        val exercise = WorkoutSessionExercise(
            id = exerciseId,
            exerciseId = exerciseId,
            name = "Hip flexor compression",
            categoryName = "Hip flexors",
            tracksReps = true,
            tracksDuration = true,
            tracksWeight = false,
            sortOrder = 0,
            firstRound = 1,
            target = ExerciseTarget(reps = 12, durationSeconds = 12),
        )
        val block = WorkoutSessionBlock(blockId, WorkoutBlockType.SUPERSET, 0, 1, listOf(exercise))
        val structure = workoutStructure(blockId, exerciseId, listOf(block))
        composeRule.setContent {
            androidx.compose.foundation.layout.Box(
                Modifier.width(260.dp).fillMaxHeight(),
            ) {
                ActiveWorkoutScreen(structure = structure, onGoHome = {})
            }
        }

        val repsBounds = composeRule.onNodeWithTag("actual-reps").fetchSemanticsNode().boundsInRoot
        val durationBounds = composeRule.onNodeWithTag("actual-duration").fetchSemanticsNode().boundsInRoot
        assertTrue("narrow width should wrap the duration field", durationBounds.top > repsBounds.top)
    }

    @Test
    fun templateSelectionShowsAvailableWorkoutsAndCanStartBlankOrResume() {
        val templateId = UUID.randomUUID()
        val activeSessionId = UUID.randomUUID()
        var startedTemplate: UUID? = null
        var resumedSession: UUID? = null
        var startedBlank = false
        composeRule.setContent {
            TemplateSelectionScreen(
                state = TemplateSelectionUiState(
                    templates = listOf(
                        WorkoutTemplate(
                            id = templateId,
                            name = "Strength day",
                            description = "Upper body focus",
                            catalogVersion = 1,
                            blocks = emptyList(),
                        ),
                    ),
                    activeSessions = listOf(activeSession(activeSessionId)),
                ),
                onStartTemplate = { startedTemplate = it.id },
                onStartBlank = { startedBlank = true },
                onResumeSession = { resumedSession = it },
                onBack = {},
            )
        }

        composeRule.onNodeWithText("Strength day").assertIsDisplayed()
        composeRule.onNodeWithText("Upper body focus").assertIsDisplayed()
        composeRule.onNodeWithText("Start this workout").performClick()
        assertEquals(templateId, startedTemplate)

        composeRule.onNodeWithText("Resume blank workout").performClick()
        assertEquals(activeSessionId, resumedSession)

        composeRule.onNodeWithText("Start blank workout").performScrollTo().performClick()
        assertTrue(startedBlank)
    }

    @Test
    fun activeWorkoutShowsSavedStructureAndConfirmsLeavingWithoutAbandoningIt() {
        val warmupBlockId = UUID.randomUUID()
        val structure = WorkoutSessionStructure(
            session = WorkoutSession(
                id = UUID.randomUUID(),
                templateId = null,
                templateCatalogVersion = null,
                name = "Blank workout",
                status = SessionStatus.IN_PROGRESS,
                startedAt = Instant.parse("2026-01-01T10:00:00Z"),
                completedAt = null,
                notes = null,
                currentBlockId = warmupBlockId,
                currentRoundNumber = 1,
            ),
            blocks = listOf(
                WorkoutSessionBlock(
                    id = warmupBlockId,
                    type = WorkoutBlockType.WARMUP,
                    sortOrder = 0,
                    rounds = 1,
                    exercises = emptyList(),
                ),
                WorkoutSessionBlock(
                    id = UUID.randomUUID(),
                    type = WorkoutBlockType.SUPERSET,
                    sortOrder = 1,
                    rounds = 3,
                    exercises = emptyList(),
                ),
            ),
        )
        var returnedHome = false
        composeRule.setContent {
                ActiveWorkoutScreen(
                    structure = structure,
                    onGoHome = { returnedHome = true },
                    onSaveForLater = { returnedHome = true },
                )
        }

        composeRule.onNodeWithText("Blank workout").assertIsDisplayed()
        composeRule.onNodeWithText("WARM-UP").assertIsDisplayed()
        composeRule.onNodeWithTag("exercise-overview").performClick()
        composeRule.onNodeWithText("Workout overview").assertIsDisplayed()
        composeRule.onNodeWithTag("section-${structure.blocks[0].id}").assertIsDisplayed()
        composeRule.onNodeWithText("Strength 1").assertIsDisplayed()
        composeRule.onNodeWithTag("close-overview").performClick()
        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Leave this workout?").assertIsDisplayed()
        composeRule.onNodeWithText("Save for later").performClick()

        assertTrue(returnedHome)
    }

    @Test
    fun historicalPlankSnapshotUsesCanonicalNameAndPrefillsSharedDuration() {
        val blockId = UUID.randomUUID()
        val sessionExerciseId = UUID.randomUUID()
        val exerciseId = UUID.randomUUID()
        val result = SetResult(
            id = UUID.randomUUID(),
            sessionExerciseId = sessionExerciseId,
            roundNumber = 1,
            actualReps = null,
            actualDurationSeconds = null,
            actualWeightKg = null,
            isCompleted = true,
            completedAt = Instant.parse("2026-01-01T10:01:00Z"),
            componentDurationsSeconds = (0..5).associateWith { 30 },
        )
        val plankSnapshot = WorkoutSessionExercise(
            id = sessionExerciseId,
            exerciseId = exerciseId,
            name = "Six plank variations",
            categoryName = "Core stability",
            tracksReps = false,
            tracksDuration = true,
            tracksWeight = false,
            sortOrder = 0,
            firstRound = 1,
            target = ExerciseTarget(durationSeconds = 30),
            results = listOf(result),
        )
        val block = WorkoutSessionBlock(
            id = blockId,
            type = WorkoutBlockType.WARMUP,
            sortOrder = 0,
            rounds = 1,
            exercises = listOf(plankSnapshot),
        )
        val cataloguePlank = Exercise(
            id = exerciseId,
            name = "Plank sequence",
            categoryId = UUID.randomUUID(),
            tracksReps = false,
            tracksDuration = true,
            tracksWeight = false,
            durationOptional = false,
            weightOptional = false,
            components = listOf(
                "Standard plank", "Side plank 1", "Side plank 2", "Inverted plank", "Boat", "Superman",
            ).mapIndexed { position, name -> ExerciseComponent(position, name, tracksDuration = true) },
        )
        val structure = workoutStructure(block.id, plankSnapshot.id, listOf(block))

        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = structure,
                exercises = listOf(cataloguePlank),
                onGoHome = {},
            )
        }

        composeRule.onAllNodesWithText("Plank sequence").assertCountEquals(1)
        composeRule.onAllNodesWithText("Six plank variations").assertCountEquals(0)
        composeRule.onAllNodesWithTag("plank-shared-duration").assertCountEquals(1)
        composeRule.onNodeWithTag("plank-shared-duration").assertTextContains("30")
    }

    @Test
    fun summaryShowsCardioAndSharedPlankDuration() {
        val blockId = UUID.randomUUID()
        val sessionExerciseId = UUID.randomUUID()
        val exerciseId = UUID.randomUUID()
        val plank = WorkoutSessionExercise(
            id = sessionExerciseId,
            exerciseId = exerciseId,
            name = "Six plank variations",
            categoryName = "Core stability",
            tracksReps = false,
            tracksDuration = true,
            tracksWeight = false,
            sortOrder = 0,
            firstRound = 1,
            target = ExerciseTarget(),
            results = listOf(
                SetResult(
                    id = UUID.randomUUID(),
                    sessionExerciseId = sessionExerciseId,
                    roundNumber = 1,
                    actualReps = null,
                    actualDurationSeconds = null,
                    actualWeightKg = null,
                    isCompleted = true,
                    completedAt = Instant.parse("2026-01-01T10:01:00Z"),
                    componentDurationsSeconds = (0..5).associateWith { 30 },
                ),
            ),
        )
        val structure = workoutStructure(
            blockId,
            plank.id,
            listOf(WorkoutSessionBlock(blockId, WorkoutBlockType.WARMUP, 0, 1, listOf(plank))),
        ).copy(
            session = workoutStructure(blockId, plank.id, emptyList()).session.copy(
                status = SessionStatus.COMPLETED,
                completedAt = Instant.parse("2026-01-01T10:30:00Z"),
            ),
            cardioEntries = listOf(CardioEntry(UUID.randomUUID(), UUID.randomUUID(), CardioActivityType.ELLIPTICAL, 720, 0)),
        )
        composeRule.setContent { WorkoutSummaryScreen(structure, onBack = {}) }
        composeRule.onNodeWithText("Plank sequence").assertIsDisplayed()
        composeRule.onNodeWithText("Round 1 · Completed · 30s shared across all six positions").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-summary").performScrollToNode(hasText("Elliptical · 12 min"))
        composeRule.onNodeWithText("Elliptical · 12 min").assertIsDisplayed()
        composeRule.onNodeWithText("Cardio · 1 entries · 12 min").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun warmupRecordsRepetitionsAndNavigatesToTheNextExercise() {
        val first = warmupExercise("Push-ups")
        val second = warmupExercise("Squats")
        val warmupBlockId = UUID.randomUUID()
        var savedResult: com.gymtracker.app.domain.model.SetResultInput? = null
        var savedPosition: UUID? = null
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = workoutStructure(
                    currentBlockId = warmupBlockId,
                    currentExerciseId = first.id,
                    blocks = listOf(
                        WorkoutSessionBlock(
                            id = warmupBlockId,
                            type = WorkoutBlockType.WARMUP,
                            sortOrder = 0,
                            rounds = 1,
                            exercises = listOf(first, second),
                        ),
                    ),
                ),
                onGoHome = {},
                onRecordResult = { _, _, result -> savedResult = result },
                onSavePosition = { _, _, exerciseId -> savedPosition = exerciseId },
                onMarkComplete = { _, _, result, nextBlockId, nextRound, nextExerciseId, onSaved ->
                    savedResult = result.copy(isCompleted = true)
                    assertEquals(warmupBlockId, nextBlockId)
                    assertEquals(1, nextRound)
                    savedPosition = nextExerciseId
                    onSaved()
                },
            )
        }

        composeRule.onNodeWithText("WARM-UP").assertIsDisplayed()
        composeRule.onNodeWithText("Exercise 1 of 2").assertIsDisplayed()
        composeRule.onNodeWithText("Push-ups").assertIsDisplayed()
        composeRule.onNodeWithTag("actual-reps").assertIsDisplayed()
        composeRule.onNodeWithText("Mark complete").assertIsDisplayed()
        composeRule.onNodeWithTag("skip-exercise").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-previous").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-next").assertIsDisplayed()
        composeRule.onNodeWithTag("actual-reps").performTextInput("12")
        assertEquals(12, savedResult?.actualReps)
        composeRule.onNodeWithText("Mark complete").performClick()
        assertTrue(savedResult?.isCompleted == true)
        assertEquals(second.id, savedPosition)
        composeRule.onNodeWithText("Squats").assertIsDisplayed()
        composeRule.onNodeWithText("Exercise 2 of 2").assertIsDisplayed()
    }

    @Test
    fun strengthShowsRepetitionsAndWeightTogetherWithPositionAndActions() {
        val exercise = WorkoutSessionExercise(
            id = UUID.randomUUID(),
            name = "Bench press",
            categoryName = "Chest",
            tracksReps = true,
            tracksDuration = false,
            tracksWeight = true,
            sortOrder = 0,
            firstRound = 1,
            target = ExerciseTarget(reps = 8, weightKg = 40.0),
        )
        val blockId = UUID.randomUUID()
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = workoutStructure(
                    currentBlockId = blockId,
                    currentExerciseId = exercise.id,
                    blocks = listOf(
                        WorkoutSessionBlock(
                            id = blockId,
                            type = WorkoutBlockType.SUPERSET,
                            sortOrder = 0,
                            rounds = 1,
                            exercises = listOf(exercise),
                        ),
                    ),
                ),
                onGoHome = {},
            )
        }

        composeRule.onNodeWithText("STRENGTH").assertIsDisplayed()
        composeRule.onNodeWithText("1 of 1").assertIsDisplayed()
        composeRule.onNodeWithTag("superset-round-selector").assertIsDisplayed()
        composeRule.onNodeWithText("R1").assertIsDisplayed()
        composeRule.onNodeWithText("Bench press").assertIsDisplayed()
        composeRule.onNodeWithTag("actual-reps").assertIsDisplayed()
        composeRule.onNodeWithTag("actual-weight").assertIsDisplayed()
        composeRule.onNodeWithText("Mark complete").assertIsDisplayed()
        composeRule.onNodeWithTag("skip-exercise").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-previous").assertIsDisplayed()
        composeRule.onNodeWithTag("finish-workout").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun strengthRoundShowsEveryExerciseAndKeepsResultsIndependentWhenRevisited() {
        val blockId = UUID.randomUUID()
        val first = strengthExercise("Pull-ups", 0)
        val second = strengthExercise("Weighted push-ups", 1)
        var screenStructure by mutableStateOf(
            workoutStructure(
                currentBlockId = blockId,
                currentExerciseId = first.id,
                blocks = listOf(WorkoutSessionBlock(blockId, WorkoutBlockType.SUPERSET, 0, 2, listOf(first, second))),
            ),
        )

        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = screenStructure,
                onGoHome = {},
                onSavePosition = { savedBlock, round, exerciseId ->
                    screenStructure = screenStructure.copy(
                        session = screenStructure.session.copy(
                            currentBlockId = savedBlock,
                            currentRoundNumber = round,
                            currentExerciseId = exerciseId,
                        ),
                    )
                },
                onRecordResult = { exerciseId, round, input ->
                    screenStructure = screenStructure.copy(
                        blocks = screenStructure.blocks.map { block ->
                            block.copy(exercises = block.exercises.map { exercise ->
                                if (exercise.id != exerciseId) exercise else {
                                    val previous = exercise.results.firstOrNull { it.roundNumber == round }
                                    val saved = SetResult(
                                        id = previous?.id ?: UUID.randomUUID(),
                                        sessionExerciseId = exercise.id,
                                        roundNumber = round,
                                        actualReps = input.actualReps,
                                        actualDurationSeconds = input.actualDurationSeconds,
                                        actualWeightKg = input.actualWeightKg,
                                        isCompleted = input.isCompleted,
                                        completedAt = input.completedAt,
                                        componentDurationsSeconds = input.componentDurationsSeconds,
                                        isSkipped = input.isSkipped,
                                    )
                                    exercise.copy(results = exercise.results.filterNot { it.roundNumber == round } + saved)
                                }
                            }) }
                    )
                },
                onMarkComplete = { exerciseId, round, input, _, _, _, onSaved ->
                    screenStructure = screenStructure.copy(blocks = screenStructure.blocks.map { block ->
                        block.copy(exercises = block.exercises.map { exercise ->
                            if (exercise.id != exerciseId) exercise else {
                                val previous = exercise.results.firstOrNull { it.roundNumber == round }
                                val completed = SetResult(
                                    id = previous?.id ?: UUID.randomUUID(),
                                    sessionExerciseId = exercise.id,
                                    roundNumber = round,
                                    actualReps = input.actualReps,
                                    actualDurationSeconds = input.actualDurationSeconds,
                                    actualWeightKg = input.actualWeightKg,
                                    isCompleted = true,
                                    completedAt = Instant.parse("2026-01-01T10:01:00Z"),
                                    componentDurationsSeconds = input.componentDurationsSeconds,
                                    isSkipped = false,
                                )
                                exercise.copy(results = exercise.results.filterNot { it.roundNumber == round } + completed)
                            }
                        })
                    })
                    onSaved()
                },
            )
        }

        composeRule.onNodeWithText("STRENGTH").assertIsDisplayed()
        composeRule.onNodeWithText("1 of 1").assertIsDisplayed()
        composeRule.onNodeWithTag("superset-round-selector").assertIsDisplayed()
        composeRule.onNodeWithText("R1").assertIsDisplayed()
        composeRule.onNodeWithText("Pull-ups").assertIsDisplayed()
        composeRule.onNodeWithText("Weighted push-ups").assertIsDisplayed()
        composeRule.onAllNodesWithTag("actual-reps").assertCountEquals(2)
        composeRule.onAllNodesWithTag("actual-weight").assertCountEquals(2)

        composeRule.onAllNodesWithTag("actual-reps")[0].performTextInput("8")
        composeRule.onAllNodesWithTag("actual-weight")[0].performTextInput("5")
        composeRule.onAllNodesWithTag("actual-reps")[1].performTextInput("12")
        composeRule.onAllNodesWithTag("actual-weight")[1].performTextInput("10")
        composeRule.onNodeWithTag("completion-status-${first.id}").assertTextContains("In progress")
        composeRule.onNodeWithTag("completion-status-${second.id}").assertTextContains("In progress")
        composeRule.onAllNodesWithText("Mark complete")[0].performClick()
        composeRule.onNodeWithTag("completion-status-${first.id}").assertTextContains("Completed")
        composeRule.onNodeWithTag("completion-status-${second.id}").assertTextContains("In progress")
        composeRule.onAllNodesWithText("Mark complete")[0].performClick()

        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(2, screenStructure.session.currentRoundNumber)
        composeRule.onNodeWithText("R2").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-previous").performClick()
        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(1, screenStructure.session.currentRoundNumber)
        composeRule.onNodeWithText("R1 ✓").assertIsDisplayed()
        composeRule.onAllNodesWithTag("actual-reps")[0].assertTextContains("8")
        composeRule.onAllNodesWithTag("actual-weight")[0].assertTextContains("5.0")
        composeRule.onAllNodesWithTag("actual-reps")[1].assertTextContains("12")
        composeRule.onAllNodesWithTag("actual-weight")[1].assertTextContains("10.0")
        composeRule.onNodeWithTag("completion-status-${first.id}").assertTextContains("Completed")
        composeRule.onNodeWithTag("completion-status-${second.id}").assertTextContains("Completed")
    }

    @Test
    fun contextualFinishIsAvailableAtFinalStrengthAndCardioStages() {
        val blockId = UUID.randomUUID()
        val exercise = strengthExercise("Bench press", 0)
        var finished = false
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = workoutStructure(
                    currentBlockId = blockId,
                    currentExerciseId = exercise.id,
                    blocks = listOf(WorkoutSessionBlock(blockId, WorkoutBlockType.SUPERSET, 0, 1, listOf(exercise))),
                ),
                onGoHome = {},
                onFinishWorkout = { finished = true },
            )
        }

        composeRule.onNodeWithTag("workout-next").assertDoesNotExist()
        composeRule.onNodeWithTag("finish-workout").assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.onNodeWithText("Workout ready to finish").assertIsDisplayed()
        composeRule.onNodeWithText("1 exercise round is incomplete", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Return to workout").performClick()
        assertTrue(!finished)

        composeRule.onNodeWithTag("optional-cardio").performClick()
        composeRule.onNodeWithText("CARDIO").assertIsDisplayed()
        composeRule.onNodeWithTag("cardio-section").assertIsDisplayed()
        composeRule.onNodeWithTag("finish-workout").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("workout-previous").performClick()
        composeRule.onNodeWithText("R1").assertIsDisplayed()
        composeRule.onNodeWithTag("finish-workout").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Workout ready to finish").assertIsDisplayed()
        composeRule.onNodeWithText("Finish workout").performClick()
        assertTrue(finished)
    }

    @Test
    fun previousAndNextTraverseWarmupExercisesAndSupersetRounds() {
        val warmupBlockId = UUID.randomUUID()
        val strengthBlockId = UUID.randomUUID()
        val secondStrengthBlockId = UUID.randomUUID()
        val warmupFirst = warmupExercise("Push-ups")
        val warmupSecond = warmupExercise("Squats")
        val strengthFirst = strengthExercise("Bench press", 0)
        val strengthSecond = strengthExercise("Row", 1)
        val nextSupersetExercise = strengthExercise("Deadlift", 0)
        var savedPosition: Triple<UUID?, Int, UUID?>? = null
        var changedCompletion = false
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = workoutStructure(
                    currentBlockId = warmupBlockId,
                    currentExerciseId = warmupFirst.id,
                    blocks = listOf(
                        WorkoutSessionBlock(warmupBlockId, WorkoutBlockType.WARMUP, 0, 1, listOf(warmupFirst, warmupSecond)),
                        WorkoutSessionBlock(strengthBlockId, WorkoutBlockType.SUPERSET, 1, 2, listOf(strengthFirst, strengthSecond)),
                        WorkoutSessionBlock(secondStrengthBlockId, WorkoutBlockType.SUPERSET, 2, 1, listOf(nextSupersetExercise)),
                    ),
                ),
                onGoHome = {},
                onSavePosition = { blockId, round, exerciseId -> savedPosition = Triple(blockId, round, exerciseId) },
                onRecordResult = { _, _, _ -> changedCompletion = true },
                onSkipExercise = { _, _ -> changedCompletion = true },
            )
        }

        composeRule.onNodeWithTag("workout-previous").assertIsNotEnabled()
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(warmupBlockId, 1, warmupSecond.id), savedPosition)
        composeRule.onNodeWithText("Exercise 2 of 2").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 1, strengthFirst.id), savedPosition)
        composeRule.onNodeWithText("1 of 2").assertIsDisplayed()
        composeRule.onNodeWithTag("superset-round-selector").assertIsDisplayed()
        composeRule.onNodeWithText("R1").assertIsDisplayed()
        composeRule.onNodeWithText("Bench press").assertIsDisplayed()
        composeRule.onNodeWithText("Row").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 1, strengthSecond.id), savedPosition)
        composeRule.onNodeWithText("R1").assertIsDisplayed()
        composeRule.onNodeWithText("Row").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 2, strengthFirst.id), savedPosition)
        composeRule.onNodeWithText("R2").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 2, strengthSecond.id), savedPosition)
        composeRule.onNodeWithText("R2").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(secondStrengthBlockId, 1, nextSupersetExercise.id), savedPosition)
        composeRule.onNodeWithText("2 of 2").assertIsDisplayed()
        composeRule.onNodeWithText("R1").assertIsDisplayed()
        composeRule.onNodeWithTag("finish-workout").assertIsDisplayed().assertIsEnabled()

        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(Triple(strengthBlockId, 2, strengthSecond.id), savedPosition)
        composeRule.onNodeWithText("R2").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(Triple(strengthBlockId, 2, strengthFirst.id), savedPosition)
        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(Triple(strengthBlockId, 1, strengthSecond.id), savedPosition)
        composeRule.onNodeWithText("R1").assertIsDisplayed()
        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(Triple(strengthBlockId, 1, strengthFirst.id), savedPosition)
        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(Triple(warmupBlockId, 1, warmupSecond.id), savedPosition)
        composeRule.onNodeWithText("Exercise 2 of 2").assertIsDisplayed()
        assertEquals(false, changedCompletion)
    }

    @Test
    fun warmupCanSkipAnExercise() {
        val exercise = warmupExercise("Jumping jacks")
        val blockId = UUID.randomUUID()
        var wasSkipped = false
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = workoutStructure(
                    currentBlockId = blockId,
                    currentExerciseId = exercise.id,
                    blocks = listOf(
                        WorkoutSessionBlock(
                            id = blockId,
                            type = WorkoutBlockType.WARMUP,
                            sortOrder = 0,
                            rounds = 1,
                            exercises = listOf(exercise),
                        ),
                    ),
                ),
                onGoHome = {},
                onSkipAndAdvance = { _, _, _, _, _, onSaved ->
                    wasSkipped = true
                    onSaved()
                },
            )
        }
        composeRule.onNodeWithTag("skip-exercise").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(wasSkipped)
    }

    private fun warmupExercise(name: String) = WorkoutSessionExercise(
        id = UUID.randomUUID(),
        name = name,
        categoryName = "Warm-up",
        tracksReps = true,
        tracksDuration = false,
        tracksWeight = false,
        sortOrder = 0,
        firstRound = 1,
        target = ExerciseTarget(reps = 10),
    )

    private fun strengthExercise(name: String, sortOrder: Int) = WorkoutSessionExercise(
        id = UUID.randomUUID(),
        name = name,
        categoryName = "Strength",
        tracksReps = true,
        tracksDuration = false,
        tracksWeight = true,
        sortOrder = sortOrder,
        firstRound = 1,
        target = ExerciseTarget(reps = 8, weightKg = 20.0),
    )


    private fun workoutStructure(
        currentBlockId: UUID,
        currentExerciseId: UUID,
        blocks: List<WorkoutSessionBlock>,
    ) = WorkoutSessionStructure(
        session = WorkoutSession(
            id = UUID.randomUUID(),
            templateId = null,
            templateCatalogVersion = null,
            name = "Test workout",
            status = SessionStatus.IN_PROGRESS,
            startedAt = Instant.parse("2026-01-01T10:00:00Z"),
            completedAt = null,
            notes = null,
            currentBlockId = currentBlockId,
            currentRoundNumber = 1,
            currentExerciseId = currentExerciseId,
        ),
        blocks = blocks,
    )

    private fun activeSession(id: UUID) = WorkoutSession(
        id = id,
        templateId = null,
        templateCatalogVersion = null,
        name = null,
        status = SessionStatus.IN_PROGRESS,
        startedAt = Instant.parse("2026-01-01T10:00:00Z"),
        completedAt = null,
        notes = null,
        currentBlockId = null,
        currentRoundNumber = 1,
    )
}
