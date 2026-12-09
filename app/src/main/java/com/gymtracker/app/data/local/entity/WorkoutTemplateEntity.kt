package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "workout_templates",
    indices = [Index("name")],
)
data class WorkoutTemplateEntity(
    @androidx.room.PrimaryKey val id: String,
    val name: String,
    val description: String?,
    val catalogVersion: Int,
)
