package com.gymtracker.app.feature.exercises

import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseCategory
import com.gymtracker.app.domain.model.PreviousPerformance
import com.gymtracker.app.domain.repository.ExerciseRepository
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseLibraryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeExerciseRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateExposesRootCategoriesAndAllExercises() = runTest(dispatcher) {
        val viewModel = ExerciseLibraryViewModel(repository)
        val collection = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("Upper body", "Core and hip flexors"), state.childCategories.map { it.name })
        assertEquals(3, state.exerciseResults.size)
        assertTrue(!state.isLoading)
        collection.cancel()
    }

    @Test
    fun categoryNavigationShowsNestedCategoriesAndScopesExercises() = runTest(dispatcher) {
        val viewModel = ExerciseLibraryViewModel(repository)
        val collection = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.openCategory(FakeExerciseRepository.upperBodyId)
        advanceUntilIdle()
        assertEquals(
            listOf("Pull", "Push", "Shoulder isolation"),
            viewModel.uiState.value.childCategories.map { it.name },
        )

        viewModel.openCategory(FakeExerciseRepository.pullId)
        advanceUntilIdle()
        assertEquals(listOf("Vertical", "Horizontal"), viewModel.uiState.value.childCategories.map { it.name })

        viewModel.openCategory(FakeExerciseRepository.verticalPullId)
        advanceUntilIdle()
        assertEquals(listOf("Pull-ups"), viewModel.uiState.value.exerciseResults.map { it.name })
        assertEquals(listOf("Upper body", "Pull", "Vertical"), viewModel.uiState.value.categoryPath.map { it.name })
        collection.cancel()
    }

    @Test
    fun searchMatchesExerciseNamesAndCategoryNamesCaseInsensitively() = runTest(dispatcher) {
        val viewModel = ExerciseLibraryViewModel(repository)
        val collection = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("PLANK")
        advanceUntilIdle()
        assertEquals(listOf("Plank sequence"), viewModel.uiState.value.exerciseResults.map { it.name })

        viewModel.onSearchQueryChanged("shoulder isolation")
        advanceUntilIdle()
        assertEquals(listOf("Lateral raises"), viewModel.uiState.value.exerciseResults.map { it.name })
        collection.cancel()
    }

    @Test
    fun categorySelectionPublishesChangesFromRepository() = runTest(dispatcher) {
        val viewModel = ExerciseLibraryViewModel(repository)
        val collection = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        repository.exercises.value = repository.exercises.value + FakeExerciseRepository.weightedPushUp
        advanceUntilIdle()

        assertTrue(viewModel.uiState.first { it.exercises.size == 4 }.exercises.any { it.name == "Weighted push-ups" })
        collection.cancel()
    }
}

private class FakeExerciseRepository : ExerciseRepository {
    val categories = MutableStateFlow(
        listOf(
            ExerciseCategory(upperBodyId, "Upper body", null, 0),
            ExerciseCategory(pullId, "Pull", upperBodyId, 0),
            ExerciseCategory(verticalPullId, "Vertical", pullId, 0),
            ExerciseCategory(horizontalPullId, "Horizontal", pullId, 1),
            ExerciseCategory(pushId, "Push", upperBodyId, 1),
            ExerciseCategory(coreId, "Core and hip flexors", null, 1),
            ExerciseCategory(stabilityId, "Core stability", coreId, 0),
            ExerciseCategory(shoulderId, "Shoulder isolation", upperBodyId, 2),
        ),
    )
    val exercises = MutableStateFlow(
        listOf(
            pullUps,
            planks,
            lateralRaises,
        ),
    )

    override fun observeCategories(): Flow<List<ExerciseCategory>> = categories

    override fun observeExercises(categoryId: UUID?): Flow<List<Exercise>> = exercises

    override fun observePreviousPerformance(
        exerciseId: UUID,
        currentSessionId: UUID,
    ): Flow<PreviousPerformance?> = MutableStateFlow(null)

    companion object {
        val upperBodyId = UUID.randomUUID()
        val pullId = UUID.randomUUID()
        val verticalPullId = UUID.randomUUID()
        val horizontalPullId = UUID.randomUUID()
        val pushId = UUID.randomUUID()
        val coreId = UUID.randomUUID()
        val stabilityId = UUID.randomUUID()
        val shoulderId = UUID.randomUUID()

        val pullUps = Exercise(
            id = UUID.randomUUID(),
            name = "Pull-ups",
            categoryId = verticalPullId,
            tracksReps = true,
            tracksDuration = false,
            tracksWeight = true,
            durationOptional = false,
            weightOptional = true,
            components = emptyList(),
        )
        val planks = Exercise(
            id = UUID.randomUUID(),
            name = "Plank sequence",
            categoryId = stabilityId,
            tracksReps = false,
            tracksDuration = true,
            tracksWeight = false,
            durationOptional = false,
            weightOptional = false,
            components = emptyList(),
        )
        val lateralRaises = Exercise(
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
        val weightedPushUp = Exercise(
            id = UUID.randomUUID(),
            name = "Weighted push-ups",
            categoryId = UUID.randomUUID(),
            tracksReps = true,
            tracksDuration = false,
            tracksWeight = true,
            durationOptional = false,
            weightOptional = false,
            components = emptyList(),
        )
    }
}
