package com.gymtracker.app.feature.workout

import androidx.room.withTransaction
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.local.entity.CardioEntryEntity
import com.gymtracker.app.data.local.entity.SessionBlockEntity
import com.gymtracker.app.data.local.entity.SessionExerciseComponentEntity
import com.gymtracker.app.data.local.entity.SessionExerciseEntity
import com.gymtracker.app.data.local.entity.SetResultComponentEntity
import com.gymtracker.app.data.local.entity.SetResultEntity
import com.gymtracker.app.data.local.entity.WorkoutSessionEntity
import com.gymtracker.app.domain.model.SessionStatus
import java.util.UUID
import javax.inject.Inject

class WorkoutHistoryCsvImporter @Inject constructor(private val database: AppDatabase) {
    suspend fun import(preview: WorkoutHistoryCsv.Preview): ImportResult = database.withTransaction {
        val dao = database.workoutSessionDao()
        val skipped = preview.workouts.filter { dao.getById(it.id.toString()) != null }.map { it.id }.toSet()
        val imported = preview.workouts.filterNot { it.id in skipped }
        imported.forEach { workout ->
            val sessionId = workout.id.toString()
            val exercises = workout.exercises.sortedBy { it.rowOrder }
            val groupedBlocks = linkedMapOf<Pair<String, String>, MutableList<WorkoutHistoryCsv.ImportedExercise>>()
            exercises.forEach { exercise ->
                val key = exercise.section to (if (exercise.section == "SUPERSET") exercise.supersetId!! else "")
                groupedBlocks.getOrPut(key) { mutableListOf() } += exercise
            }
            val blocks = groupedBlocks.entries.mapIndexed { blockOrder, (key, blockExercises) ->
                SessionBlockEntity(
                    id = if (key.first == "SUPERSET") key.second else UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    type = key.first,
                    sortOrder = blockOrder,
                    rounds = if (key.first == "WARMUP") 1 else blockExercises.flatMap { it.results }.maxOfOrNull { it.round } ?: 1,
                )
            }
            val completedAt = workout.date.toEpochMilli()
            val session = WorkoutSessionEntity(
                id = sessionId, templateId = null, templateCatalogVersion = null, name = workout.name,
                status = SessionStatus.COMPLETED.name, startedAt = completedAt - workout.durationSeconds * 1000L,
                completedAt = completedAt, notes = null, currentBlockId = null, currentRoundNumber = 1,
            )
            dao.insertSession(session)
            dao.insertBlocks(blocks)
            val snapshotRows = mutableListOf<SessionExerciseEntity>()
            val componentSnapshots = mutableListOf<SessionExerciseComponentEntity>()
            val results = mutableListOf<SetResultEntity>()
            val resultComponents = mutableListOf<SetResultComponentEntity>()
            blocks.forEach { block ->
                val key = block.type to if (block.type == "SUPERSET") block.id else ""
                val blockExercises = groupedBlocks[key].orEmpty()
                blockExercises.forEachIndexed { order, exercise ->
                    val exerciseRowId = UUID.randomUUID().toString()
                    val allResults = exercise.results.sortedBy { it.round }
                    val profile = when {
                        allResults.any { it.holdSeconds != null || it.components.isNotEmpty() } -> "ISOMETRIC"
                        allResults.any { it.weight != null } -> "WEIGHTED_STRENGTH"
                        else -> "BODYWEIGHT_STRENGTH"
                    }
                    snapshotRows += SessionExerciseEntity(
                        id = exerciseRowId, blockId = block.id, exerciseId = exercise.id.toString(),
                        exerciseNameSnapshot = exercise.name, categoryNameSnapshot = exercise.category,
                        tracksReps = allResults.any { it.reps != null }, tracksDuration = allResults.any { it.holdSeconds != null || it.components.isNotEmpty() },
                        tracksWeight = allResults.any { it.weight != null }, sortOrder = order,
                        firstRound = allResults.minOfOrNull { it.round } ?: 1, isActive = true, metricProfile = profile,
                    )
                    val maxComponent = allResults.flatMap { it.components.keys }.maxOrNull()
                    if (maxComponent != null) (0..maxComponent).forEach { position ->
                        componentSnapshots += SessionExerciseComponentEntity(exerciseRowId, position, "Component ${position + 1}")
                    }
                    allResults.forEach { result ->
                        val resultId = UUID.randomUUID().toString()
                        val hasData = result.reps != null || result.weight != null || result.holdSeconds != null || result.components.isNotEmpty()
                        results += SetResultEntity(resultId, exerciseRowId, result.round, result.reps, result.holdSeconds, result.weight,
                            isCompleted = hasData, completedAt = if (hasData) completedAt else null)
                        result.components.forEach { (position, seconds) ->
                            resultComponents += SetResultComponentEntity(resultId, exerciseRowId, position, seconds)
                        }
                    }
                }
            }
            if (snapshotRows.isNotEmpty()) dao.insertExercises(snapshotRows)
            if (componentSnapshots.isNotEmpty()) dao.insertComponents(componentSnapshots)
            if (results.isNotEmpty()) dao.insertResults(results)
            if (resultComponents.isNotEmpty()) dao.insertResultComponents(resultComponents)
            val cardioRows = workout.cardio.mapIndexed { index, entry ->
                CardioEntryEntity(entry.id.toString(), sessionId, entry.activity.name, entry.seconds, index, entry.distance, entry.heartRate)
            }
            if (cardioRows.isNotEmpty()) dao.insertCardio(cardioRows)
        }
        ImportResult(imported.size, skipped.size)
    }
}

data class ImportResult(val imported: Int, val skipped: Int)
