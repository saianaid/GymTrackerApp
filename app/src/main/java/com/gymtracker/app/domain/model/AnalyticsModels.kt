package com.gymtracker.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

enum class ExerciseMetricProfile {
    WEIGHTED_STRENGTH,
    BODYWEIGHT_STRENGTH,
    ISOMETRIC,
    EXPLOSIVE,
    REP_AND_ISOMETRIC,
    UNKNOWN;

    companion object {
        fun fromStorage(value: String): ExerciseMetricProfile = entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

enum class ExerciseMetric {
    EXTERNAL_WEIGHT, REPETITIONS, SETS, TOTAL_REPETITIONS, EXTERNAL_LOAD_VOLUME,
    ADDED_WEIGHT, ADDED_WEIGHT_VOLUME, ESTIMATED_ONE_REP_MAX, HOLD_DURATION,
}

object ExerciseMetricDefinitions {
    private val byProfile = mapOf(
        ExerciseMetricProfile.WEIGHTED_STRENGTH to setOf(
            ExerciseMetric.EXTERNAL_WEIGHT, ExerciseMetric.REPETITIONS, ExerciseMetric.SETS,
            ExerciseMetric.TOTAL_REPETITIONS, ExerciseMetric.EXTERNAL_LOAD_VOLUME,
            ExerciseMetric.ESTIMATED_ONE_REP_MAX,
        ),
        ExerciseMetricProfile.BODYWEIGHT_STRENGTH to setOf(
            ExerciseMetric.REPETITIONS, ExerciseMetric.SETS, ExerciseMetric.TOTAL_REPETITIONS,
            ExerciseMetric.ADDED_WEIGHT, ExerciseMetric.ADDED_WEIGHT_VOLUME,
        ),
        ExerciseMetricProfile.ISOMETRIC to setOf(ExerciseMetric.HOLD_DURATION),
        ExerciseMetricProfile.EXPLOSIVE to setOf(
            ExerciseMetric.REPETITIONS, ExerciseMetric.SETS, ExerciseMetric.TOTAL_REPETITIONS,
        ),
        ExerciseMetricProfile.REP_AND_ISOMETRIC to setOf(
            ExerciseMetric.REPETITIONS, ExerciseMetric.SETS, ExerciseMetric.TOTAL_REPETITIONS,
            ExerciseMetric.HOLD_DURATION,
        ),
        ExerciseMetricProfile.UNKNOWN to emptySet(),
    )

    fun forProfile(profile: ExerciseMetricProfile): Set<ExerciseMetric> = byProfile.getValue(profile)
    fun supports(profile: ExerciseMetricProfile, metric: ExerciseMetric): Boolean = metric in forProfile(profile)
}

data class AnalyticsDateRange(val start: LocalDate? = null, val endExclusive: LocalDate? = null) {
    init { require(start == null || endExclusive == null || start < endExclusive) }

    fun bounds(zone: ZoneId): Pair<Long?, Long?> =
        start?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() to
            endExclusive?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()

    fun contains(date: LocalDate): Boolean = (start == null || date >= start) && (endExclusive == null || date < endExclusive)

    companion object {
        fun allTime() = AnalyticsDateRange()
        fun weekContaining(date: LocalDate) = AnalyticsDateRange(date.with(java.time.DayOfWeek.MONDAY), date.with(java.time.DayOfWeek.MONDAY).plusWeeks(1))
        fun monthContaining(date: LocalDate) = AnalyticsDateRange(date.withDayOfMonth(1), date.withDayOfMonth(1).plusMonths(1))
        fun yearContaining(date: LocalDate) = AnalyticsDateRange(date.withDayOfYear(1), date.withDayOfYear(1).plusYears(1))
        fun dates(start: LocalDate, endInclusive: LocalDate) = AnalyticsDateRange(start, endInclusive.plusDays(1))
    }
}

enum class PersonalRecordType {
    MAXIMUM_EXTERNAL_WEIGHT, MAXIMUM_REPETITIONS_PER_SET, ESTIMATED_ONE_REP_MAX,
    HIGHEST_SESSION_VOLUME, HIGHEST_TOTAL_REPETITIONS, MAXIMUM_ADDED_WEIGHT, LONGEST_HOLD,
}

data class PersonalRecord(
    val exerciseId: UUID,
    val exerciseName: String,
    val type: PersonalRecordType,
    val value: Double,
    val sessionId: UUID,
    val workoutName: String?,
    val achievedAt: Instant,
    val executionVariant: ExecutionVariant? = null,
)

data class ExerciseSetPerformance(
    val sessionExerciseId: UUID,
    val roundNumber: Int,
    val repetitions: Int?,
    val externalWeightKg: Double?,
    val holdDurationSeconds: Int?,
    val componentHoldsSeconds: Map<Int, Int>,
    val estimatedOneRepMaxKg: Double?,
    val executionVariant: ExecutionVariant? = null,
)

data class ExerciseHoldMeasurement(val position: Int, val name: String, val durationSeconds: Int)

data class ExerciseSetHistoryRecord(
    val sessionId: UUID,
    val workoutName: String?,
    val completedAt: Instant,
    val sessionExerciseId: UUID,
    val exerciseId: UUID,
    val exerciseName: String,
    val categoryName: String,
    val profile: ExerciseMetricProfile,
    val roundNumber: Int,
    val repetitions: Int?,
    val externalWeightKg: Double?,
    val holdDurationSeconds: Int?,
    val componentHolds: List<ExerciseHoldMeasurement>,
    val executionVariant: ExecutionVariant? = null,
)

data class ExerciseSessionMetrics(
    val sessionId: UUID,
    val workoutName: String?,
    val completedAt: Instant,
    val exerciseId: UUID,
    val exerciseName: String,
    val profile: ExerciseMetricProfile,
    val setCount: Int,
    val totalRepetitions: Int?,
    val maximumRepetitions: Int?,
    val maximumExternalWeightKg: Double?,
    val externalLoadVolumeKgReps: Double?,
    val addedWeightVolumeKgReps: Double?,
    val maximumHoldSeconds: Int?,
    val executionVariant: ExecutionVariant? = null,
)

data class ExerciseWorkoutPerformance(
    val sessionId: UUID,
    val workoutName: String?,
    val completedAt: Instant,
    val sets: List<ExerciseSetPerformance>,
    val totalRepetitions: Int?,
    val externalLoadVolumeKgReps: Double?,
    val addedWeightVolumeKgReps: Double?,
    val bestSet: ExerciseSetPerformance?,
    val executionVariant: ExecutionVariant? = null,
)

data class ExercisePerformanceHistory(
    val exerciseId: UUID,
    val exerciseName: String,
    val profile: ExerciseMetricProfile,
    val workouts: List<ExerciseWorkoutPerformance>,
)

data class TrainingTotals(
    val completedWorkouts: Int,
    val completedSets: Int,
    val totalRepetitions: Long?,
    val externalLoadVolumeKgReps: Double?,
    val addedWeightVolumeKgReps: Double?,
    val totalTrainingSeconds: Long,
    val averageSessionSeconds: Double,
)

data class WeeklyTrainingTotals(
    val weekStart: LocalDate,
    val completedWorkouts: Int,
    val completedSets: Int,
    val repetitions: Long?,
    val externalLoadVolumeKgReps: Double?,
    val addedWeightVolumeKgReps: Double?,
)

data class TrainingStatistics(val totals: TrainingTotals, val weeks: List<WeeklyTrainingTotals>)

data class TrainingConsistency(
    val weeklyTarget: Int,
    val completedWorkoutsByWeek: Map<LocalDate, Int>,
    val qualifyingWeeks: Int,
    val evaluatedWeeks: Int,
    val qualifyingWeekPercentage: Double,
    val currentConsecutiveQualifyingWeeks: Int,
    val longestConsecutiveQualifyingWeeks: Int,
)

data class CardioStatistics(
    val sessionCount: Int,
    val totalDurationSeconds: Long,
    val averageDurationSeconds: Double,
    val durationByActivitySeconds: Map<CardioActivityType, Long>,
    val totalDistanceMeters: Double?,
    val averageHeartRateBpm: Double?,
)

data class WarmupStatistics(
    val workoutFrequency: Int,
    val totalHoldSeconds: Long,
    val bestSingleHoldSeconds: Int?,
    val holdsByExercise: Map<String, Long>,
)

enum class AnalyticsPeriod { ALL_TIME, WEEK, MONTH, YEAR }

fun AnalyticsPeriod.range(today: LocalDate): AnalyticsDateRange = when (this) {
    AnalyticsPeriod.ALL_TIME -> AnalyticsDateRange.allTime()
    AnalyticsPeriod.WEEK -> AnalyticsDateRange.weekContaining(today)
    AnalyticsPeriod.MONTH -> AnalyticsDateRange.monthContaining(today)
    AnalyticsPeriod.YEAR -> AnalyticsDateRange.yearContaining(today)
}
