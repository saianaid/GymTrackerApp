package com.gymtracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "template_blocks",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index("templateId"),
        Index(value = ["templateId", "sortOrder"], unique = true),
    ],
)
data class TemplateBlockEntity(
    @PrimaryKey val id: String,
    val templateId: String,
    val type: String,
    val sortOrder: Int,
    val rounds: Int,
)
