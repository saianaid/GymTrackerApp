package com.gymtracker.app.feature.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseLibraryScreen(
    state: ExerciseLibraryUiState,
    onSearchQueryChanged: (String) -> Unit,
    onCategorySelected: (ExerciseCategory) -> Unit,
    onBackToParent: () -> Unit,
    onExerciseSelected: ((Exercise) -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Exercise library") },
                navigationIcon = {
                    TextButton(onClick = onClose) {
                        Text("Back")
                    }
                },
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onSearchQueryChanged,
                label = { Text("Search exercises") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("exercise-search"),
            )

            if (state.categoryPath.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = onBackToParent) {
                        Text("‹")
                    }
                    Text(
                        text = state.categoryPath.joinToString(" › ") { it.name },
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }

            if (state.isLoading) {
                Text("Loading exercises", modifier = Modifier.padding(vertical = 16.dp))
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 8.dp)
                        .testTag("exercise-library-list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!state.isSearching) {
                        items(state.childCategories, key = { "category-${it.id}" }) { category ->
                            CategoryRow(category = category) { onCategorySelected(category) }
                        }
                    }
                    if (state.exerciseResults.isEmpty() && (state.isSearching || state.childCategories.isEmpty())) {
                        item {
                            Text(
                                text = if (state.isSearching) "No exercises found" else "No exercises in this category",
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    }
                    items(state.exerciseResults, key = { "exercise-${it.id}" }) { exercise ->
                        ExerciseRow(
                            exercise = exercise,
                            categoryPath = state.categories.pathFor(exercise.categoryId),
                            onSelected = onExerciseSelected?.let { callback -> { callback(exercise) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    category: ExerciseCategory,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Category ${category.name}" },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Text(
            text = category.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun ExerciseRow(
    exercise: Exercise,
    categoryPath: String,
    onSelected: (() -> Unit)?,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onSelected != null) Modifier.clickable(onClick = onSelected) else Modifier)
            .semantics { contentDescription = "Exercise ${exercise.name}" },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(exercise.name, style = MaterialTheme.typography.titleMedium)
            Text(categoryPath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(measurementSummary(exercise), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (exercise.components.isNotEmpty()) {
                Text(
                    text = exercise.components.joinToString(", ") { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onSelected != null) {
                Button(onClick = onSelected) {
                    Text("Add to workout")
                }
            }
        }
    }
}

internal fun measurementSummary(exercise: Exercise): String = buildList {
    if (exercise.tracksReps) add("Repetitions")
    if (exercise.tracksDuration) add(if (exercise.durationOptional) "Duration (optional)" else "Duration")
    if (exercise.tracksWeight) add(if (exercise.weightOptional) "External weight (optional)" else "External weight")
}.joinToString(" · ")

private fun List<ExerciseCategory>.pathFor(categoryId: java.util.UUID): String {
    val categoriesById = associateBy { it.id }
    val path = mutableListOf<String>()
    var current = categoriesById[categoryId]
    while (current != null) {
        path += current.name
        current = current.parentId?.let(categoriesById::get)
    }
    return path.asReversed().joinToString(" > ")
}
