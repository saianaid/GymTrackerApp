package com.gymtracker.app.domain.model

import java.util.UUID

data class Exercise(
    val id: UUID,
    val name: String,
    val categoryId: UUID,
    val tracksReps: Boolean,
    val tracksDuration: Boolean,
    val tracksWeight: Boolean,
    val durationOptional: Boolean,
    val weightOptional: Boolean,
    val components: List<ExerciseComponent>,
    val metricProfile: ExerciseMetricProfile = ExerciseMetricProfile.BODYWEIGHT_STRENGTH,
)

data class ExerciseComponent(
    val position: Int,
    val name: String,
    val tracksDuration: Boolean,
)

data class ExerciseTarget(
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val weightKg: Double? = null,
)
