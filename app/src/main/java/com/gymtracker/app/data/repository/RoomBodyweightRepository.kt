package com.gymtracker.app.data.repository

import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.local.entity.BodyweightMeasurementEntity
import com.gymtracker.app.domain.model.BodyweightMeasurement
import com.gymtracker.app.domain.repository.BodyweightRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomBodyweightRepository @Inject constructor(private val database: AppDatabase) : BodyweightRepository {
    override fun observeMeasurements(): Flow<List<BodyweightMeasurement>> =
        database.bodyweightMeasurementDao().observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun latest(): BodyweightMeasurement? =
        database.bodyweightMeasurementDao().getLatest()?.toDomain()

    override suspend fun closestOnOrBefore(at: Instant): BodyweightMeasurement? =
        database.bodyweightMeasurementDao().getLatestOnOrBefore(at.toEpochMilli())?.toDomain()

    override suspend fun closest(at: Instant): BodyweightMeasurement? =
        database.bodyweightMeasurementDao().getClosest(at.toEpochMilli())?.toDomain()

    override suspend fun add(weightKg: Double, measuredAt: Instant): UUID {
        weightKg.requireValidBodyweight()
        val id = UUID.randomUUID()
        database.bodyweightMeasurementDao().insert(BodyweightMeasurementEntity(id.toString(), measuredAt.toEpochMilli(), weightKg))
        return id
    }

    override suspend fun update(id: UUID, weightKg: Double, measuredAt: Instant) {
        weightKg.requireValidBodyweight()
        val dao = database.bodyweightMeasurementDao()
        requireNotNull(dao.getById(id.toString())) { "Bodyweight measurement $id was not found." }
        dao.update(BodyweightMeasurementEntity(id.toString(), measuredAt.toEpochMilli(), weightKg))
    }

    override suspend fun delete(id: UUID) {
        val dao = database.bodyweightMeasurementDao()
        requireNotNull(dao.getById(id.toString())) { "Bodyweight measurement $id was not found." }
        dao.delete(id.toString())
    }
}

private fun Double.requireValidBodyweight() {
    require(isFinite() && this > 0.0) { "Bodyweight must be a positive finite number of kilograms." }
}

private fun BodyweightMeasurementEntity.toDomain() = BodyweightMeasurement(
    UUID.fromString(id), Instant.ofEpochMilli(measuredAt), weightKg,
)
