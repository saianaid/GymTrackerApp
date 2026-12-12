package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "set_results",
    foreignKeys = [
        ForeignKey(
            entity = SessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("sessionExerciseId"),
        Index(value = ["sessionExerciseId", "roundNumber"], unique = true),
        Index(value = ["id", "sessionExerciseId"], unique = true),
    ],
)
data class SetResultEntity(
    @PrimaryKey val id: String,
    val sessionExerciseId: String,
    val roundNumber: Int,
    val actualReps: Int?,
    val actualDurationSeconds: Int?,
    val actualWeightKg: Double?,
    val isCompleted: Boolean,
    val completedAt: Long?,
    @ColumnInfo(defaultValue = "0") val isSkipped: Boolean = false,
    val actualExecutionVariant: String? = null,
)
