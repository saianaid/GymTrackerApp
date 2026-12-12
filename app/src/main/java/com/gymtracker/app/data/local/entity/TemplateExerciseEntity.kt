package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "template_exercises",
    foreignKeys = [
        ForeignKey(
            entity = TemplateBlockEntity::class,
            parentColumns = ["id"],
            childColumns = ["blockId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index("blockId"),
        Index("exerciseId"),
        Index(value = ["blockId", "sortOrder"], unique = true),
    ],
)
data class TemplateExerciseEntity(
    @PrimaryKey val id: String,
    val blockId: String,
    val exerciseId: String,
    val sortOrder: Int,
    val targetReps: Int? = null,
    val targetDurationSeconds: Int? = null,
    val targetWeightKg: Double? = null,
    val roundTargets: String? = null,
)
