package com.gymtracker.app.domain.repository

import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseCategory
import com.gymtracker.app.domain.model.SetResult
import com.gymtracker.app.domain.model.PreviousPerformance
import java.util.UUID
import kotlinx.coroutines.flow.Flow

interface ExerciseRepository {
    fun observeCategories(): Flow<List<ExerciseCategory>>

    fun observeExercises(categoryId: UUID? = null): Flow<List<Exercise>>

    fun observePreviousPerformance(
        exerciseId: UUID,
        currentSessionId: UUID,
    ): Flow<PreviousPerformance?>
}
