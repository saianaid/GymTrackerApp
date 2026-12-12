package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "bodyweight_measurements", indices = [Index("measuredAt")])
data class BodyweightMeasurementEntity(
    @PrimaryKey val id: String,
    val measuredAt: Long,
    val weightKg: Double,
    @androidx.room.ColumnInfo(defaultValue = "0") val isSynthetic: Boolean = false,
)
