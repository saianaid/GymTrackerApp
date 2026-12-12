package com.gymtracker.app.domain.model

import java.util.UUID

data class WorkoutTemplate(
    val id: UUID,
    val name: String,
    val description: String?,
    val catalogVersion: Int,
    val blocks: List<TemplateBlock>,
)

data class TemplateBlock(
    val id: UUID,
    val type: WorkoutBlockType,
    val sortOrder: Int,
    val rounds: Int,
    val exercises: List<TemplateExercise>,
)

data class TemplateExercise(
    val id: UUID,
    val exerciseId: UUID,
    val sortOrder: Int,
    val target: ExerciseTarget,
    val roundTargets: Map<Int, RoundTarget> = emptyMap(),
)

enum class WorkoutBlockType {
    WARMUP,
    SUPERSET,
}
