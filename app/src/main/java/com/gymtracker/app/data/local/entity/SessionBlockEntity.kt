package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "session_blocks",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("sessionId"),
        Index(value = ["sessionId", "sortOrder"], unique = true),
    ],
)
data class SessionBlockEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val type: String,
    val sortOrder: Int,
    val rounds: Int,
)
