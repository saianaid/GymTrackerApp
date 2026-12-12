package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "session_exercises",
    foreignKeys = [
        ForeignKey(
            entity = SessionBlockEntity::class,
            parentColumns = ["id"],
            childColumns = ["blockId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index("blockId"),
        Index("exerciseId"),
        Index(value = ["blockId", "sortOrder"]),
    ],
)
data class SessionExerciseEntity(
    @PrimaryKey val id: String,
    val blockId: String,
    val exerciseId: String,
    val exerciseNameSnapshot: String,
    val categoryNameSnapshot: String,
    val tracksReps: Boolean,
    val tracksDuration: Boolean,
    val tracksWeight: Boolean,
    val sortOrder: Int,
    val firstRound: Int,
    val isActive: Boolean,
    val targetReps: Int? = null,
    val targetDurationSeconds: Int? = null,
    val targetWeightKg: Double? = null,
    @ColumnInfo(defaultValue = "'BODYWEIGHT_STRENGTH'") val metricProfile: String = "BODYWEIGHT_STRENGTH",
    val roundTargets: String? = null,
)
