package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "exercises",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("categoryId"), Index(value = ["name"], unique = true)],
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String,
    val tracksReps: Boolean,
    val tracksDuration: Boolean,
    val tracksWeight: Boolean,
    val durationOptional: Boolean = false,
    val externalWeightOptional: Boolean = false,
    @ColumnInfo(defaultValue = "'BODYWEIGHT_STRENGTH'") val metricProfile: String = "BODYWEIGHT_STRENGTH",
)
