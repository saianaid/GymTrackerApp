package com.gymtracker.app.domain.repository

import com.gymtracker.app.domain.model.BodyweightMeasurement
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow

interface BodyweightRepository {
    fun observeMeasurements(): Flow<List<BodyweightMeasurement>>
    suspend fun latest(): BodyweightMeasurement?
    suspend fun closestOnOrBefore(at: Instant): BodyweightMeasurement?
    suspend fun closest(at: Instant): BodyweightMeasurement?
    suspend fun add(weightKg: Double, measuredAt: Instant = Instant.now()): UUID
    suspend fun update(id: UUID, weightKg: Double, measuredAt: Instant)
    suspend fun delete(id: UUID)
}
