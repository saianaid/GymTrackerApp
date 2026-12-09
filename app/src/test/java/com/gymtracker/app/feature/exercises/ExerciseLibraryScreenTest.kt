package com.gymtracker.app.feature.exercises

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.mutableStateOf
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseCategory
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExerciseLibraryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun browsesNestedCategoriesAndSelectsAnExerciseForTheWorkout() {
        val currentState = mutableStateOf(initialState())
        var selectedExercise: Exercise? = null
        composeRule.setContent {
            ExerciseLibraryScreen(
                state = currentState.value,
                onSearchQueryChanged = {},
                onCategorySelected = { category ->
                    currentState.value = currentState.value.copy(
                        selectedCategoryId = category.id,
                        categoryPath = categoryPath(category),
                        childCategories = fixtureCategories.filter { it.parentId == category.id },
                        exerciseResults = fixtureExercises.filter { exercise ->
                            categoryPath(exercise.categoryId).any { it.id == category.id } ||
                                exercise.categoryId == category.id
                        },
                    )
                },
                onBackToParent = {},
                onExerciseSelected = { selectedExercise = it },
                onClose = {},
            )
        }

        composeRule.onNodeWithText("Upper body").performClick()
        composeRule.onNodeWithText("Pull").performClick()
        composeRule.onNodeWithText("Vertical").performClick()
        composeRule.onNodeWithText("Pull-ups").assertIsDisplayed()
        composeRule.onNodeWithText("Repetitions · External weight (optional)").assertIsDisplayed()
        composeRule.onAllNodesWithText("Add to workout").get(0).performClick()

        assertEquals("Pull-ups", selectedExercise?.name)
    }

    @Test
    fun displaysCompositeExerciseComponentsAndDoesNotShowAddActionWithoutAWorkflow() {
        composeRule.setContent {
            ExerciseLibraryScreen(
                state = initialState().copy(exerciseResults = listOf(plankExercise)),
                onSearchQueryChanged = {},
                onCategorySelected = {},
                onBackToParent = {},
                onExerciseSelected = null,
                onClose = {},
            )
        }

        composeRule.onNodeWithText("Standard plank, Side plank 1, Side plank 2, Inverted plank, Boat, Superman")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Duration").assertIsDisplayed()
        composeRule.onAllNodesWithText("Add to workout").assertCountEquals(0)
    }

    private fun initialState() = ExerciseLibraryUiState(
        categories = fixtureCategories,
        exercises = listOf(pullUps, lateralRaises, plankExercise),
        childCategories = fixtureCategories.filter { it.parentId == null },
        exerciseResults = listOf(pullUps, lateralRaises, plankExercise),
        isLoading = false,
    )

    private fun categoryPath(category: ExerciseCategory): List<ExerciseCategory> {
        val byId = fixtureCategories.associateBy { it.id }
        val reversed = mutableListOf(category)
        var parent = category.parentId?.let(byId::get)
        while (parent != null) {
            reversed += parent
            parent = parent.parentId?.let(byId::get)
        }
        return reversed.reversed()
    }

    private fun categoryPath(categoryId: UUID): List<ExerciseCategory> {
        val category = fixtureCategories.first { it.id == categoryId }
        return categoryPath(category)
    }

    private val fixtureExercises get() = listOf(pullUps, lateralRaises, plankExercise)

    companion object {
        private val upperBodyId = UUID.randomUUID()
        private val pullId = UUID.randomUUID()
        private val verticalId = UUID.randomUUID()
        private val horizontalId = UUID.randomUUID()
        private val shoulderId = UUID.randomUUID()
        private val coreId = UUID.randomUUID()
        private val stabilityId = UUID.randomUUID()
        private val fixtureCategories = listOf(
            ExerciseCategory(upperBodyId, "Upper body", null, 0),
            ExerciseCategory(pullId, "Pull", upperBodyId, 0),
            ExerciseCategory(verticalId, "Vertical", pullId, 0),
            ExerciseCategory(horizontalId, "Horizontal", pullId, 1),
            ExerciseCategory(shoulderId, "Shoulder isolation", upperBodyId, 2),
            ExerciseCategory(coreId, "Core and hip flexors", null, 1),
            ExerciseCategory(stabilityId, "Core stability", coreId, 0),
        )
        private val pullUps = Exercise(
            id = UUID.randomUUID(),
            name = "Pull-ups",
            categoryId = verticalId,
            tracksReps = true,
            tracksDuration = false,
            tracksWeight = true,
            durationOptional = false,
            weightOptional = true,
            components = emptyList(),
        )
        private val lateralRaises = Exercise(
            id = UUID.randomUUID(),
            name = "Lateral raises",
            categoryId = shoulderId,
            tracksReps = true,
            tracksDuration = false,
            tracksWeight = true,
            durationOptional = false,
            weightOptional = false,
            components = emptyList(),
        )
        private val plankExercise = Exercise(
            id = UUID.randomUUID(),
            name = "Plank sequence",
            categoryId = stabilityId,
            tracksReps = false,
            tracksDuration = true,
            tracksWeight = false,
            durationOptional = false,
            weightOptional = false,
            components = listOf(
                "Standard plank",
                "Side plank 1",
                "Side plank 2",
                "Inverted plank",
                "Boat",
                "Superman",
            ).mapIndexed { index, name ->
                com.gymtracker.app.domain.model.ExerciseComponent(index, name, true)
            },
        )
    }
}
