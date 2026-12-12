package com.gymtracker.app.domain.usecase

import com.gymtracker.app.domain.model.ExerciseHoldMeasurement
import com.gymtracker.app.domain.model.ExerciseMetric
import com.gymtracker.app.domain.model.ExerciseMetricDefinitions
import com.gymtracker.app.domain.model.ExerciseMetricProfile
import com.gymtracker.app.domain.model.ExecutionVariant
import com.gymtracker.app.domain.model.ExerciseSessionMetrics
import com.gymtracker.app.domain.model.ExerciseSetHistoryRecord
import com.gymtracker.app.domain.model.PersonalRecordType
import java.time.Instant
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsCalculatorTest {
    @Test
    fun epleyEstimateUsesOnlyPositiveWeightedRepetitionSets() {
        assertEquals(116.6666667, EstimatedOneRepMax.calculate(100.0, 5)!!, 0.0001)
        assertNull(EstimatedOneRepMax.calculate(null, 5))
        assertNull(EstimatedOneRepMax.calculate(100.0, 0))
        assertNull(EstimatedOneRepMax.calculate(0.0, 5))
    }

    @Test
    fun exerciseHistoryCalculatesPerWorkoutVolumeAndKeepsProfilesSpecific() {
        val exerciseId = UUID.randomUUID()
        val sessionId = UUID.randomUUID()
        val one = setRow(sessionId, exerciseId, ExerciseMetricProfile.WEIGHTED_STRENGTH, 1, 5, 100.0)
        val two = setRow(sessionId, exerciseId, ExerciseMetricProfile.WEIGHTED_STRENGTH, 2, 10, 80.0)
        val weighted = AnalyticsCalculator.exerciseHistory(
            exerciseId, "Deadlift", ExerciseMetricProfile.WEIGHTED_STRENGTH, listOf(one, two),
        ).workouts.single()

        assertEquals(15, weighted.totalRepetitions)
        assertEquals(1300.0, weighted.externalLoadVolumeKgReps!!, 0.0)
        assertNull(weighted.addedWeightVolumeKgReps)
        assertEquals(116.6666667, weighted.bestSet!!.estimatedOneRepMaxKg!!, 0.0001)

        val bodyweightRows = listOf(
            setRow(sessionId, exerciseId, ExerciseMetricProfile.BODYWEIGHT_STRENGTH, 1, 12, 10.0),
            setRow(sessionId, exerciseId, ExerciseMetricProfile.BODYWEIGHT_STRENGTH, 2, 8, 10.0),
        )
        val bodyweight = AnalyticsCalculator.exerciseHistory(
            exerciseId, "Weighted Pull-up", ExerciseMetricProfile.BODYWEIGHT_STRENGTH, bodyweightRows,
        ).workouts.single()
        assertEquals(20, bodyweight.totalRepetitions)
        assertEquals(200.0, bodyweight.addedWeightVolumeKgReps!!, 0.0)
        assertNull(bodyweight.externalLoadVolumeKgReps)
        assertTrue(bodyweight.sets.all { it.estimatedOneRepMaxKg == null })
    }

    @Test
    fun isometricAndExplosiveDefinitionsDoNotReceiveIrrelevantMetrics() {
        assertTrue(ExerciseMetricDefinitions.supports(ExerciseMetricProfile.ISOMETRIC, ExerciseMetric.HOLD_DURATION))
        assertFalse(ExerciseMetricDefinitions.supports(ExerciseMetricProfile.ISOMETRIC, ExerciseMetric.ESTIMATED_ONE_REP_MAX))
        assertTrue(ExerciseMetricDefinitions.supports(ExerciseMetricProfile.EXPLOSIVE, ExerciseMetric.TOTAL_REPETITIONS))
        assertFalse(ExerciseMetricDefinitions.supports(ExerciseMetricProfile.EXPLOSIVE, ExerciseMetric.EXTERNAL_LOAD_VOLUME))

        val sessionId = UUID.randomUUID()
        val exerciseId = UUID.randomUUID()
        val plank = setRow(sessionId, exerciseId, ExerciseMetricProfile.ISOMETRIC, 1, null, null).copy(
            componentHolds = listOf(ExerciseHoldMeasurement(0, "Plank", 30), ExerciseHoldMeasurement(1, "Side plank", 25)),
        )
        val history = AnalyticsCalculator.exerciseHistory(exerciseId, "Plank sequence", ExerciseMetricProfile.ISOMETRIC, listOf(plank))
        assertEquals(55, history.workouts.single().sets.single().holdDurationSeconds)
        assertNull(history.workouts.single().totalRepetitions)
        assertNull(history.workouts.single().sets.single().estimatedOneRepMaxKg)
    }

    @Test
    fun tiedPersonalRecordsKeepTheEarliestSourceWorkoutAndOnlyApplicableKinds() {
        val exerciseId = UUID.randomUUID()
        val firstSession = UUID.randomUUID()
        val secondSession = UUID.randomUUID()
        val metrics = listOf(
            aggregate(exerciseId, firstSession, ExerciseMetricProfile.WEIGHTED_STRENGTH, Instant.parse("2026-01-01T10:00:00Z"), 50.0, 8, 1000.0),
            aggregate(exerciseId, secondSession, ExerciseMetricProfile.WEIGHTED_STRENGTH, Instant.parse("2026-01-02T10:00:00Z"), 50.0, 8, 1000.0),
        )
        val records = AnalyticsCalculator.personalRecords(metrics, mapOf(Triple(exerciseId, firstSession, null) to 63.3333333, Triple(exerciseId, secondSession, null) to 63.3333333))
        val weightRecord = records.single { it.type == PersonalRecordType.MAXIMUM_EXTERNAL_WEIGHT }
        assertEquals(firstSession, weightRecord.sessionId)
        assertEquals(Instant.parse("2026-01-01T10:00:00Z"), weightRecord.achievedAt)
        assertTrue(records.any { it.type == PersonalRecordType.ESTIMATED_ONE_REP_MAX })
        assertFalse(records.any { it.type == PersonalRecordType.LONGEST_HOLD })
    }

    @Test
    fun performanceAndRecordsRemainSeparatedByExecutionVariant() {
        val exerciseId = UUID.randomUUID()
        val sessionId = UUID.randomUUID()
        val regular = setRow(sessionId, exerciseId, ExerciseMetricProfile.BODYWEIGHT_STRENGTH, 1, 5, null)
            .copy(executionVariant = ExecutionVariant.REGULAR)
        val negative = setRow(sessionId, exerciseId, ExerciseMetricProfile.BODYWEIGHT_STRENGTH, 2, 9, null)
            .copy(executionVariant = ExecutionVariant.NEGATIVE)
        val history = AnalyticsCalculator.exerciseHistory(
            exerciseId, "Pull-ups", ExerciseMetricProfile.BODYWEIGHT_STRENGTH, listOf(regular, negative),
        )
        assertEquals(2, history.workouts.size)
        assertEquals(setOf(ExecutionVariant.REGULAR, ExecutionVariant.NEGATIVE), history.workouts.map { it.executionVariant }.toSet())
        assertEquals(setOf(5, 9), history.workouts.map { it.bestSet?.repetitions }.toSet())
        val records = AnalyticsCalculator.personalRecords(
            listOf(
                aggregate(exerciseId, sessionId, ExerciseMetricProfile.BODYWEIGHT_STRENGTH, regular.completedAt, null, 5, 0.0).copy(executionVariant = ExecutionVariant.REGULAR),
                aggregate(exerciseId, sessionId, ExerciseMetricProfile.BODYWEIGHT_STRENGTH, negative.completedAt, null, 9, 0.0).copy(executionVariant = ExecutionVariant.NEGATIVE),
            ),
            emptyMap(),
        )
        assertEquals(setOf(ExecutionVariant.REGULAR, ExecutionVariant.NEGATIVE), records.filter { it.type == PersonalRecordType.MAXIMUM_REPETITIONS_PER_SET }.map { it.executionVariant }.toSet())
    }

    private fun setRow(
        sessionId: UUID,
        exerciseId: UUID,
        profile: ExerciseMetricProfile,
        round: Int,
        reps: Int?,
        weight: Double?,
    ) = ExerciseSetHistoryRecord(
        sessionId = sessionId,
        workoutName = "Test",
        completedAt = Instant.parse("2026-01-01T10:00:00Z"),
        sessionExerciseId = UUID.nameUUIDFromBytes("$sessionId-$exerciseId".toByteArray()),
        exerciseId = exerciseId,
        exerciseName = "Test exercise",
        categoryName = "Test",
        profile = profile,
        roundNumber = round,
        repetitions = reps,
        externalWeightKg = weight,
        holdDurationSeconds = null,
        componentHolds = emptyList(),
    )

    private fun aggregate(
        exerciseId: UUID,
        sessionId: UUID,
        profile: ExerciseMetricProfile,
        date: Instant,
        weight: Double?,
        reps: Int,
        volume: Double,
    ) = ExerciseSessionMetrics(
        sessionId, "Test", date, exerciseId, "Exercise", profile,
        setCount = 2, totalRepetitions = reps, maximumRepetitions = reps,
        maximumExternalWeightKg = weight, externalLoadVolumeKgReps = volume,
        addedWeightVolumeKgReps = 0.0, maximumHoldSeconds = null,
    )
}
