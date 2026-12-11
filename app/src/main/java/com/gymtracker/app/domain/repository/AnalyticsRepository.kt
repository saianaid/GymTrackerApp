package com.gymtracker.app.domain.repository

import com.gymtracker.app.domain.model.AnalyticsDateRange
import com.gymtracker.app.domain.model.CardioStatistics
import com.gymtracker.app.domain.model.ExercisePerformanceHistory
import com.gymtracker.app.domain.model.PersonalRecord
import com.gymtracker.app.domain.model.TrainingConsistency
import com.gymtracker.app.domain.model.TrainingStatistics
import com.gymtracker.app.domain.model.WarmupStatistics
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

interface AnalyticsRepository {
    suspend fun exerciseHistory(
        exerciseId: UUID,
        range: AnalyticsDateRange = AnalyticsDateRange.allTime(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): ExercisePerformanceHistory?

    suspend fun personalRecords(exerciseId: UUID? = null): List<PersonalRecord>

    suspend fun trainingStatistics(
        range: AnalyticsDateRange = AnalyticsDateRange.allTime(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): TrainingStatistics

    suspend fun trainingConsistency(
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        weeklyTarget: Int = 3,
    ): TrainingConsistency

    suspend fun cardioStatistics(
        range: AnalyticsDateRange = AnalyticsDateRange.allTime(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): CardioStatistics

    suspend fun warmupStatistics(
        range: AnalyticsDateRange = AnalyticsDateRange.allTime(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): WarmupStatistics
}
