package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "session_exercise_components",
    primaryKeys = ["sessionExerciseId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = SessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionExerciseId")],
)
data class SessionExerciseComponentEntity(
    val sessionExerciseId: String,
    val position: Int,
    val nameSnapshot: String,
    val targetDurationSeconds: Int? = null,
)
