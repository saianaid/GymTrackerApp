package com.gymtracker.app.domain.usecase

import com.gymtracker.app.domain.model.ExerciseMetric
import com.gymtracker.app.domain.model.ExerciseMetricDefinitions
import com.gymtracker.app.domain.model.ExerciseMetricProfile
import com.gymtracker.app.domain.model.ExercisePerformanceHistory
import com.gymtracker.app.domain.model.ExerciseSessionMetrics
import com.gymtracker.app.domain.model.ExerciseSetHistoryRecord
import com.gymtracker.app.domain.model.ExerciseSetPerformance
import com.gymtracker.app.domain.model.ExerciseWorkoutPerformance
import com.gymtracker.app.domain.model.PersonalRecord
import com.gymtracker.app.domain.model.PersonalRecordType
import java.util.UUID

object EstimatedOneRepMax {
    const val EPLEY_DIVISOR = 30.0

    /** Epley estimate: external weight × (1 + repetitions / 30). This is an estimate, not a tested maximum. */
    fun calculate(externalWeightKg: Double?, repetitions: Int?): Double? {
        if (externalWeightKg == null || repetitions == null) return null
        if (!externalWeightKg.isFinite() || externalWeightKg <= 0.0 || repetitions <= 0) return null
        return externalWeightKg * (1.0 + repetitions / EPLEY_DIVISOR)
    }
}

object AnalyticsCalculator {
    fun exerciseHistory(
        exerciseId: UUID,
        exerciseName: String,
        profile: ExerciseMetricProfile,
        rows: List<ExerciseSetHistoryRecord>,
    ): ExercisePerformanceHistory {
        val sets = rows.groupBy { Triple(it.sessionId, it.sessionExerciseId, it.roundNumber) }
            .map { (_, componentRows) ->
                val row = componentRows.first()
                val componentHolds = componentRows.flatMap { it.componentHolds }.associate { it.position to it.durationSeconds }
                ExerciseSetPerformance(
                    sessionExerciseId = row.sessionExerciseId,
                    roundNumber = row.roundNumber,
                    repetitions = row.repetitions,
                    externalWeightKg = row.externalWeightKg,
                    holdDurationSeconds = row.holdDurationSeconds ?: componentHolds.values.sum().takeIf { it > 0 },
                    componentHoldsSeconds = componentHolds,
                    estimatedOneRepMaxKg = if (profile == ExerciseMetricProfile.WEIGHTED_STRENGTH) {
                        EstimatedOneRepMax.calculate(row.externalWeightKg, row.repetitions)
                    } else null,
                    executionVariant = row.executionVariant,
                )
            }
        val workouts = rows.groupBy { it.sessionId to it.executionVariant }.map { (sessionAndVariant, sessionRows) ->
            val sessionId = sessionAndVariant.first
            val variant = sessionAndVariant.second
            val orderedSets = sets.filter { set ->
                sessionRows.any { it.sessionExerciseId == set.sessionExerciseId && it.roundNumber == set.roundNumber && it.executionVariant == set.executionVariant }
            }.sortedWith(compareBy<ExerciseSetPerformance> { it.roundNumber }.thenBy { it.sessionExerciseId.toString() })
            val metrics = ExerciseMetricDefinitions.forProfile(profile)
            val repValues = orderedSets.mapNotNull { it.repetitions }
            val externalVolumes = orderedSets.mapNotNull { set ->
                if (set.externalWeightKg != null && set.repetitions != null) set.externalWeightKg * set.repetitions else null
            }
            ExerciseWorkoutPerformance(
                sessionId = sessionId,
                workoutName = sessionRows.first().workoutName,
                completedAt = sessionRows.first().completedAt,
                sets = orderedSets,
                totalRepetitions = if (ExerciseMetric.TOTAL_REPETITIONS in metrics) repValues.takeIf { it.isNotEmpty() }?.sum() else null,
                externalLoadVolumeKgReps = if (ExerciseMetric.EXTERNAL_LOAD_VOLUME in metrics) externalVolumes.takeIf { it.isNotEmpty() }?.sum() else null,
                addedWeightVolumeKgReps = if (ExerciseMetric.ADDED_WEIGHT_VOLUME in metrics) externalVolumes.takeIf { it.isNotEmpty() }?.sum() else null,
                bestSet = orderedSets.maxWithOrNull(compareBy<ExerciseSetPerformance> { bestSetScore(it, profile) }.thenBy { -it.roundNumber }),
                executionVariant = variant,
            )
        }.sortedBy { it.completedAt }
        return ExercisePerformanceHistory(exerciseId, exerciseName, profile, workouts)
    }

    fun bestEstimatedOneRepMaxBySession(rows: List<ExerciseSetHistoryRecord>): Map<Triple<UUID, UUID, com.gymtracker.app.domain.model.ExecutionVariant?>, Double> =
        rows.asSequence()
            .filter { it.profile == ExerciseMetricProfile.WEIGHTED_STRENGTH }
            .mapNotNull { row -> EstimatedOneRepMax.calculate(row.externalWeightKg, row.repetitions)?.let { Triple(row.exerciseId, row.sessionId, row.executionVariant) to it } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, values) -> values.maxOrNull() ?: 0.0 }

    fun personalRecords(
        aggregates: List<ExerciseSessionMetrics>,
        estimatedOneRepMaxByExerciseSession: Map<Triple<UUID, UUID, com.gymtracker.app.domain.model.ExecutionVariant?>, Double>,
    ): List<PersonalRecord> {
        val best = linkedMapOf<Triple<UUID, com.gymtracker.app.domain.model.ExecutionVariant?, PersonalRecordType>, PersonalRecord>()
        aggregates.forEach { row ->
            val metrics = ExerciseMetricDefinitions.forProfile(row.profile)
            val candidates = buildList {
                if (ExerciseMetric.EXTERNAL_WEIGHT in metrics) row.maximumExternalWeightKg?.takeIf { it > 0.0 }
                    ?.let { add(PersonalRecordType.MAXIMUM_EXTERNAL_WEIGHT to it) }
                if (ExerciseMetric.ADDED_WEIGHT in metrics) row.maximumExternalWeightKg?.takeIf { it > 0.0 }
                    ?.let { add(PersonalRecordType.MAXIMUM_ADDED_WEIGHT to it) }
                if (ExerciseMetric.REPETITIONS in metrics) row.maximumRepetitions?.takeIf { it > 0 }
                    ?.let { add(PersonalRecordType.MAXIMUM_REPETITIONS_PER_SET to it.toDouble()) }
                if (ExerciseMetric.TOTAL_REPETITIONS in metrics) row.totalRepetitions?.takeIf { it > 0 }
                    ?.let { add(PersonalRecordType.HIGHEST_TOTAL_REPETITIONS to it.toDouble()) }
                if (ExerciseMetric.EXTERNAL_LOAD_VOLUME in metrics) row.externalLoadVolumeKgReps?.takeIf { it > 0.0 }
                    ?.let { add(PersonalRecordType.HIGHEST_SESSION_VOLUME to it) }
                if (ExerciseMetric.HOLD_DURATION in metrics) row.maximumHoldSeconds?.takeIf { it > 0 }
                    ?.let { add(PersonalRecordType.LONGEST_HOLD to it.toDouble()) }
                if (ExerciseMetric.ESTIMATED_ONE_REP_MAX in metrics) {
                    estimatedOneRepMaxByExerciseSession[Triple(row.exerciseId, row.sessionId, row.executionVariant)]
                        ?.let { add(PersonalRecordType.ESTIMATED_ONE_REP_MAX to it) }
                }
            }
            candidates.forEach { (type, value) ->
                val key = Triple(row.exerciseId, row.executionVariant, type)
                val old = best[key]
                // Aggregates arrive oldest first. Keeping the first equal value makes ties deterministic.
                if (old == null || value > old.value) {
                    best[key] = PersonalRecord(
                        exerciseId = row.exerciseId,
                        exerciseName = row.exerciseName,
                        type = type,
                        value = value,
                        sessionId = row.sessionId,
                        workoutName = row.workoutName,
                        achievedAt = row.completedAt,
                        executionVariant = row.executionVariant,
                    )
                }
            }
        }
        return best.values.sortedWith(compareBy<PersonalRecord> { it.exerciseName }.thenBy { it.type.name })
    }

    private fun bestSetScore(set: ExerciseSetPerformance, profile: ExerciseMetricProfile): Double = when (profile) {
        ExerciseMetricProfile.WEIGHTED_STRENGTH -> set.estimatedOneRepMaxKg ?: 0.0
        ExerciseMetricProfile.ISOMETRIC -> set.holdDurationSeconds?.toDouble() ?: 0.0
        ExerciseMetricProfile.REP_AND_ISOMETRIC -> (set.repetitions ?: 0).toDouble()
        ExerciseMetricProfile.BODYWEIGHT_STRENGTH, ExerciseMetricProfile.EXPLOSIVE -> (set.repetitions ?: 0).toDouble()
        ExerciseMetricProfile.UNKNOWN -> 0.0
    }
}
