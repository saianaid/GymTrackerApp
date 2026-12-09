package com.gymtracker.app.feature.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.ExerciseTarget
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
@Config(sdk = [35])
class WorkoutFlowScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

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
                currentBlockId = null,
                currentRoundNumber = 1,
            ),
            blocks = listOf(
                WorkoutSessionBlock(
                    id = UUID.randomUUID(),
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
            ActiveWorkoutScreen(structure = structure, onGoHome = { returnedHome = true })
        }

        composeRule.onNodeWithText("Blank workout").assertIsDisplayed()
        composeRule.onNodeWithText("In progress").assertIsDisplayed()
        composeRule.onNodeWithTag("section-${structure.blocks[0].id}").assertIsDisplayed()
        composeRule.onNodeWithText("Strength 1").assertIsDisplayed()
        composeRule.onNodeWithText("One round · complete exercises in order").assertIsDisplayed()
        composeRule.onNodeWithTag("section-${structure.blocks[1].id}").performClick()
        composeRule.onNodeWithText("Round 1 of 3").assertIsDisplayed()
        composeRule.onNodeWithTag("section-${structure.blocks[0].id}").performClick()
        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Leave this workout open?").assertIsDisplayed()
        composeRule.onNodeWithText("Go to Home").performClick()

        assertTrue(returnedHome)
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
            )
        }

        composeRule.onNodeWithTag("active-workout").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("active-workout").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("actual-reps").performTextInput("12")
        assertEquals(12, savedResult?.actualReps)
        composeRule.onNodeWithText("Mark complete").performClick()
        assertTrue(savedResult?.isCompleted == true)
        composeRule.onNodeWithText("Next").performClick()
        assertEquals(second.id, savedPosition)
    }

    @Test
    fun previousAndNextTraverseExercisesAndRoundsWithoutCompletingThem() {
        val warmupBlockId = UUID.randomUUID()
        val strengthBlockId = UUID.randomUUID()
        val warmupFirst = warmupExercise("Push-ups")
        val warmupSecond = warmupExercise("Squats")
        val strengthFirst = warmupExercise("Bench press")
        val strengthSecond = warmupExercise("Row")
        var savedPosition: Triple<UUID, Int, UUID?>? = null
        var changedCompletion = false
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = workoutStructure(
                    currentBlockId = warmupBlockId,
                    currentExerciseId = warmupFirst.id,
                    blocks = listOf(
                        WorkoutSessionBlock(
                            id = warmupBlockId,
                            type = WorkoutBlockType.WARMUP,
                            sortOrder = 0,
                            rounds = 1,
                            exercises = listOf(warmupFirst, warmupSecond),
                        ),
                        WorkoutSessionBlock(
                            id = strengthBlockId,
                            type = WorkoutBlockType.SUPERSET,
                            sortOrder = 1,
                            rounds = 2,
                            exercises = listOf(strengthFirst, strengthSecond),
                        ),
                    ),
                ),
                onGoHome = {},
                onSavePosition = { blockId, round, exerciseId ->
                    savedPosition = Triple(blockId, round, exerciseId)
                },
                onRecordResult = { _, _, _ -> changedCompletion = true },
                onSkipExercise = { _, _ -> changedCompletion = true },
            )
        }

        composeRule.onNodeWithTag("workout-previous").assertIsNotEnabled()
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(warmupBlockId, 1, warmupSecond.id), savedPosition)
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 1, strengthFirst.id), savedPosition)
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 1, strengthSecond.id), savedPosition)
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 2, strengthFirst.id), savedPosition)
        composeRule.onNodeWithTag("workout-next").performClick()
        assertEquals(Triple(strengthBlockId, 2, strengthSecond.id), savedPosition)
        composeRule.onNodeWithTag("workout-next").assertIsNotEnabled()

        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(Triple(strengthBlockId, 2, strengthFirst.id), savedPosition)
        composeRule.onNodeWithTag("workout-previous").performClick()
        assertEquals(Triple(strengthBlockId, 1, strengthSecond.id), savedPosition)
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
                onSkipExercise = { _, _ -> wasSkipped = true },
            )
        }
        composeRule.onNodeWithTag("active-workout").performTouchInput { swipeUp() }
        composeRule.onNodeWithText("Skip").performClick()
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
