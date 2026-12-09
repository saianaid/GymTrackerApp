package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "set_result_components",
    primaryKeys = ["setResultId", "componentPosition"],
    foreignKeys = [
        ForeignKey(
            entity = SetResultEntity::class,
            parentColumns = ["id", "sessionExerciseId"],
            childColumns = ["setResultId", "sessionExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SessionExerciseComponentEntity::class,
            parentColumns = ["sessionExerciseId", "position"],
            childColumns = ["sessionExerciseId", "componentPosition"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["setResultId", "sessionExerciseId"]),
        Index(value = ["sessionExerciseId", "componentPosition"]),
    ],
)
data class SetResultComponentEntity(
    val setResultId: String,
    val sessionExerciseId: String,
    val componentPosition: Int,
    val actualDurationSeconds: Int?,
)
