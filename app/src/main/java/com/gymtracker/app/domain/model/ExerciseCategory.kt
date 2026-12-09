package com.gymtracker.app.domain.model

import java.util.UUID

data class ExerciseCategory(
    val id: UUID,
    val name: String,
    val parentId: UUID?,
    val sortOrder: Int,
)
