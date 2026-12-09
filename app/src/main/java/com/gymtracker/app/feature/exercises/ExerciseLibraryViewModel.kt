package com.gymtracker.app.feature.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseCategory
import com.gymtracker.app.domain.repository.ExerciseRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ExerciseLibraryUiState(
    val categories: List<ExerciseCategory> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val query: String = "",
    val selectedCategoryId: UUID? = null,
    val categoryPath: List<ExerciseCategory> = emptyList(),
    val childCategories: List<ExerciseCategory> = emptyList(),
    val exerciseResults: List<Exercise> = emptyList(),
    val isSearching: Boolean = false,
    val isLoading: Boolean = true,
)

@HiltViewModel
class ExerciseLibraryViewModel @Inject constructor(
    repository: ExerciseRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val selectedCategoryId = MutableStateFlow<UUID?>(null)

    val uiState: StateFlow<ExerciseLibraryUiState> = combine(
        repository.observeCategories(),
        repository.observeExercises(),
        query,
        selectedCategoryId,
    ) { categories, exercises, searchQuery, selectedId ->
        val categoriesById = categories.associateBy { it.id }
        val path = categoryPath(selectedId, categoriesById)
        val matchingCategoryIds = if (selectedId == null) {
            null
        } else {
            descendantCategoryIds(selectedId, categories)
        }
        val normalizedQuery = searchQuery.trim()
        val exerciseResults = exercises.filter { exercise ->
            val categoryMatches = matchingCategoryIds == null || exercise.categoryId in matchingCategoryIds
            val searchMatches = normalizedQuery.isBlank() ||
                exercise.name.contains(normalizedQuery, ignoreCase = true) ||
                categoryPath(exercise.categoryId, categoriesById)
                    .joinToString(" > ")
                    .contains(normalizedQuery, ignoreCase = true)
            categoryMatches && searchMatches
        }.sortedBy { it.name }

        ExerciseLibraryUiState(
            categories = categories,
            exercises = exercises,
            query = searchQuery,
            selectedCategoryId = selectedId,
            categoryPath = path,
            childCategories = if (normalizedQuery.isBlank()) {
                categories.filter { it.parentId == selectedId }.sortedBy { it.sortOrder }
            } else {
                emptyList()
            },
            exerciseResults = exerciseResults,
            isSearching = normalizedQuery.isNotBlank(),
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExerciseLibraryUiState(),
    )

    fun onSearchQueryChanged(value: String) {
        query.value = value
    }

    fun openCategory(categoryId: UUID) {
        selectedCategoryId.value = categoryId
    }

    fun showAllCategories() {
        selectedCategoryId.value = null
    }

    fun showParentCategory() {
        val current = selectedCategoryId.value ?: return
        selectedCategoryId.value = uiState.value.categories
            .firstOrNull { it.id == current }
            ?.parentId
    }
}

private fun categoryPath(
    categoryId: UUID?,
    categoriesById: Map<UUID, ExerciseCategory>,
): List<ExerciseCategory> {
    val path = mutableListOf<ExerciseCategory>()
    var category = categoryId?.let(categoriesById::get)
    while (category != null) {
        path += category
        category = category.parentId?.let(categoriesById::get)
    }
    return path.asReversed()
}

private fun descendantCategoryIds(
    rootId: UUID,
    categories: List<ExerciseCategory>,
): Set<UUID> {
    val result = mutableSetOf(rootId)
    var currentLevel = setOf(rootId)
    while (currentLevel.isNotEmpty()) {
        currentLevel = categories.asSequence()
            .filter { it.parentId in currentLevel && it.id !in result }
            .map { it.id }
            .toSet()
        result += currentLevel
    }
    return result
}
