package com.gymtracker.app.data.repository

import com.gymtracker.app.data.local.AppDatabase
import androidx.room.withTransaction
import com.gymtracker.app.data.local.dao.ExerciseSetHistoryRow
import com.gymtracker.app.data.local.dao.SessionTrainingAggregateRow
import com.gymtracker.app.data.local.dao.ExerciseSessionAggregateRow
import com.gymtracker.app.domain.model.AnalyticsDateRange
import com.gymtracker.app.domain.model.CardioActivityType
import com.gymtracker.app.domain.model.CardioStatistics
import com.gymtracker.app.domain.model.ExerciseMetricProfile
import com.gymtracker.app.domain.model.ExercisePerformanceHistory
import com.gymtracker.app.domain.model.ExerciseSetHistoryRecord
import com.gymtracker.app.domain.model.ExerciseHoldMeasurement
import com.gymtracker.app.domain.model.ExerciseSessionMetrics
import com.gymtracker.app.domain.model.PersonalRecord
import com.gymtracker.app.domain.model.TrainingConsistency
import com.gymtracker.app.domain.model.TrainingStatistics
import com.gymtracker.app.domain.model.TrainingTotals
import com.gymtracker.app.domain.model.WarmupStatistics
import com.gymtracker.app.domain.model.WeeklyTrainingTotals
import com.gymtracker.app.domain.repository.AnalyticsRepository
import com.gymtracker.app.domain.usecase.AnalyticsCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject

class RoomAnalyticsRepository @Inject constructor(private val database: AppDatabase) : AnalyticsRepository {
    override suspend fun exerciseHistory(
        exerciseId: UUID,
        range: AnalyticsDateRange,
        zone: ZoneId,
    ): ExercisePerformanceHistory? {
        val entity = database.exerciseDao().getById(exerciseId.toString()) ?: return null
        val (fromMillis, untilMillis) = range.bounds(zone)
        val rows = database.workoutSessionDao().getExerciseSetHistory(exerciseId.toString(), fromMillis, untilMillis).map { it.toDomain() }
        val profile = rows.firstOrNull()?.profile
            ?: ExerciseMetricProfile.fromStorage(entity.metricProfile)
        val name = rows.firstOrNull()?.exerciseName ?: entity.name
        return AnalyticsCalculator.exerciseHistory(exerciseId, name, profile, rows)
    }

    override suspend fun personalRecords(exerciseId: UUID?): List<PersonalRecord> {
        return database.withTransaction {
            val dao = database.workoutSessionDao()
            val aggregates = dao.getAllExerciseSessionAggregates(exerciseId?.toString()).map { it.toDomain() }
            val weightedExerciseIds = aggregates.asSequence()
                .filter { it.profile == ExerciseMetricProfile.WEIGHTED_STRENGTH }
                .map { it.exerciseId }.distinct().toList()
            val estimated = buildMap {
                weightedExerciseIds.forEach { id ->
                    val setRows = dao.getExerciseSetHistory(id.toString(), null, null).map { it.toDomain() }
                    AnalyticsCalculator.bestEstimatedOneRepMaxBySession(setRows).forEach { (exerciseSession, value) ->
                        put(exerciseSession, value)
                    }
                }
            }
            AnalyticsCalculator.personalRecords(aggregates, estimated)
        }
    }

    override suspend fun trainingStatistics(range: AnalyticsDateRange, zone: ZoneId): TrainingStatistics {
        val (fromMillis, untilMillis) = range.bounds(zone)
        val sessions = database.workoutSessionDao().getSessionTrainingAggregates(fromMillis, untilMillis)
        val totals = sessions.toTotals()
        val weeks = sessions.groupBy { weekStart(LocalDate.ofInstant(Instant.ofEpochMilli(it.completedAt), zone)) }
            .map { (week, rows) -> rows.toWeekly(week) }
            .sortedBy { it.weekStart }
        return TrainingStatistics(totals, weeks)
    }

    override suspend fun trainingConsistency(today: LocalDate, zone: ZoneId, weeklyTarget: Int): TrainingConsistency {
        require(weeklyTarget > 0) { "Weekly workout target must be positive." }
        val allDates = database.workoutSessionDao().getCompletedSessionDates()
            .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        if (allDates.isEmpty()) return TrainingConsistency(weeklyTarget, emptyMap(), 0, 0, 0.0, 0, 0)
        val currentWeek = weekStart(today)
        val firstWeek = allDates.minOf(::weekStart)
        val counts = linkedMapOf<LocalDate, Int>()
        var week = firstWeek
        while (!week.isAfter(currentWeek)) {
            val nextWeek = week.plusWeeks(1)
            counts[week] = allDates.count { it >= week && it < nextWeek }
            week = nextWeek
        }
        val lastClosedWeek = currentWeek.minusWeeks(1)
        val evaluatedWeeks = if (firstWeek <= lastClosedWeek) {
            ChronoUnit.WEEKS.between(firstWeek, lastClosedWeek).toInt() + 1
        } else 0
        val qualifyingClosed = counts.filter { (start, count) -> start <= lastClosedWeek && count >= weeklyTarget }.keys
        val currentQualifies = (counts[currentWeek] ?: 0) >= weeklyTarget
        val qualifyingWeeks = qualifyingClosed.size + if (currentQualifies) 1 else 0
        val evaluatedWeekCount = evaluatedWeeks + if (currentQualifies) 1 else 0
        val streakStart = if (currentQualifies) currentWeek else lastClosedWeek
        var currentStreak = 0
        var cursor = streakStart
        while (cursor >= firstWeek && (counts[cursor] ?: 0) >= weeklyTarget) {
            currentStreak++
            cursor = cursor.minusWeeks(1)
        }
        var longest = 0
        var run = 0
        var scan = firstWeek
        val lastIncludedWeek = if (currentQualifies) currentWeek else lastClosedWeek
        while (scan <= lastIncludedWeek) {
            if ((counts[scan] ?: 0) >= weeklyTarget) {
                run++
                longest = maxOf(longest, run)
            } else run = 0
            scan = scan.plusWeeks(1)
        }
        return TrainingConsistency(
            weeklyTarget = weeklyTarget,
            completedWorkoutsByWeek = counts,
            qualifyingWeeks = qualifyingWeeks,
            evaluatedWeeks = evaluatedWeekCount,
            qualifyingWeekPercentage = if (evaluatedWeekCount == 0) 0.0 else qualifyingWeeks * 100.0 / evaluatedWeekCount,
            currentConsecutiveQualifyingWeeks = currentStreak,
            longestConsecutiveQualifyingWeeks = longest,
        )
    }

    override suspend fun cardioStatistics(range: AnalyticsDateRange, zone: ZoneId): CardioStatistics {
        val (fromMillis, untilMillis) = range.bounds(zone)
        val rows = database.workoutSessionDao().getCardioAnalyticsRows(fromMillis, untilMillis)
        val byActivity = rows.groupBy { CardioActivityType.valueOf(it.activityType) }
            .mapValues { (_, entries) -> entries.sumOf { it.durationSeconds.toLong() } }
        val distances = rows.mapNotNull { it.distanceMeters }
        val heartRates = rows.mapNotNull { it.averageHeartRateBpm }
        return CardioStatistics(
            sessionCount = rows.size,
            totalDurationSeconds = rows.sumOf { it.durationSeconds.toLong() },
            averageDurationSeconds = rows.takeIf { it.isNotEmpty() }?.let { it.sumOf { row -> row.durationSeconds }.toDouble() / it.size } ?: 0.0,
            durationByActivitySeconds = byActivity,
            totalDistanceMeters = distances.takeIf { it.isNotEmpty() }?.sum(),
            averageHeartRateBpm = heartRates.takeIf { it.isNotEmpty() }?.average(),
        )
    }

    override suspend fun warmupStatistics(range: AnalyticsDateRange, zone: ZoneId): WarmupStatistics {
        val (fromMillis, untilMillis) = range.bounds(zone)
        val rows = database.workoutSessionDao().getWarmupSetHistory(fromMillis, untilMillis)
        val holdsByExercise = linkedMapOf<String, Long>()
        var total = 0L
        var best: Int? = null
        rows.groupBy { Triple(it.sessionId, it.sessionExerciseId, it.roundNumber) }.values.forEach { setRows ->
            val components = setRows.mapNotNull { row ->
                if (row.componentPosition != null && row.componentDurationSeconds != null) {
                    (row.componentName ?: row.exerciseName) to row.componentDurationSeconds
                } else null
            }
            if (components.isNotEmpty()) {
                components.forEach { (name, seconds) ->
                    total += seconds
                    holdsByExercise[name] = (holdsByExercise[name] ?: 0L) + seconds
                    best = maxOf(best ?: 0, seconds)
                }
            } else {
                val seconds = setRows.first().actualDurationSeconds ?: return@forEach
                total += seconds
                val name = setRows.first().exerciseName
                holdsByExercise[name] = (holdsByExercise[name] ?: 0L) + seconds
                best = maxOf(best ?: 0, seconds)
            }
        }
        return WarmupStatistics(
            workoutFrequency = rows.map { it.sessionId }.distinct().size,
            totalHoldSeconds = total,
            bestSingleHoldSeconds = best,
            holdsByExercise = holdsByExercise,
        )
    }
}

private fun com.gymtracker.app.data.local.dao.ExerciseSetHistoryRow.toDomain() = ExerciseSetHistoryRecord(
    sessionId = UUID.fromString(sessionId),
    workoutName = workoutName,
    completedAt = Instant.ofEpochMilli(completedAt),
    sessionExerciseId = UUID.fromString(sessionExerciseId),
    exerciseId = UUID.fromString(exerciseId),
    exerciseName = exerciseName,
    categoryName = categoryName,
    profile = ExerciseMetricProfile.fromStorage(metricProfile),
    roundNumber = roundNumber,
    repetitions = actualReps,
    externalWeightKg = actualWeightKg,
    holdDurationSeconds = actualDurationSeconds,
    componentHolds = if (componentPosition != null && componentDurationSeconds != null) {
        listOf(ExerciseHoldMeasurement(componentPosition, componentName ?: "Hold ${componentPosition + 1}", componentDurationSeconds))
    } else emptyList(),
    executionVariant = executionVariant?.let { runCatching { com.gymtracker.app.domain.model.ExecutionVariant.valueOf(it) }.getOrNull() },
)

private fun ExerciseSessionAggregateRow.toDomain() = ExerciseSessionMetrics(
    sessionId = UUID.fromString(sessionId),
    workoutName = workoutName,
    completedAt = Instant.ofEpochMilli(completedAt),
    exerciseId = UUID.fromString(exerciseId),
    exerciseName = exerciseName,
    profile = ExerciseMetricProfile.fromStorage(metricProfile),
    setCount = setCount,
    totalRepetitions = totalRepetitions,
    maximumRepetitions = maximumRepetitions,
    maximumExternalWeightKg = maximumExternalWeightKg,
    externalLoadVolumeKgReps = externalLoadVolumeKgReps,
    addedWeightVolumeKgReps = addedWeightVolumeKgReps,
    maximumHoldSeconds = maximumHoldSeconds,
    executionVariant = executionVariant?.let { runCatching { com.gymtracker.app.domain.model.ExecutionVariant.valueOf(it) }.getOrNull() },
)

private fun weekStart(date: LocalDate): LocalDate = date.with(java.time.DayOfWeek.MONDAY)

private fun List<SessionTrainingAggregateRow>.toTotals(): TrainingTotals {
    val durationSeconds = sumOf { (it.completedAt - it.startedAt).coerceAtLeast(0L) / 1000L }
    return TrainingTotals(
        completedWorkouts = size,
        completedSets = sumOf { it.completedSets },
        totalRepetitions = mapNotNull { it.repetitions }.takeIf { it.isNotEmpty() }?.sum(),
        externalLoadVolumeKgReps = mapNotNull { it.externalLoadVolumeKgReps }.takeIf { it.isNotEmpty() }?.sum(),
        addedWeightVolumeKgReps = mapNotNull { it.addedWeightVolumeKgReps }.takeIf { it.isNotEmpty() }?.sum(),
        totalTrainingSeconds = durationSeconds,
        averageSessionSeconds = if (isEmpty()) 0.0 else durationSeconds.toDouble() / size,
    )
}

private fun List<SessionTrainingAggregateRow>.toWeekly(weekStart: LocalDate) = WeeklyTrainingTotals(
    weekStart = weekStart,
    completedWorkouts = size,
    completedSets = sumOf { it.completedSets },
    repetitions = mapNotNull { it.repetitions }.takeIf { it.isNotEmpty() }?.sum(),
    externalLoadVolumeKgReps = mapNotNull { it.externalLoadVolumeKgReps }.takeIf { it.isNotEmpty() }?.sum(),
    addedWeightVolumeKgReps = mapNotNull { it.addedWeightVolumeKgReps }.takeIf { it.isNotEmpty() }?.sum(),
)
