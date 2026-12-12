package com.gymtracker.app.data.repository

import androidx.room.withTransaction
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.local.entity.SetResultEntity
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseCategory
import com.gymtracker.app.domain.model.ExerciseComponent
import com.gymtracker.app.domain.model.ExerciseMetricProfile
import com.gymtracker.app.domain.model.SetResult
import com.gymtracker.app.domain.model.PreviousPerformance
import com.gymtracker.app.domain.repository.ExerciseRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class RoomExerciseRepository @Inject constructor(
    private val database: AppDatabase,
) : ExerciseRepository {
    override fun observeCategories(): Flow<List<ExerciseCategory>> =
        database.categoryDao().observeAll().map { categories ->
            categories.map { category ->
                ExerciseCategory(
                    id = UUID.fromString(category.id),
                    name = category.name,
                    parentId = category.parentId?.let(UUID::fromString),
                    sortOrder = category.sortOrder,
                )
            }
        }

    override fun observeExercises(categoryId: UUID?): Flow<List<Exercise>> {
        val source = if (categoryId == null) {
            database.exerciseDao().observeAll()
        } else {
            database.exerciseDao().observeByCategory(categoryId.toString())
        }
        return source.map { exercises ->
            exercises.map { exercise ->
                Exercise(
                    id = UUID.fromString(exercise.id),
                    name = exercise.name,
                    categoryId = UUID.fromString(exercise.categoryId),
                    tracksReps = exercise.tracksReps,
                    tracksDuration = exercise.tracksDuration,
                    tracksWeight = exercise.tracksWeight,
                    durationOptional = exercise.durationOptional,
                    weightOptional = exercise.externalWeightOptional,
                    components = database.exerciseDao().getComponents(exercise.id).map { component ->
                        ExerciseComponent(
                            position = component.position,
                            name = component.name,
                            tracksDuration = component.supportsDuration,
                        )
                    },
                    metricProfile = ExerciseMetricProfile.fromStorage(exercise.metricProfile),
                )
            }
        }
    }

    override fun observePreviousPerformance(
        exerciseId: UUID,
        currentSessionId: UUID,
    ): Flow<PreviousPerformance?> {
        val sessionDao = database.workoutSessionDao()
        return combine(
            sessionDao.observePreviousPerformance(exerciseId.toString(), currentSessionId.toString()),
            sessionDao.observePreviousComponentPerformance(exerciseId.toString(), currentSessionId.toString()),
            sessionDao.observePreviousSessionStartedAt(exerciseId.toString(), currentSessionId.toString()),
        ) { results, components, sessionStartedAt ->
            val componentsByResult = components.groupBy { it.setResultId }
            if (sessionStartedAt == null) {
                null
            } else {
                PreviousPerformance(
                    sessionStartedAt = Instant.ofEpochMilli(sessionStartedAt),
                    results = results.map { result ->
                        result.toDomain(
                            componentsByResult[result.id].orEmpty().associate {
                                it.componentPosition to requireNotNull(it.actualDurationSeconds)
                            },
                        )
                    },
                )
            }
        }
    }
}

internal fun SetResultEntity.toDomain(componentDurations: Map<Int, Int> = emptyMap()) = SetResult(
    id = UUID.fromString(id),
    sessionExerciseId = UUID.fromString(sessionExerciseId),
    roundNumber = roundNumber,
    actualReps = actualReps,
    actualDurationSeconds = actualDurationSeconds,
    actualWeightKg = actualWeightKg,
    isCompleted = isCompleted,
    completedAt = completedAt?.let(Instant::ofEpochMilli),
    componentDurationsSeconds = componentDurations,
    isSkipped = isSkipped,
    actualExecutionVariant = actualExecutionVariant?.let { runCatching { com.gymtracker.app.domain.model.ExecutionVariant.valueOf(it) }.getOrNull() },
)
