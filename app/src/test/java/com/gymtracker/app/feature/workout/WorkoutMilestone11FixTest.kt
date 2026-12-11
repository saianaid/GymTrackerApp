package com.gymtracker.app.feature.workout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.SetResult
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.model.WorkoutSessionBlock
import com.gymtracker.app.domain.model.WorkoutSessionExercise
import com.gymtracker.app.domain.model.WorkoutSessionStructure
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
class WorkoutMilestone11FixTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun numericInputsPersistWhenNavigatingBetweenExercises() {
        val first = exercise("Press", 0, reps = true, weight = true)
        val second = exercise("Row", 1, reps = true)
        val block = WorkoutSessionBlock(UUID.randomUUID(), WorkoutBlockType.WARMUP, 0, 1, listOf(first, second))
        var structure by mutableStateOf(activeStructure(listOf(block), block.id, first.id))
        var savedInput: SetResultInput? = null
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = structure,
                onGoHome = {},
                onRecordResult = { id, round, input ->
                    savedInput = input
                    structure = structure.copy(blocks = structure.blocks.map { currentBlock ->
                        currentBlock.copy(exercises = currentBlock.exercises.map { currentExercise ->
                            if (currentExercise.id != id) currentExercise else currentExercise.copy(
                                results = currentExercise.results.filterNot { it.roundNumber == round } + SetResult(
                                    id = UUID.randomUUID(), sessionExerciseId = id, roundNumber = round,
                                    actualReps = input.actualReps, actualDurationSeconds = input.actualDurationSeconds,
                                    actualWeightKg = input.actualWeightKg, isCompleted = input.isCompleted,
                                    completedAt = input.completedAt, componentDurationsSeconds = input.componentDurationsSeconds,
                                    isSkipped = input.isSkipped,
                                ),
                            )
                        })
                    })
                },
            )
        }

        composeRule.onNodeWithTag("actual-reps").performTextInput("12")
        composeRule.onNodeWithTag("actual-weight").performTextInput("25.5")
        composeRule.onNodeWithTag("workout-next").performClick()
        composeRule.onNodeWithTag("workout-previous").performClick()

        composeRule.onNodeWithTag("actual-reps").assertIsDisplayed()
        composeRule.onNodeWithTag("actual-weight").assertIsDisplayed()
        assertEquals(12, savedInput?.actualReps)
        assertEquals(25.5, savedInput?.actualWeightKg)
    }

    @Test
    fun holdDurationInputIsRecorded() {
        val plank = exercise("Plank", 0, reps = false, duration = true)
        val block = WorkoutSessionBlock(UUID.randomUUID(), WorkoutBlockType.WARMUP, 0, 1, listOf(plank))
        var savedInput: SetResultInput? = null
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = activeStructure(listOf(block), block.id, plank.id),
                onGoHome = {}, onRecordResult = { _, _, result -> savedInput = result },
            )
        }
        composeRule.onNodeWithTag("actual-duration").performTextInput("45")
        assertEquals(45, savedInput?.actualDurationSeconds)
    }

    @Test
    fun headerFinishCanBeCancelledAndEarlyFinishKeepsRoundsIncomplete() {
        val first = exercise("Press", 0, reps = true)
        val second = exercise("Row", 1, reps = true)
        val block = WorkoutSessionBlock(UUID.randomUUID(), WorkoutBlockType.SUPERSET, 0, 1, listOf(first, second))
        val structure = activeStructure(listOf(block), block.id, first.id)
        var finishRequests = 0
        composeRule.setContent {
            ActiveWorkoutScreen(structure = structure, onGoHome = {}, onFinishWorkout = { finishRequests++ })
        }

        composeRule.onNodeWithTag("finish-workout-header").performClick()
        composeRule.onNodeWithText("Workout ready to finish").assertIsDisplayed()
        composeRule.onNodeWithText("2 exercise rounds are incomplete", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Return to workout").performClick()
        assertEquals(0, finishRequests)
        assertTrue(structure.blocks.flatMap { it.exercises }.all { it.results.isEmpty() })

        composeRule.onNodeWithTag("finish-workout-header").performClick()
        composeRule.onNodeWithText("Finish workout").performClick()
        assertEquals(1, finishRequests)
        assertTrue(structure.blocks.flatMap { it.exercises }.all { it.results.isEmpty() })
    }

    @Test
    fun finalExerciseStillShowsFinishAction() {
        val onlyExercise = exercise("Press", 0, reps = true)
        val block = WorkoutSessionBlock(UUID.randomUUID(), WorkoutBlockType.WARMUP, 0, 1, listOf(onlyExercise))
        var finishRequests = 0
        composeRule.setContent {
            ActiveWorkoutScreen(
                structure = activeStructure(listOf(block), block.id, onlyExercise.id),
                onGoHome = {}, onFinishWorkout = { finishRequests++ },
            )
        }
        composeRule.onNodeWithTag("finish-workout").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Workout ready to finish").assertIsDisplayed()
        composeRule.onNodeWithText("Finish workout").performClick()
        assertEquals(1, finishRequests)
    }

    @Test
    fun historyFiltersWorkoutAndExposesExportAndClearActions() {
        val workoutA = completedSession("Workout A", Instant.parse("2026-03-01T10:00:00Z"))
        val workoutB = completedSession("Workout B", Instant.parse("2026-03-02T10:00:00Z"))
        var exported: Set<UUID> = emptySet()
        var cleared = false
        composeRule.setContent {
            WorkoutHistoryScreen(
                sessions = listOf(workoutB, workoutA), structures = emptyMap(), onResume = {}, onBack = {},
                onExport = { exported = it }, onClear = { cleared = true },
            )
        }

        composeRule.onNodeWithText("Workout A").assertIsDisplayed()
        composeRule.onNodeWithText("Workout B").assertIsDisplayed()
        composeRule.onNodeWithTag("history-workout-filter").performClick()
        composeRule.onNodeWithTag("workout-filter-option-Workout B").performClick()
        composeRule.onAllNodesWithText("Workout A").assertCountEquals(0)
        composeRule.onAllNodesWithText("Workout B").assertCountEquals(2)
        composeRule.onNodeWithTag("history-export").performClick()
        assertEquals(setOf(workoutB.id), exported)

        composeRule.onNodeWithTag("history-clear").performClick()
        composeRule.onNodeWithText("Clear completed history?").assertIsDisplayed()
        composeRule.onNodeWithText("Clear permanently").performClick()
        assertTrue(cleared)
    }

    private fun exercise(name: String, order: Int, reps: Boolean, weight: Boolean = false, duration: Boolean = false) =
        WorkoutSessionExercise(
            id = UUID.randomUUID(), name = name, categoryName = "Test", tracksReps = reps,
            tracksDuration = duration, tracksWeight = weight, sortOrder = order, firstRound = 1,
            target = ExerciseTarget(reps = if (reps) 10 else null, weightKg = if (weight) 20.0 else null),
        )

    private fun activeStructure(blocks: List<WorkoutSessionBlock>, blockId: UUID, exerciseId: UUID) = WorkoutSessionStructure(
        session = WorkoutSession(
            id = UUID.randomUUID(), templateId = null, templateCatalogVersion = null, name = "Test workout",
            status = SessionStatus.IN_PROGRESS, startedAt = Instant.parse("2026-01-01T10:00:00Z"),
            completedAt = null, notes = null, currentBlockId = blockId, currentRoundNumber = 1,
            currentExerciseId = exerciseId,
        ),
        blocks = blocks,
    )

    private fun completedSession(name: String, date: Instant) = WorkoutSession(
        id = UUID.randomUUID(), templateId = null, templateCatalogVersion = null, name = name,
        status = SessionStatus.COMPLETED, startedAt = date.minusSeconds(1800), completedAt = date,
        notes = null, currentBlockId = null, currentRoundNumber = 1,
    )
}
