package com.gymtracker.app.feature.workout

import com.gymtracker.app.domain.model.WorkoutSessionStructure
import java.time.Instant

object WorkoutHistoryCsv {
    private val headers = listOf(
        "session_id", "workout_name", "session_date", "duration_seconds", "exercise_id", "exercise_name",
        "category", "section", "superset_id", "round", "repetitions", "external_weight_kg",
        "hold_duration_seconds", "component_durations_seconds", "cardio_activity", "cardio_duration_seconds",
        "distance_meters", "heart_rate_bpm", "cardio_entry_id",
    )

    fun render(structures: List<WorkoutSessionStructure>): String = buildString {
        appendLine(headers.joinToString(",") { it.csv() })
        structures.forEach { structure ->
            val session = structure.session
            val duration = session.completedAt?.let { (it.toEpochMilli() - session.startedAt.toEpochMilli()).coerceAtLeast(0) / 1000 }
            structure.blocks.sortedBy { it.sortOrder }.forEach { block ->
                block.exercises.sortedBy { it.sortOrder }.forEach { exercise ->
                    val results = exercise.results.sortedBy { it.roundNumber }.ifEmpty { listOf(null) }
                    results.forEach { result ->
                        appendLine(listOf(
                            session.id.toString(), session.name ?: "Blank workout", session.completedAt?.toString() ?: session.startedAt.toString(), duration,
                            exercise.exerciseId.toString(), exercise.name, exercise.categoryName, block.type.name,
                            if (block.type.name == "SUPERSET") block.id.toString() else null,
                            result?.roundNumber, result?.actualReps, result?.actualWeightKg, result?.actualDurationSeconds,
                            result?.componentDurationsSeconds?.toSortedMap()?.entries?.joinToString("; ") { "${it.key}:${it.value}" },
                            null, null, null, null, null,
                        ).joinToString(",") { it.csv() })
                    }
                }
            }
            structure.cardioEntries.sortedBy { it.sortOrder }.forEach { entry ->
                appendLine(listOf(session.id.toString(), session.name ?: "Blank workout", session.completedAt?.toString() ?: session.startedAt.toString(), duration,
                    null, null, null, null, null, null, null, null, null, null, entry.activityType.displayName, entry.durationSeconds, null, null, entry.id)
                    .joinToString(",") { it.csv() })
            }
        }
    }

    private fun Any?.csv(): String {
        val value = when (this) { null -> ""; is Instant -> toString(); else -> toString() }
        return if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
