package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SessionBlockEntity::class,
            parentColumns = ["id"],
            childColumns = ["currentBlockId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("templateId"),
        Index("currentBlockId"),
        Index(value = ["status", "startedAt"]),
    ],
)
data class WorkoutSessionEntity(
    @PrimaryKey val id: String,
    val templateId: String?,
    val templateCatalogVersion: Int?,
    val name: String?,
    val status: String,
    val startedAt: Long,
    val completedAt: Long?,
    val notes: String?,
    val currentBlockId: String?,
    val currentRoundNumber: Int,
    val currentExerciseId: String? = null,
    @ColumnInfo(defaultValue = "0") val isSynthetic: Boolean = false,
)
