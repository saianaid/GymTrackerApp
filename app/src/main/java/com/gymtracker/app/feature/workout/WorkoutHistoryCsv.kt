package com.gymtracker.app.feature.workout

import com.gymtracker.app.domain.model.WorkoutSessionStructure
import com.gymtracker.app.domain.model.CardioActivityType
import java.time.Instant
import java.util.UUID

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

    data class Preview(val workouts: List<ImportedWorkout>) {
        val exerciseRecords get() = workouts.sumOf { it.exercises.size }
        val cardioEntries get() = workouts.sumOf { it.cardio.size }
    }
    data class ImportedWorkout(
        val id: UUID, val name: String, val date: Instant, val durationSeconds: Int,
        val exercises: List<ImportedExercise>, val cardio: List<ImportedCardio>,
    )
    data class ImportedExercise(
        val id: UUID, val name: String, val category: String, val section: String, val supersetId: String?,
        val rowOrder: Int, val results: List<ImportedResult>,
    )
    data class ImportedResult(val round: Int, val reps: Int?, val weight: Double?, val holdSeconds: Int?, val components: Map<Int, Int>)
    data class ImportedCardio(val id: UUID, val activity: CardioActivityType, val seconds: Int, val distance: Double?, val heartRate: Int?, val rowOrder: Int)

    fun parse(csv: String): Preview {
        val rows = parseRows(csv)
        require(rows.isNotEmpty()) { "CSV file is empty." }
        val required = headers
        val header = rows.first().map { it.trim() }
        val indexes = required.associateWith { name -> header.indexOf(name) }
        val missing = required.filter { indexes[it] == -1 }
        require(missing.isEmpty()) { "Missing required CSV columns: ${missing.joinToString(", ")}" }
        val bySession = linkedMapOf<UUID, MutableWorkout>()
        rows.drop(1).forEachIndexed { index, cells ->
            if (cells.all(String::isBlank)) return@forEachIndexed
            require(cells.size == header.size) { "Malformed CSV row ${index + 2}: expected ${header.size} columns, found ${cells.size}." }
            fun value(name: String) = cells[indexes.getValue(name)].trim().ifEmpty { null }
            fun <T> parse(name: String, parser: (String) -> T): T? = value(name)?.let { raw ->
                try { parser(raw) } catch (_: Exception) { throw IllegalArgumentException("Invalid $name value on row ${index + 2}: $raw") }
            }
            val id = parse("session_id", UUID::fromString) ?: throw IllegalArgumentException("Missing session_id on row ${index + 2}.")
            val name = value("workout_name") ?: throw IllegalArgumentException("Missing workout_name on row ${index + 2}.")
            val date = parse("session_date", Instant::parse) ?: throw IllegalArgumentException("Missing session_date on row ${index + 2}.")
            val duration = parse("duration_seconds") { it.toInt() } ?: throw IllegalArgumentException("Missing duration_seconds on row ${index + 2}.")
            require(duration >= 0) { "duration_seconds cannot be negative on row ${index + 2}." }
            val workout = bySession.getOrPut(id) { MutableWorkout(id, name, date, duration) }
            require(workout.name == name && workout.date == date && workout.duration == duration) { "Conflicting workout metadata for session $id." }
            if (value("exercise_id") != null) {
                val exerciseId = parse("exercise_id", UUID::fromString)!!
                val exerciseName = value("exercise_name") ?: throw IllegalArgumentException("Missing exercise_name on row ${index + 2}.")
                val category = value("category") ?: ""
                val section = value("section") ?: throw IllegalArgumentException("Missing section on row ${index + 2}.")
                require(section == "WARMUP" || section == "SUPERSET") { "Invalid section on row ${index + 2}: $section" }
                val supersetId = value("superset_id")?.also { raw ->
                    try { UUID.fromString(raw) } catch (_: Exception) { throw IllegalArgumentException("Invalid superset_id on row ${index + 2}: $raw") }
                }
                val key = exerciseId to (supersetId ?: "")
                val exercise = workout.exercises.getOrPut(key) { MutableExercise(exerciseId, exerciseName, category, section, supersetId, index) }
                require(exercise.name == exerciseName && exercise.category == category && exercise.section == section) { "Conflicting exercise metadata on row ${index + 2}." }
                val round = parse("round") { it.toInt() }
                val reps = parse("repetitions") { it.toInt() }
                val weight = parse("external_weight_kg") { it.toDouble() }
                val hold = parse("hold_duration_seconds") { it.toInt() }
                require(listOfNotNull(round, reps, hold).all { it >= 0 } && (weight == null || weight >= 0.0)) { "Negative exercise value on row ${index + 2}." }
                val components = value("component_durations_seconds")?.split(';')?.associate { part ->
                    val bits = part.trim().split(':', limit = 2)
                    require(bits.size == 2) { "Malformed component_durations_seconds on row ${index + 2}." }
                    val position = bits[0].toIntOrNull()?.takeIf { it >= 0 } ?: throw IllegalArgumentException("Invalid component position on row ${index + 2}.")
                    val seconds = bits[1].toIntOrNull()?.takeIf { it >= 0 } ?: throw IllegalArgumentException("Invalid component duration on row ${index + 2}.")
                    position to seconds
                } ?: emptyMap()
                if (round != null) exercise.results += ImportedResult(round, reps, weight, hold, components)
            } else if (value("cardio_activity") != null) {
                val activityText = value("cardio_activity")!!
                val activity = CardioActivityType.entries.firstOrNull { it.displayName.equals(activityText, true) }
                    ?: throw IllegalArgumentException("Unknown cardio activity on row ${index + 2}: $activityText")
                val cardioId = parse("cardio_entry_id", UUID::fromString) ?: throw IllegalArgumentException("Missing cardio_entry_id on row ${index + 2}.")
                val seconds = parse("cardio_duration_seconds") { it.toInt() } ?: throw IllegalArgumentException("Missing cardio duration on row ${index + 2}.")
                require(seconds >= 0) { "Negative cardio duration on row ${index + 2}." }
                workout.cardio += ImportedCardio(cardioId, activity, seconds, parse("distance_meters") { it.toDouble() }, parse("heart_rate_bpm") { it.toInt() }, workout.cardio.size)
            } else throw IllegalArgumentException("Row ${index + 2} has neither an exercise nor a cardio entry.")
        }
        require(bySession.isNotEmpty()) { "CSV contains no workout records." }
        bySession.values.forEach { workout ->
            workout.exercises.values.forEach { exercise ->
                val rounds = exercise.results.map { it.round }
                require(rounds.distinct().size == rounds.size) { "Duplicate round for exercise ${exercise.name} in workout ${workout.name}." }
                if (exercise.section == "SUPERSET") require(!exercise.supersetId.isNullOrBlank()) { "Missing superset_id for ${exercise.name}." }
            }
        }
        return Preview(bySession.values.map { it.freeze() })
    }

    private data class MutableWorkout(val id: UUID, val name: String, val date: Instant, val duration: Int,
        val exercises: LinkedHashMap<Pair<UUID, String>, MutableExercise> = linkedMapOf(), val cardio: MutableList<ImportedCardio> = mutableListOf()) {
        fun freeze() = ImportedWorkout(id, name, date, duration, exercises.values.map { it.freeze() }, cardio.toList())
    }
    private data class MutableExercise(val id: UUID, val name: String, val category: String, val section: String,
        val supersetId: String?, val rowOrder: Int, val results: MutableList<ImportedResult> = mutableListOf()) {
        fun freeze() = ImportedExercise(id, name, category, section, supersetId, rowOrder, results.toList())
    }

    private fun parseRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false; var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (quoted) {
                if (ch == '"' && i + 1 < input.length && input[i + 1] == '"') { cell.append('"'); i++ }
                else if (ch == '"') quoted = false else cell.append(ch)
            } else when (ch) {
                '"' -> { require(cell.isEmpty()) { "Unexpected quote in CSV." }; quoted = true }
                ',' -> { row += cell.toString(); cell.setLength(0) }
                '\n' -> { row += cell.toString().removeSuffix("\r"); rows += row.toList(); row.clear(); cell.setLength(0) }
                else -> cell.append(ch)
            }
            i++
        }
        require(!quoted) { "CSV contains an unterminated quoted value." }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString().removeSuffix("\r"); rows += row }
        return rows
    }

    private fun Any?.csv(): String {
        val value = when (this) { null -> ""; is Instant -> toString(); else -> toString() }
        return if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
