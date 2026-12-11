package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cardio_entries",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class CardioEntryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val activityType: String,
    val durationSeconds: Int,
    val sortOrder: Int,
    val distanceMeters: Double? = null,
    val averageHeartRateBpm: Int? = null,
    val maximumHeartRateBpm: Int? = null,
)
